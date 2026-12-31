package com.example.vpn

import android.net.TrafficStats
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
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * TUN packet relay & real-time telemetry engine.
 *
 * - When `libtun2socks.so` is running, native tun2socks owns the TUN fd and this engine monitors
 *   RTT, keepalive probes, and real-time `TrafficStats` upload/download throughput.
 * - When `libhysteria.so` is running on `127.0.0.1:1080` without `libtun2socks.so`, this engine
 *   forwards TUN IPv4 TCP traffic via RFC 1928 SOCKS5 `CONNECT` and UDP traffic (including DNS)
 *   via SOCKS5 `UDP ASSOCIATE` directly through `127.0.0.1:1080`.
 * - When neither native binary is present, falls back cleanly to protected direct DNS/UDP relay.
 */
class ZiVpnUdpTunnelEngine(
    private val vpnService: VpnService,
    private val node: ZiVpnServerNode,
    private val settings: VpnSettings,
    private val tunInterface: ParcelFileDescriptor
) {
    private class TcpSession(
        val key: String,
        val clientIp: ByteArray,
        val remoteIp: ByteArray,
        val clientPort: Int,
        val remotePort: Int,
        var serverSeq: Long,
        var clientAck: Long,
        val socket: Socket,
        var readerJob: Job? = null,
        val closed: AtomicBoolean = AtomicBoolean(false)
    )

    private val tcpSessions = ConcurrentHashMap<String, TcpSession>()
    private val tunWriteLock = Any()

    private var tunnelJob: Job? = null
    private var statsJob: Job? = null
    private var udpChannel: DatagramChannel? = null
    private var socks5UdpControl: Socket? = null
    private var socks5UdpRelay: DatagramChannel? = null
    private var socks5UdpRelayAddr: InetSocketAddress? = null

    private val tunTxBytes = AtomicLong(0L)
    private val tunRxBytes = AtomicLong(0L)
    private val packetCounter = AtomicLong(0L)

    @Volatile
    private var latestLatencyMs: Int = node.latencyMs.takeIf { it > 0 } ?: 0

    @Volatile
    private var stopped: Boolean = false

    fun start(
        scope: CoroutineScope,
        engineLabel: String,
        nativeProcesses: HysteriaCoreBridge.NativeProcesses?,
        socks5Ready: Boolean
    ) {
        val startMs = System.currentTimeMillis()
        stopped = false

        tunnelJob = scope.launch(Dispatchers.IO) {
            try {
                if (nativeProcesses?.hasTun2Socks == true) {
                    VpnRuntimeBus.appendLog("Native tun2socks active; routing all TUN traffic to ${HysteriaCoreBridge.LOCAL_SOCKS_ADDR}.")
                    return@launch
                }

                if (socks5Ready) {
                    VpnRuntimeBus.appendLog("SOCKS5 proxy ready at ${HysteriaCoreBridge.LOCAL_SOCKS_ADDR}; starting TUN -> SOCKS5 relay.")
                } else {
                    val endpointLabel = if (node.isLocked) "[Protected Official Server]" else "${node.host}:${node.port}"
                    val resolvedAddress = runCatching { InetAddress.getByName(node.host) }.getOrNull()
                    if (resolvedAddress != null) {
                        runCatching {
                            val channel = DatagramChannel.open()
                            vpnService.protect(channel.socket())
                            channel.configureBlocking(false)
                            channel.connect(InetSocketAddress(resolvedAddress, node.port))
                            udpChannel = channel
                            VpnRuntimeBus.appendLog("Protected UDP socket ready -> $endpointLabel (obfs=${node.obfs})")
                        }.onFailure { err ->
                            VpnRuntimeBus.appendLog("UDP socket notice: ${err.message}")
                        }
                    }
                }

                runTunPacketLoop(scope, useSocks5 = socks5Ready)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                VpnRuntimeBus.appendLog("TUN relay notice: ${t.message ?: t::class.java.simpleName}")
            }
        }

        // Real-time 1Hz telemetry loop combining TrafficStats & TUN byte counters
        statsJob = scope.launch(Dispatchers.IO) {
            try {
                val baseTotalTx = TrafficStats.getTotalTxBytes()
                val baseTotalRx = TrafficStats.getTotalRxBytes()
                val trafficStatsSupported = baseTotalTx != TrafficStats.UNSUPPORTED.toLong() &&
                    baseTotalRx != TrafficStats.UNSUPPORTED.toLong()

                var prevTx = 0L
                var prevRx = 0L
                var tickCount = 0

                while (isActive && !stopped) {
                    delay(1000L)
                    tickCount++

                    val rawTunTx = tunTxBytes.get()
                    val rawTunRx = tunRxBytes.get()

                    val sysTxDelta = if (trafficStatsSupported) {
                        (TrafficStats.getTotalTxBytes() - baseTotalTx).coerceAtLeast(0L)
                    } else 0L
                    val sysRxDelta = if (trafficStatsSupported) {
                        (TrafficStats.getTotalRxBytes() - baseTotalRx).coerceAtLeast(0L)
                    } else 0L

                    // Use real TUN counters when forwarding in Kotlin, or TrafficStats when tun2socks owns fd
                    val curTx = if (nativeProcesses?.hasTun2Socks == true) sysTxDelta else maxOf(rawTunTx, sysTxDelta)
                    val curRx = if (nativeProcesses?.hasTun2Socks == true) sysRxDelta else maxOf(rawTunRx, sysRxDelta)

                    val upRate = (curTx - prevTx).coerceAtLeast(0L)
                    val downRate = (curRx - prevRx).coerceAtLeast(0L)
                    prevTx = curTx
                    prevRx = curRx

                    if (tickCount % 5 == 1) {
                        val probeHost = if (socks5Ready) HysteriaCoreBridge.LOCAL_SOCKS_HOST else node.host
                        val probePort = if (socks5Ready) HysteriaCoreBridge.LOCAL_SOCKS_PORT else node.port
                        val measured = if (socks5Ready) {
                            // Also probe remote endpoint RTT if possible so latency reflects server hop
                            measureEndpointRtt(node.host, node.port).takeIf { it > 0 }
                                ?: measureEndpointRtt(probeHost, probePort)
                        } else {
                            measureEndpointRtt(probeHost, probePort)
                        }
                        if (measured > 0) {
                            latestLatencyMs = measured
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

    private fun runTunPacketLoop(scope: CoroutineScope, useSocks5: Boolean) {
        var inputStream: FileInputStream? = null
        var outputStream: FileOutputStream? = null
        var directDnsChannel: DatagramChannel? = null

        try {
            val fd = tunInterface.fileDescriptor
            inputStream = FileInputStream(fd)
            outputStream = FileOutputStream(fd)
            val mtu = settings.mtu.coerceIn(1200, 1500)
            val packet = ByteArray(mtu + 64)

            directDnsChannel = DatagramChannel.open().apply {
                vpnService.protect(socket())
                socket().soTimeout = 1500
            }
            val dnsFallback = runCatching {
                InetAddress.getByName(settings.dnsPrimary.ifBlank { "8.8.8.8" })
            }.getOrNull()

            if (useSocks5) {
                setupSocks5UdpRelay()
            }

            while (!stopped && !Thread.currentThread().isInterrupted) {
                val length = inputStream.read(packet)
                if (length <= 0) {
                    Thread.sleep(5)
                    continue
                }

                tunTxBytes.addAndGet(length.toLong())
                packetCounter.incrementAndGet()

                val version = (packet[0].toInt() shr 4) and 0x0F
                if (version != 4 || length < 20) continue
                val ihl = (packet[0].toInt() and 0x0F) * 4
                if (ihl < 20 || length < ihl) continue
                val protocol = packet[9].toInt() and 0xFF

                when (protocol) {
                    6 -> { // TCP
                        if (useSocks5 && length >= ihl + 20) {
                            handleTcpPacket(scope, packet, ihl, length, outputStream, mtu)
                        }
                    }
                    17 -> { // UDP
                        if (length >= ihl + 8) {
                            handleUdpPacket(
                                packet = packet,
                                ihl = ihl,
                                length = length,
                                outputStream = outputStream,
                                useSocks5 = useSocks5,
                                directDnsChannel = directDnsChannel,
                                dnsFallback = dnsFallback
                            )
                        }
                    }
                }
            }
        } catch (_: InterruptedException) {
            // Normal shutdown
        } catch (t: Throwable) {
            if (!stopped) {
                VpnRuntimeBus.appendLog("TUN loop ended: ${t.message ?: "closed"}")
            }
        } finally {
            closeAllTcpSessions()
            runCatching { directDnsChannel?.close() }
            runCatching { socks5UdpRelay?.close() }
            runCatching { socks5UdpControl?.close() }
            runCatching { inputStream?.close() }
            runCatching { outputStream?.close() }
        }
    }

    private fun setupSocks5UdpRelay() {
        runCatching {
            val ctrl = Socket()
            vpnService.protect(ctrl)
            val relayAddr = Socks5PacketUtils.negotiateSocks5UdpAssociate(
                controlSocket = ctrl,
                proxyHost = HysteriaCoreBridge.LOCAL_SOCKS_HOST,
                proxyPort = HysteriaCoreBridge.LOCAL_SOCKS_PORT
            )
            val udp = DatagramChannel.open()
            vpnService.protect(udp.socket())
            udp.socket().soTimeout = 1500
            socks5UdpControl = ctrl
            socks5UdpRelay = udp
            socks5UdpRelayAddr = relayAddr
            VpnRuntimeBus.appendLog("SOCKS5 UDP associate active -> ${relayAddr.hostString}:${relayAddr.port}")
        }.onFailure { err ->
            VpnRuntimeBus.appendLog("SOCKS5 UDP associate unavailable (${err.message}); DNS uses protected direct socket.")
        }
    }

    private fun handleUdpPacket(
        packet: ByteArray,
        ihl: Int,
        length: Int,
        outputStream: FileOutputStream,
        useSocks5: Boolean,
        directDnsChannel: DatagramChannel,
        dnsFallback: InetAddress?
    ) {
        val srcIp = Socks5PacketUtils.readIpv4(packet, 12)
        val dstIp = Socks5PacketUtils.readIpv4(packet, 16)
        val srcPort = Socks5PacketUtils.readUInt16(packet, ihl)
        val dstPort = Socks5PacketUtils.readUInt16(packet, ihl + 2)
        val payloadOffset = ihl + 8
        val payloadLen = length - payloadOffset
        if (payloadLen <= 0) return

        val responsePayload: ByteArray? = if (useSocks5 && socks5UdpRelay != null && socks5UdpRelayAddr != null) {
            forwardUdpViaSocks5(
                relay = socks5UdpRelay!!,
                relayAddr = socks5UdpRelayAddr!!,
                dstIp = dstIp,
                dstPort = dstPort,
                packet = packet,
                offset = payloadOffset,
                len = payloadLen
            )
        } else {
            null
        } ?: if (dstPort == 53 && dnsFallback != null) {
            forwardDnsDirect(directDnsChannel, dnsFallback, packet, payloadOffset, payloadLen)
        } else {
            null
        }

        if (responsePayload != null) {
            val replyPacket = Socks5PacketUtils.buildIpv4UdpPacket(
                srcIp = dstIp,
                dstIp = srcIp,
                srcPort = dstPort,
                dstPort = srcPort,
                udpPayload = responsePayload
            )
            writeToTun(outputStream, replyPacket)
        } else if (!useSocks5) {
            udpChannel?.let { ch ->
                runCatching {
                    val sent = ch.write(ByteBuffer.wrap(packet, 0, length))
                    if (sent > 0) {
                        val rxBuf = ByteBuffer.allocate(2048)
                        val read = ch.read(rxBuf)
                        if (read > 0) tunRxBytes.addAndGet(read.toLong())
                    }
                }
            }
        }
    }

    private fun handleTcpPacket(
        scope: CoroutineScope,
        packet: ByteArray,
        ihl: Int,
        length: Int,
        outputStream: FileOutputStream,
        mtu: Int
    ) {
        val srcIp = Socks5PacketUtils.readIpv4(packet, 12)
        val dstIp = Socks5PacketUtils.readIpv4(packet, 16)
        val srcPort = Socks5PacketUtils.readUInt16(packet, ihl)
        val dstPort = Socks5PacketUtils.readUInt16(packet, ihl + 2)
        val seqNum = Socks5PacketUtils.readUInt32(packet, ihl + 4)
        val dataOffset = ((packet[ihl + 12].toInt() and 0xF0) ushr 4) * 4
        if (dataOffset < 20 || length < ihl + dataOffset) return
        val flags = packet[ihl + 13].toInt() and 0xFF
        val payloadOffset = ihl + dataOffset
        val payloadLen = length - payloadOffset

        val key = "${Socks5PacketUtils.ipv4ToString(srcIp)}:$srcPort->${Socks5PacketUtils.ipv4ToString(dstIp)}:$dstPort"

        val isSyn = (flags and Socks5PacketUtils.FLAG_SYN) != 0
        val isAck = (flags and Socks5PacketUtils.FLAG_ACK) != 0
        val isFin = (flags and Socks5PacketUtils.FLAG_FIN) != 0
        val isRst = (flags and Socks5PacketUtils.FLAG_RST) != 0

        if (isRst) {
            closeTcpSession(key, sendFin = false, outputStream = null)
            return
        }

        if (isSyn && !isAck) {
            if (tcpSessions.containsKey(key) || tcpSessions.size >= 64) {
                return
            }
            scope.launch(Dispatchers.IO) {
                openTcpSession(
                    scope = scope,
                    key = key,
                    clientIp = srcIp,
                    remoteIp = dstIp,
                    clientPort = srcPort,
                    remotePort = dstPort,
                    initialClientSeq = seqNum,
                    outputStream = outputStream,
                    mtu = mtu
                )
            }
            return
        }

        val session = tcpSessions[key] ?: return

        if (payloadLen > 0) {
            runCatching {
                session.socket.getOutputStream().write(packet, payloadOffset, payloadLen)
                session.socket.getOutputStream().flush()
                synchronized(session) {
                    session.clientAck = (seqNum + payloadLen) and 0xFFFFFFFFL
                    val ackPkt = Socks5PacketUtils.buildIpv4TcpPacket(
                        srcIp = session.remoteIp,
                        dstIp = session.clientIp,
                        srcPort = session.remotePort,
                        dstPort = session.clientPort,
                        seqNum = session.serverSeq,
                        ackNum = session.clientAck,
                        flags = Socks5PacketUtils.FLAG_ACK
                    )
                    writeToTun(outputStream, ackPkt)
                }
            }.onFailure {
                closeTcpSession(key, sendFin = true, outputStream = outputStream)
            }
        }

        if (isFin) {
            synchronized(session) {
                session.clientAck = (seqNum + payloadLen + 1) and 0xFFFFFFFFL
            }
            closeTcpSession(key, sendFin = true, outputStream = outputStream)
        }
    }

    private fun openTcpSession(
        scope: CoroutineScope,
        key: String,
        clientIp: ByteArray,
        remoteIp: ByteArray,
        clientPort: Int,
        remotePort: Int,
        initialClientSeq: Long,
        outputStream: FileOutputStream,
        mtu: Int
    ) {
        val socksSocket = runCatching {
            Socks5PacketUtils.performSocks5Connect(
                proxyHost = HysteriaCoreBridge.LOCAL_SOCKS_HOST,
                proxyPort = HysteriaCoreBridge.LOCAL_SOCKS_PORT,
                dstIp = remoteIp,
                dstPort = remotePort,
                connectTimeoutMs = 3500,
                socketFactory = {
                    Socket().also { vpnService.protect(it) }
                }
            )
        }.getOrElse {
            val rst = Socks5PacketUtils.buildIpv4TcpPacket(
                srcIp = remoteIp,
                dstIp = clientIp,
                srcPort = remotePort,
                dstPort = clientPort,
                seqNum = 0L,
                ackNum = (initialClientSeq + 1L) and 0xFFFFFFFFL,
                flags = Socks5PacketUtils.FLAG_RST or Socks5PacketUtils.FLAG_ACK
            )
            writeToTun(outputStream, rst)
            return
        }

        val initialServerSeq = (System.nanoTime() and 0x7FFFFFFFL)
        val session = TcpSession(
            key = key,
            clientIp = clientIp,
            remoteIp = remoteIp,
            clientPort = clientPort,
            remotePort = remotePort,
            serverSeq = initialServerSeq,
            clientAck = (initialClientSeq + 1L) and 0xFFFFFFFFL,
            socket = socksSocket
        )
        tcpSessions[key] = session

        synchronized(session) {
            val synAck = Socks5PacketUtils.buildIpv4TcpPacket(
                srcIp = remoteIp,
                dstIp = clientIp,
                srcPort = remotePort,
                dstPort = clientPort,
                seqNum = session.serverSeq,
                ackNum = session.clientAck,
                flags = Socks5PacketUtils.FLAG_SYN or Socks5PacketUtils.FLAG_ACK
            )
            session.serverSeq = (session.serverSeq + 1L) and 0xFFFFFFFFL
            writeToTun(outputStream, synAck)
        }

        val maxChunk = (mtu - 64).coerceIn(512, 1400)
        session.readerJob = scope.launch(Dispatchers.IO) {
            val buf = ByteArray(maxChunk)
            try {
                val input = socksSocket.getInputStream()
                while (isActive && !stopped && !session.closed.get()) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    synchronized(session) {
                        val dataPkt = Socks5PacketUtils.buildIpv4TcpPacket(
                            srcIp = session.remoteIp,
                            dstIp = session.clientIp,
                            srcPort = session.remotePort,
                            dstPort = session.clientPort,
                            seqNum = session.serverSeq,
                            ackNum = session.clientAck,
                            flags = Socks5PacketUtils.FLAG_PSH or Socks5PacketUtils.FLAG_ACK,
                            payload = buf,
                            payloadOffset = 0,
                            payloadLength = read
                        )
                        session.serverSeq = (session.serverSeq + read.toLong()) and 0xFFFFFFFFL
                        writeToTun(outputStream, dataPkt)
                    }
                }
            } catch (_: Throwable) {
                // Socket closed
            } finally {
                closeTcpSession(key, sendFin = true, outputStream = outputStream)
            }
        }
    }

    private fun closeTcpSession(
        key: String,
        sendFin: Boolean,
        outputStream: FileOutputStream?
    ) {
        val session = tcpSessions.remove(key) ?: return
        if (!session.closed.compareAndSet(false, true)) return
        if (sendFin && outputStream != null && !stopped) {
            runCatching {
                synchronized(session) {
                    val finAck = Socks5PacketUtils.buildIpv4TcpPacket(
                        srcIp = session.remoteIp,
                        dstIp = session.clientIp,
                        srcPort = session.remotePort,
                        dstPort = session.clientPort,
                        seqNum = session.serverSeq,
                        ackNum = session.clientAck,
                        flags = Socks5PacketUtils.FLAG_FIN or Socks5PacketUtils.FLAG_ACK
                    )
                    session.serverSeq = (session.serverSeq + 1L) and 0xFFFFFFFFL
                    writeToTun(outputStream, finAck)
                }
            }
        }
        runCatching { session.readerJob?.cancel() }
        runCatching { session.socket.close() }
    }

    private fun closeAllTcpSessions() {
        tcpSessions.keys.toList().forEach { key ->
            closeTcpSession(key, sendFin = false, outputStream = null)
        }
        tcpSessions.clear()
    }

    private fun writeToTun(outputStream: FileOutputStream, data: ByteArray) {
        if (stopped) return
        synchronized(tunWriteLock) {
            runCatching {
                outputStream.write(data)
                tunRxBytes.addAndGet(data.size.toLong())
            }
        }
    }

    private fun forwardUdpViaSocks5(
        relay: DatagramChannel,
        relayAddr: InetSocketAddress,
        dstIp: ByteArray,
        dstPort: Int,
        packet: ByteArray,
        offset: Int,
        len: Int
    ): ByteArray? = runCatching {
        val wrapped = Socks5PacketUtils.wrapSocks5UdpDatagram(dstIp, dstPort, packet, offset, len)
        relay.send(ByteBuffer.wrap(wrapped), relayAddr)
        val respBuf = ByteBuffer.allocate(2048)
        val sender = relay.receive(respBuf)
        if (sender != null) {
            respBuf.flip()
            val raw = ByteArray(respBuf.remaining())
            respBuf.get(raw)
            Socks5PacketUtils.unwrapSocks5UdpPayload(raw, raw.size)
        } else null
    }.getOrNull()

    private fun forwardDnsDirect(
        channel: DatagramChannel,
        dnsServer: InetAddress,
        payload: ByteArray,
        offset: Int,
        len: Int
    ): ByteArray? = runCatching {
        channel.send(ByteBuffer.wrap(payload, offset, len), InetSocketAddress(dnsServer, 53))
        val respBuf = ByteBuffer.allocate(1500)
        val sender = channel.receive(respBuf)
        if (sender != null) {
            respBuf.flip()
            val out = ByteArray(respBuf.remaining())
            respBuf.get(out)
            out
        } else null
    }.getOrNull()

    private fun measureEndpointRtt(host: String, port: Int): Int {
        if (host.isBlank() || port !in 1..65535) return -1
        return runCatching {
            val socket = Socket()
            vpnService.protect(socket)
            val start = System.nanoTime()
            socket.use {
                it.connect(InetSocketAddress(host, port), 1500)
            }
            ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
        }.getOrDefault(-1)
    }

    fun stop() {
        stopped = true
        tunnelJob?.cancel()
        statsJob?.cancel()
        closeAllTcpSessions()
        runCatching { socks5UdpRelay?.close() }
        runCatching { socks5UdpControl?.close() }
        runCatching { udpChannel?.close() }
        socks5UdpRelay = null
        socks5UdpControl = null
        udpChannel = null
    }
}
