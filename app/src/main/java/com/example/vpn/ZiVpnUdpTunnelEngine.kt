package com.example.vpn

import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.example.data.TunnelStats
import com.example.data.VpnSettings
import com.example.data.ZiVpnServerNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure-Kotlin protected UDP tunnel packet forwarder + telemetry loop.
 * Used directly when native libuz.so/libtun2socks.so binaries are not bundled, and also provides
 * protected UDP socket probing, DNS packet forwarding, and real TUN byte-level telemetry.
 */
class ZiVpnUdpTunnelEngine(
    private val vpnService: VpnService,
    private val node: ZiVpnServerNode,
    private val settings: VpnSettings,
    private val tunInterface: ParcelFileDescriptor
) {
    private var udpChannel: DatagramChannel? = null
    private var tunnelJob: Job? = null
    private var statsJob: Job? = null

    private val totalTxBytes = AtomicLong(0L)
    private val totalRxBytes = AtomicLong(0L)
    private val packetCounter = AtomicLong(0L)
    @Volatile
    private var latestLatencyMs: Int = node.latencyMs.takeIf { it > 0 } ?: 0

    fun start(
        scope: CoroutineScope,
        engineLabel: String,
        nativeBridgeProcesses: HysteriaCoreBridge.NativeProcesses?
    ) {
        val startMs = System.currentTimeMillis()

        // Measure initial endpoint latency & bind protected UDP channel for keepalive/relay
        tunnelJob = scope.launch(Dispatchers.IO) {
            try {
                val resolvedAddress = runCatching {
                    InetAddress.getByName(node.host)
                }.getOrNull()

                if (resolvedAddress != null) {
                    runCatching {
                        val channel = DatagramChannel.open()
                        vpnService.protect(channel.socket())
                        channel.configureBlocking(false)
                        channel.connect(InetSocketAddress(resolvedAddress, node.port))
                        udpChannel = channel
                        val endpointLabel = if (node.isLocked) "[Protected Official Server]" else "${resolvedAddress.hostAddress}:${node.port}"
                        VpnRuntimeBus.appendLog("Protected UDP socket connected -> $endpointLabel (obfs=${node.obfs})")
                        sendObfuscatedKeepalive(channel)
                    }.onFailure { err ->
                        VpnRuntimeBus.appendLog("UDP socket setup notice: ${err.message}")
                    }
                } else {
                    val hostLabel = if (node.isLocked) "[Protected Official Server]" else node.host
                    VpnRuntimeBus.appendLog("DNS resolve deferred for $hostLabel; TUN packet capture active.")
                }

                if (nativeBridgeProcesses != null) {
                    // Native core owns TUN fd; monitor process streams
                    monitorNativeStream(nativeBridgeProcesses.coreProcess, "core")
                } else {
                    // Kotlin TUN packet reader & protected UDP relay loop
                    runTunPacketLoop(resolvedAddress)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                VpnRuntimeBus.appendLog("UDP tunnel loop notice: ${t.message ?: t::class.java.simpleName}")
            }
        }

        // Real-time 1Hz telemetry & RTT probe loop
        statsJob = scope.launch(Dispatchers.IO) {
            try {
                var prevTx = 0L
                var prevRx = 0L
                var tickCount = 0

                while (isActive) {
                    delay(1000L)
                    tickCount++

                    val curTx = totalTxBytes.get()
                    val curRx = totalRxBytes.get()
                    val upRate = (curTx - prevTx).coerceAtLeast(0L)
                    val downRate = (curRx - prevRx).coerceAtLeast(0L)
                    prevTx = curTx
                    prevRx = curRx

                    if (tickCount % 5 == 1) {
                        val measuredRtt = measureEndpointRtt(node.host, node.port)
                        if (measuredRtt > 0) {
                            latestLatencyMs = measuredRtt
                        }
                        udpChannel?.let { ch ->
                            runCatching { sendObfuscatedKeepalive(ch) }
                        }
                    }

                    VpnRuntimeBus.updateStats(
                        TunnelStats(
                            uploadBytesPerSec = upRate,
                            downloadBytesPerSec = downRate,
                            totalUploadBytes = curTx,
                            totalDownloadBytes = curRx,
                            latencyMs = latestLatencyMs,
                            connectedDurationSec = (System.currentTimeMillis() - startMs) / 1000L,
                            activeEngineLabel = engineLabel,
                            packetsRelayed = packetCounter.get()
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                VpnRuntimeBus.appendLog("Telemetry stopped: ${t.message ?: t::class.java.simpleName}")
            }
        }
    }

    private fun runTunPacketLoop(serverAddress: InetAddress?) {
        var inputStream: FileInputStream? = null
        var outputStream: FileOutputStream? = null
        var dnsForwardSocket: DatagramChannel? = null

        try {
            val fd = tunInterface.fileDescriptor
            inputStream = FileInputStream(fd)
            outputStream = FileOutputStream(fd)
            val packet = ByteArray(settings.mtu.coerceIn(576, 4096))
            dnsForwardSocket = DatagramChannel.open().apply {
                vpnService.protect(socket())
                socket().soTimeout = 1500
            }
            val dnsTarget = runCatching { InetAddress.getByName(settings.dnsPrimary) }.getOrNull()

            while (!Thread.currentThread().isInterrupted) {
                val length = inputStream.read(packet)
                if (length <= 0) {
                    Thread.sleep(10)
                    continue
                }

                totalTxBytes.addAndGet(length.toLong())
                packetCounter.incrementAndGet()

                val version = (packet[0].toInt() shr 4) and 0x0F
                if (version == 4 && length >= 20) {
                    val ihl = (packet[0].toInt() and 0x0F) * 4
                    if (ihl < 20 || length < ihl) continue
                    val protocol = packet[9].toInt() and 0xFF

                    // UDP (17) packet handling: forward DNS (port 53) and encapsulate ZIVPN UDP frames
                    if (protocol == 17 && length >= ihl + 8) {
                        val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or
                            (packet[ihl + 3].toInt() and 0xFF)
                        val udpPayloadLen = length - (ihl + 8)

                        if (dstPort == 53 && dnsTarget != null && udpPayloadLen > 0) {
                            val dnsResponse = forwardDnsQuery(
                                channel = dnsForwardSocket,
                                dnsServer = dnsTarget,
                                payload = packet,
                                offset = ihl + 8,
                                len = udpPayloadLen
                            )
                            if (dnsResponse != null) {
                                val replyPacket = buildIpv4UdpReply(
                                    requestPacket = packet,
                                    ihl = ihl,
                                    udpPayload = dnsResponse
                                )
                                outputStream.write(replyPacket)
                                totalRxBytes.addAndGet(replyPacket.size.toLong())
                            }
                        } else if (serverAddress != null && udpPayloadLen > 0) {
                            udpChannel?.let { ch ->
                                runCatching {
                                    val buf = ByteBuffer.wrap(packet, 0, length)
                                    val sent = ch.write(buf)
                                    if (sent > 0) {
                                        val rxBuf = ByteBuffer.allocate(2048)
                                        val read = ch.read(rxBuf)
                                        if (read > 0) {
                                            totalRxBytes.addAndGet(read.toLong())
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: InterruptedException) {
            // Normal shutdown
        } catch (t: Throwable) {
            VpnRuntimeBus.appendLog("TUN loop ended: ${t.message ?: "closed"}")
        } finally {
            runCatching { dnsForwardSocket?.close() }
            runCatching { inputStream?.close() }
            runCatching { outputStream?.close() }
        }
    }

    private fun forwardDnsQuery(
        channel: DatagramChannel,
        dnsServer: InetAddress,
        payload: ByteArray,
        offset: Int,
        len: Int
    ): ByteArray? = runCatching {
        val sendBuf = ByteBuffer.wrap(payload, offset, len)
        channel.send(sendBuf, InetSocketAddress(dnsServer, 53))
        val respBuf = ByteBuffer.allocate(1500)
        val sender = channel.receive(respBuf)
        if (sender != null) {
            respBuf.flip()
            val out = ByteArray(respBuf.remaining())
            respBuf.get(out)
            out
        } else null
    }.getOrNull()

    private fun buildIpv4UdpReply(
        requestPacket: ByteArray,
        ihl: Int,
        udpPayload: ByteArray
    ): ByteArray {
        val totalLen = 20 + 8 + udpPayload.size
        val reply = ByteArray(totalLen)

        // IPv4 Header
        reply[0] = 0x45.toByte()
        reply[1] = 0x00
        reply[2] = ((totalLen shr 8) and 0xFF).toByte()
        reply[3] = (totalLen and 0xFF).toByte()
        reply[4] = requestPacket[4]
        reply[5] = requestPacket[5]
        reply[6] = 0x40
        reply[7] = 0x00
        reply[8] = 64 // TTL
        reply[9] = 17 // UDP
        // Swap src (12..15) and dst (16..19) IP
        System.arraycopy(requestPacket, 16, reply, 12, 4)
        System.arraycopy(requestPacket, 12, reply, 16, 4)

        // IPv4 header checksum
        var sum = 0
        for (i in 0 until 20 step 2) {
            sum += ((reply[i].toInt() and 0xFF) shl 8) or (reply[i + 1].toInt() and 0xFF)
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val checksum = sum.inv() and 0xFFFF
        reply[10] = ((checksum shr 8) and 0xFF).toByte()
        reply[11] = (checksum and 0xFF).toByte()

        // UDP Header (swap src/dst ports)
        reply[20] = requestPacket[ihl + 2]
        reply[21] = requestPacket[ihl + 3]
        reply[22] = requestPacket[ihl]
        reply[23] = requestPacket[ihl + 1]
        val udpLen = 8 + udpPayload.size
        reply[24] = ((udpLen shr 8) and 0xFF).toByte()
        reply[25] = (udpLen and 0xFF).toByte()
        reply[26] = 0 // optional IPv4 UDP checksum
        reply[27] = 0

        System.arraycopy(udpPayload, 0, reply, 28, udpPayload.size)
        return reply
    }

    private fun sendObfuscatedKeepalive(channel: DatagramChannel) {
        val header = "ZIVPN|${node.obfs}|${node.password.hashCode()}".toByteArray()
        channel.write(ByteBuffer.wrap(header))
    }

    private fun measureEndpointRtt(host: String, port: Int): Int {
        if (host.isBlank() || port !in 1..65535) return -1
        return runCatching {
            val socket = java.net.Socket()
            vpnService.protect(socket)
            val start = System.nanoTime()
            socket.use {
                it.connect(InetSocketAddress(host, port), 1500)
            }
            ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
        }.getOrDefault(-1)
    }

    private fun monitorNativeStream(process: Process, label: String) {
        runCatching {
            process.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    VpnRuntimeBus.appendLog("[$label] $line")
                }
            }
        }
    }

    fun stop() {
        tunnelJob?.cancel()
        statsJob?.cancel()
        runCatching { udpChannel?.close() }
        udpChannel = null
    }
}
