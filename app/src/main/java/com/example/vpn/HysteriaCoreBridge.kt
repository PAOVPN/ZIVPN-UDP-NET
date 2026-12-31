package com.example.vpn

import android.content.Context
import com.example.data.VpnSettings
import com.example.data.ZiVpnServerNode
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * Bridge for precompiled ZIVPN / Hysteria native binaries (`libhysteria.so`, `libload.so`,
 * and optional `libtun2socks.so`) extracted into `applicationInfo.nativeLibraryDir`.
 *
 * Generates the Hysteria client JSON config in `context.filesDir` binding a local SOCKS5 proxy
 * on `127.0.0.1:1080`, executes the native binaries via `ProcessBuilder`, streams combined
 * stdout/stderr logs to [VpnRuntimeBus], and cleanly terminates processes on disconnect.
 */
class HysteriaCoreBridge(private val context: Context) {

    @JsonClass(generateAdapter = true)
    internal data class Socks5ConfigDto(
        val listen: String
    )

    @JsonClass(generateAdapter = true)
    internal data class HysteriaClientConfigDto(
        val server: String,
        val obfs: String,
        val auth: String,
        @Json(name = "up_mbps") val upMbps: Int,
        @Json(name = "down_mbps") val downMbps: Int,
        val insecure: Boolean = true,
        @Json(name = "recv_window_conn") val recvWindowConn: Int,
        @Json(name = "recv_window") val recvWindow: Int,
        @Json(name = "disable_mtu_discovery") val disableMtuDiscovery: Boolean = true,
        val retry: Int = 3,
        @Json(name = "retry_interval") val retryInterval: Int = 2,
        val socks5: Socks5ConfigDto
    )

    data class NativeBinaryInfo(
        val coreBinary: File?,
        val loadBinary: File?,
        val tun2SocksBinary: File?
    ) {
        val hasCore: Boolean get() = coreBinary != null
        val hasLoader: Boolean get() = loadBinary != null
        val hasTun2Socks: Boolean get() = tun2SocksBinary != null

        fun summary(): String {
            val parts = buildList {
                coreBinary?.let { add(it.name) }
                loadBinary?.let { add(it.name) }
                tun2SocksBinary?.let { add(it.name) }
            }
            return if (parts.isEmpty()) "None bundled" else parts.joinToString(" + ")
        }
    }

    data class NativeProcesses(
        val coreProcess: Process?,
        val loadProcess: Process?,
        val tun2SocksProcess: Process?,
        val configFile: File?,
        val logJobs: MutableList<Job> = mutableListOf()
    ) {
        val hasAnyRunning: Boolean
            get() = (coreProcess != null) || (loadProcess != null) || (tun2SocksProcess != null)

        val hasTun2Socks: Boolean
            get() = tun2SocksProcess != null

        fun destroyAll(onLog: ((String) -> Unit)? = null) {
            logJobs.forEach { runCatching { it.cancel() } }
            logJobs.clear()

            stopProcess(tun2SocksProcess, "tun2socks", onLog)
            stopProcess(loadProcess, "libload", onLog)
            stopProcess(coreProcess, "libhysteria", onLog)
        }

        private fun stopProcess(process: Process?, label: String, onLog: ((String) -> Unit)?) {
            if (process == null) return
            runCatching {
                if (process.isAlive) {
                    process.destroy()
                    val exited = runCatching { process.waitFor(1200L, TimeUnit.MILLISECONDS) }
                        .getOrDefault(false)
                    if (!exited && process.isAlive) {
                        process.destroyForcibly()
                    }
                    onLog?.invoke("Stopped native process: $label")
                }
            }.onFailure { err ->
                runCatching { process.destroyForcibly() }
                onLog?.invoke("Force-closed $label (${err.message ?: "terminated"})")
            }
        }
    }

