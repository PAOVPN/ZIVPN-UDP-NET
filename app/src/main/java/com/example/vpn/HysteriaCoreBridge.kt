package com.example.vpn

import android.content.Context
import com.example.data.VpnSettings
import com.example.data.ZiVpnServerNode
import org.json.JSONObject
import java.io.File

/**
 * Bridge for integrating precompiled Hysteria / ZIVPN UDP core binaries (e.g. libuz.so / libhysteria.so)
 * and tun2socks (libtun2socks.so) packaged inside jniLibs/<abi>/.
 *
 * When native binaries are present in nativeLibraryDir, this bridge generates the runtime JSON
 * config and starts the native SOCKS5/UDP tunnel + tun2socks pipeline. When absent, ZiVpnService
 * automatically falls back to the pure-Kotlin protected DatagramChannel tunnel engine.
 */
class HysteriaCoreBridge(private val context: Context) {

    data class NativeProcesses(
        val coreProcess: Process,
        val tun2SocksProcess: Process
    ) {
        fun destroyAll() {
            runCatching { tun2SocksProcess.destroy() }
            runCatching { coreProcess.destroy() }
        }
    }

    fun findCoreBinary(): File? {
        val libDir = File(context.applicationInfo.nativeLibraryDir)
        val candidates = listOf("libuz.so", "libhysteria.so", "libzivpn.so")
        return candidates
            .map { File(libDir, it) }
            .firstOrNull { it.exists() && it.canExecute() }
    }

    fun findTun2SocksBinary(): File? {
        val libDir = File(context.applicationInfo.nativeLibraryDir)
        val candidate = File(libDir, "libtun2socks.so")
        return candidate.takeIf { it.exists() && it.canExecute() }
    }

    fun hasNativeCoreAvailable(): Boolean {
        return findCoreBinary() != null && findTun2SocksBinary() != null
    }

    fun writeRuntimeConfig(node: ZiVpnServerNode, settings: VpnSettings): File {
        val serverEndpoint = if (settings.portHoppingEnabled && node.portRange.contains("-")) {
            "${node.host}:${node.portRange}"
        } else {
            "${node.host}:${node.port}"
        }

        val configJson = JSONObject().apply {
            put("server", serverEndpoint)
            put("obfs", node.obfs.ifBlank { "zivpn" })
            put("auth", node.password)
            put("up_mbps", settings.upSpeedMbps.coerceAtLeast(1))
            put("down_mbps", settings.downSpeedMbps.coerceAtLeast(1))
            put("insecure", true)
            put("recv_window_conn", settings.udpReceiveWindow)
            put("recv_window", settings.udpReceiveWindow * 4)
            put("disable_mtu_discovery", true)
            put("socks5", JSONObject().apply {
                put("listen", "127.0.0.1:10808")
            })
        }

        val configFile = File(context.filesDir, "zivpn_core.json")
        configFile.writeText(configJson.toString(2))
        return configFile
    }

    fun startNativePipeline(
        node: ZiVpnServerNode,
        settings: VpnSettings,
        tunFd: Int
    ): NativeProcesses? {
        val coreBin = findCoreBinary() ?: return null
        val tun2SocksBin = findTun2SocksBinary() ?: return null
        val configFile = writeRuntimeConfig(node, settings)

        VpnRuntimeBus.appendLog("Launching native core: ${coreBin.name}")
        val coreProcess = ProcessBuilder(
            coreBin.absolutePath,
            "-s", "${node.host}:${node.port}",
            "-c", configFile.absolutePath
        )
            .directory(context.filesDir)
            .redirectErrorStream(true)
            .start()

        VpnRuntimeBus.appendLog("Launching tun2socks on TUN fd=$tunFd mtu=${settings.mtu}")
        val tun2SocksProcess = ProcessBuilder(
            tun2SocksBin.absolutePath,
            "--netif-ipaddr", "10.0.0.2",
            "--netif-netmask", "255.255.255.0",
            "--socks-server-addr", "127.0.0.1:10808",
            "--tunfd", tunFd.toString(),
            "--tunmtu", settings.mtu.toString(),
            "--loglevel", "notice",
            "--enable-udprelay"
        )
            .directory(context.filesDir)
            .redirectErrorStream(true)
            .start()

        return NativeProcesses(coreProcess = coreProcess, tun2SocksProcess = tun2SocksProcess)
    }
}