    companion object {
        const val LOCAL_SOCKS_HOST = "127.0.0.1"
        const val LOCAL_SOCKS_PORT = 1080
        const val LOCAL_SOCKS_ADDR = "$LOCAL_SOCKS_HOST:$LOCAL_SOCKS_PORT"
        const val CONFIG_FILE_NAME = "zivpn_hysteria.json"

        private val moshi: Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        private val configAdapter = moshi.adapter(HysteriaClientConfigDto::class.java).indent("  ")

        fun buildServerEndpoint(node: ZiVpnServerNode, settings: VpnSettings): String {
            val cleanHost = node.host.trim()
            val cleanRange = node.portRange.trim()
            return if (settings.portHoppingEnabled && cleanRange.contains("-")) {
                "$cleanHost:$cleanRange"
            } else {
                "$cleanHost:${node.port}"
            }
        }

        fun buildRuntimeConfigJson(node: ZiVpnServerNode, settings: VpnSettings): String {
            val recvWindowConn = settings.udpReceiveWindow.coerceAtLeast(1_048_576)
            val dto = HysteriaClientConfigDto(
                server = buildServerEndpoint(node, settings),
                obfs = node.obfs.ifBlank { "zivpn" },
                auth = node.password,
                upMbps = settings.upSpeedMbps.coerceAtLeast(1),
                downMbps = settings.downSpeedMbps.coerceAtLeast(1),
                insecure = true,
                recvWindowConn = recvWindowConn,
                recvWindow = recvWindowConn * 4,
                disableMtuDiscovery = true,
                retry = 3,
                retryInterval = 2,
                socks5 = Socks5ConfigDto(listen = LOCAL_SOCKS_ADDR)
            )
            return configAdapter.toJson(dto)
        }

        fun sanitizeLogLine(line: String, node: ZiVpnServerNode): String {
            if (!node.isLocked) return line
            var sanitized = line
            if (node.password.isNotBlank()) {
                sanitized = sanitized.replace(node.password, "***")
            }
            if (node.host.isNotBlank()) {
                sanitized = sanitized.replace(node.host, "[protected-host]")
            }
            return sanitized
        }

        fun waitForLocalSocks5(
            host: String = LOCAL_SOCKS_HOST,
            port: Int = LOCAL_SOCKS_PORT,
            timeoutMs: Long = 3500L
        ): Boolean {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                val reachable = runCatching {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(host, port), 250)
                    }
                    true
                }.getOrDefault(false)
                if (reachable) return true
                runCatching { Thread.sleep(150L) }
            }
            return false
        }
    }

    private fun nativeLibDir(): File = File(context.applicationInfo.nativeLibraryDir)

    private fun locateExecutable(vararg candidateNames: String): File? {
        val dir = nativeLibDir()
        return candidateNames
            .map { File(dir, it) }
            .firstOrNull { file ->
                file.exists() && (file.canExecute() || runCatching { file.setExecutable(true, false) }.getOrDefault(false))
            }
    }

    fun inspectBinaries(): NativeBinaryInfo = NativeBinaryInfo(
        coreBinary = locateExecutable("libhysteria.so", "libuz.so", "libzivpn.so"),
        loadBinary = locateExecutable("libload.so"),
        tun2SocksBinary = locateExecutable("libtun2socks.so")
    )

    fun hasNativeCoreAvailable(): Boolean {
        return inspectBinaries().hasCore
    }

    fun writeRuntimeConfig(node: ZiVpnServerNode, settings: VpnSettings): File {
        val jsonText = buildRuntimeConfigJson(node, settings)
        val configFile = File(context.filesDir, CONFIG_FILE_NAME)
        configFile.writeText(jsonText, Charsets.UTF_8)
        return configFile
    }

    fun startCoreAndLoader(
        node: ZiVpnServerNode,
        settings: VpnSettings,
        logScope: CoroutineScope
    ): NativeProcesses {
        val bins = inspectBinaries()
        val configFile = writeRuntimeConfig(node, settings)
        val libDir = nativeLibDir().absolutePath

        val endpointLog = if (node.isLocked) {
            "[protected-host]:${if (settings.portHoppingEnabled && node.portRange.contains("-")) node.portRange else node.port}"
        } else {
            buildServerEndpoint(node, settings)
        }
        VpnRuntimeBus.appendLog("Generated $CONFIG_FILE_NAME (server=$endpointLog, socks5=$LOCAL_SOCKS_ADDR, obfs=${node.obfs.ifBlank { "zivpn" }})")

        var loadProcess: Process? = null
        var coreProcess: Process? = null
        val jobs = mutableListOf<Job>()

        // Optional libload.so launcher / UDP port-hopping helper
        bins.loadBinary?.let { loadBin ->
            val targetRange = if (node.portRange.contains("-")) node.portRange else "${node.port}"
            runCatching {
                VpnRuntimeBus.appendLog("Starting ${loadBin.name} helper (range=$targetRange)")
                val pb = ProcessBuilder(
                    loadBin.absolutePath,
                    "-lport", LOCAL_SOCKS_PORT.toString(),
                    "-tunnel", "${node.host}:$targetRange"
                )
                    .directory(context.filesDir)
                    .redirectErrorStream(true)
                pb.environment()["LD_LIBRARY_PATH"] = libDir
                pb.environment()["HOME"] = context.filesDir.absolutePath
                loadProcess = pb.start()
                jobs += streamProcessLogs(logScope, loadProcess, loadBin.name, node)
            }.onFailure { err ->
                VpnRuntimeBus.appendLog("Notice: ${loadBin.name} could not launch directly (${err.message}); continuing with core binary.")
            }
        }

        // Primary Hysteria / ZIVPN core binary bound to 127.0.0.1:1080
        bins.coreBinary?.let { coreBin ->
            runCatching {
                VpnRuntimeBus.appendLog("Executing ${coreBin.name} -c $CONFIG_FILE_NAME")
                val pb = ProcessBuilder(
                    coreBin.absolutePath,
                    "-c", configFile.absolutePath
                )
                    .directory(context.filesDir)
                    .redirectErrorStream(true)
                pb.environment()["LD_LIBRARY_PATH"] = libDir
                pb.environment()["HOME"] = context.filesDir.absolutePath
                coreProcess = pb.start()
                jobs += streamProcessLogs(logScope, coreProcess, coreBin.name, node)
            }.onFailure { err ->
                VpnRuntimeBus.appendLog("Error starting ${coreBin.name}: ${err.message}")
            }
        } ?: run {
            VpnRuntimeBus.appendLog("No libhysteria.so found in nativeLibraryDir; using Kotlin protected relay fallback.")
        }

        return NativeProcesses(
            coreProcess = coreProcess,
            loadProcess = loadProcess,
            tun2SocksProcess = null,
            configFile = configFile,
            logJobs = jobs
        )
    }

    fun startTun2SocksIfAvailable(
        node: ZiVpnServerNode,
        settings: VpnSettings,
        tunFd: Int,
        existing: NativeProcesses,
        logScope: CoroutineScope
    ): NativeProcesses {
        val tun2SocksBin = inspectBinaries().tun2SocksBinary ?: return existing
        val libDir = nativeLibDir().absolutePath

        val tunProcess = runCatching {
            VpnRuntimeBus.appendLog("Launching ${tun2SocksBin.name} -> $LOCAL_SOCKS_ADDR (fd=$tunFd, mtu=${settings.mtu})")
            val pb = ProcessBuilder(
                tun2SocksBin.absolutePath,
                "--netif-ipaddr", "10.0.0.2",
                "--netif-netmask", "255.255.255.0",
                "--socks-server-addr", LOCAL_SOCKS_ADDR,
                "--tunfd", tunFd.toString(),
                "--tunmtu", settings.mtu.coerceIn(1200, 1500).toString(),
                "--loglevel", "notice",
                "--enable-udprelay"
            )
                .directory(context.filesDir)
                .redirectErrorStream(true)
            pb.environment()["LD_LIBRARY_PATH"] = libDir
            pb.start()
        }.onFailure { err ->
            VpnRuntimeBus.appendLog("Notice: ${tun2SocksBin.name} failed (${err.message}); falling back to Kotlin SOCKS5 relay.")
        }.getOrNull() ?: return existing

        val updatedJobs = existing.logJobs.toMutableList()
        updatedJobs += streamProcessLogs(logScope, tunProcess, tun2SocksBin.name, node)

        return existing.copy(
            tun2SocksProcess = tunProcess,
            logJobs = updatedJobs
        )
    }

    private fun streamProcessLogs(
        scope: CoroutineScope,
        process: Process?,
        tag: String,
        node: ZiVpnServerNode
    ): Job = scope.launch(Dispatchers.IO) {
        if (process == null) return@launch
        runCatching {
            process.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { rawLine ->
                    val cleaned = sanitizeLogLine(rawLine.trim(), node)
                    if (cleaned.isNotEmpty()) {
                        VpnRuntimeBus.appendLog("[$tag] $cleaned")
                    }
                }
            }
            val exitCode = runCatching { process.waitFor() }.getOrNull()
            if (exitCode != null) {
                VpnRuntimeBus.appendLog("[$tag] exited (code=$exitCode)")
            }
        }
    }
}
