package com.example.vpn

import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Pure-JVM RFC 1928 SOCKS5 protocol helpers and IPv4/TCP/UDP packet builders with valid checksums.
 */
object Socks5PacketUtils {

    const val FLAG_FIN = 0x01
    const val FLAG_SYN = 0x02
    const val FLAG_RST = 0x04
    const val FLAG_PSH = 0x08
    const val FLAG_ACK = 0x10

    fun wrapSocks5UdpDatagram(
        dstIp: ByteArray,
        dstPort: Int,
        payload: ByteArray,
        payloadOffset: Int = 0,
        payloadLength: Int = payload.size - payloadOffset
    ): ByteArray {
        val out = ByteArray(10 + payloadLength)
        out[0] = 0x00 // RSV
        out[1] = 0x00 // RSV
        out[2] = 0x00 // FRAG
        out[3] = 0x01 // ATYP IPv4
        System.arraycopy(dstIp, 0, out, 4, 4)
        out[8] = ((dstPort shr 8) and 0xFF).toByte()
        out[9] = (dstPort and 0xFF).toByte()
        System.arraycopy(payload, payloadOffset, out, 10, payloadLength)
        return out
    }

    fun unwrapSocks5UdpPayload(datagram: ByteArray, length: Int): ByteArray? {
        if (length < 10) return null
        val frag = datagram[2].toInt() and 0xFF
        if (frag != 0) return null
        val headerSize = when (datagram[3].toInt() and 0xFF) {
            0x01 -> 4 + 4 + 2 // IPv4
            0x04 -> 4 + 16 + 2 // IPv6
            0x03 -> { // Domain
                if (length < 5) return null
                val domainLen = datagram[4].toInt() and 0xFF
                5 + domainLen + 2
            }
            else -> return null
        }
        if (length < headerSize) return null
        return datagram.copyOfRange(headerSize, length)
    }

    fun performSocks5Connect(
        proxyHost: String,
        proxyPort: Int,
        dstIp: ByteArray,
        dstPort: Int,
        connectTimeoutMs: Int = 3000,
        socketFactory: () -> Socket = { Socket() }
    ): Socket {
        val socket = socketFactory()
        try {
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(proxyHost, proxyPort), connectTimeoutMs)
            val input = DataInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            // Greeting: VER=5, NMETHODS=1, METHOD=0 (no auth)
            output.write(byteArrayOf(0x05, 0x01, 0x00))
            output.flush()
            val greetReply = ByteArray(2)
            input.readFully(greetReply)
            if (greetReply[0] != 0x05.toByte() || greetReply[1] != 0x00.toByte()) {
                throw IOException("SOCKS5 auth negotiation failed")
            }

            // CONNECT IPv4
            val req = ByteArray(10)
            req[0] = 0x05
            req[1] = 0x01 // CONNECT
            req[2] = 0x00
            req[3] = 0x01 // IPv4
            System.arraycopy(dstIp, 0, req, 4, 4)
            req[8] = ((dstPort shr 8) and 0xFF).toByte()
            req[9] = (dstPort and 0xFF).toByte()
            output.write(req)
            output.flush()

            readSocks5CommandReply(input)
            return socket
        } catch (t: Throwable) {
            runCatching { socket.close() }
            throw t
        }
    }

    fun negotiateSocks5UdpAssociate(
        controlSocket: Socket,
        proxyHost: String,
        proxyPort: Int
    ): InetSocketAddress {
        controlSocket.connect(InetSocketAddress(proxyHost, proxyPort), 2500)
        val input = DataInputStream(controlSocket.getInputStream())
        val output: OutputStream = controlSocket.getOutputStream()

        output.write(byteArrayOf(0x05, 0x01, 0x00))
        output.flush()
        val greet = ByteArray(2)
        input.readFully(greet)
        if (greet[0] != 0x05.toByte() || greet[1] != 0x00.toByte()) {
            throw IOException("SOCKS5 UDP greeting failed")
        }

        // UDP ASSOCIATE with 0.0.0.0:0
        output.write(byteArrayOf(0x05, 0x03, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
        output.flush()

        val (boundAddr, boundPort) = readSocks5CommandReply(input)
        val relayHost = if (boundAddr == null || boundAddr.isAnyLocalAddress) {
            proxyHost
        } else {
            boundAddr.hostAddress ?: proxyHost
        }
        return InetSocketAddress(relayHost, boundPort)
    }

    private fun readSocks5CommandReply(input: DataInputStream): Pair<InetAddress?, Int> {
        val header = ByteArray(4)
        input.readFully(header)
        if (header[0] != 0x05.toByte() || header[1] != 0x00.toByte()) {
            throw IOException("SOCKS5 command rejected (rep=${header[1].toInt() and 0xFF})")
        }
        val addr: InetAddress? = when (header[3].toInt() and 0xFF) {
            0x01 -> {
                val b = ByteArray(4)
                input.readFully(b)
                runCatching { InetAddress.getByAddress(b) }.getOrNull()
            }
            0x04 -> {
                val b = ByteArray(16)
                input.readFully(b)
                runCatching { InetAddress.getByAddress(b) }.getOrNull()
            }
            0x03 -> {
                val len = input.readUnsignedByte()
                val domain = ByteArray(len)
                input.readFully(domain)
                runCatching { InetAddress.getByName(String(domain, Charsets.UTF_8)) }.getOrNull()
            }
            else -> throw IOException("Unsupported SOCKS5 ATYP=${header[3].toInt() and 0xFF}")
        }
        val port = input.readUnsignedShort()
        return addr to port
    }

    fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        udpPayload: ByteArray
    ): ByteArray {
        val totalLen = 20 + 8 + udpPayload.size
        val pkt = ByteArray(totalLen)
        writeIpv4Header(pkt, totalLen, protocol = 17, srcIp = srcIp, dstIp = dstIp)

        pkt[20] = ((srcPort shr 8) and 0xFF).toByte()
        pkt[21] = (srcPort and 0xFF).toByte()
        pkt[22] = ((dstPort shr 8) and 0xFF).toByte()
        pkt[23] = (dstPort and 0xFF).toByte()
        val udpLen = 8 + udpPayload.size
        pkt[24] = ((udpLen shr 8) and 0xFF).toByte()
        pkt[25] = (udpLen and 0xFF).toByte()
        pkt[26] = 0
        pkt[27] = 0

        System.arraycopy(udpPayload, 0, pkt, 28, udpPayload.size)
        return pkt
    }

    fun buildIpv4TcpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        seqNum: Long,
        ackNum: Long,
        flags: Int,
        payload: ByteArray = ByteArray(0),
        payloadOffset: Int = 0,
        payloadLength: Int = payload.size - payloadOffset,
        windowSize: Int = 65535
    ): ByteArray {
        val tcpLen = 20 + payloadLength
        val totalLen = 20 + tcpLen
        val pkt = ByteArray(totalLen)
        writeIpv4Header(pkt, totalLen, protocol = 6, srcIp = srcIp, dstIp = dstIp)

        pkt[20] = ((srcPort shr 8) and 0xFF).toByte()
        pkt[21] = (srcPort and 0xFF).toByte()
        pkt[22] = ((dstPort shr 8) and 0xFF).toByte()
        pkt[23] = (dstPort and 0xFF).toByte()
        writeUInt32(pkt, 24, seqNum)
        writeUInt32(pkt, 28, ackNum)
        pkt[32] = 0x50.toByte() // Data offset = 5 (20 bytes)
        pkt[33] = (flags and 0xFF).toByte()
        pkt[34] = ((windowSize shr 8) and 0xFF).toByte()
        pkt[35] = (windowSize and 0xFF).toByte()
        pkt[36] = 0
        pkt[37] = 0
        pkt[38] = 0
        pkt[39] = 0

        if (payloadLength > 0) {
            System.arraycopy(payload, payloadOffset, pkt, 40, payloadLength)
        }

        val tcpChecksum = computeTcpChecksum(srcIp, dstIp, pkt, 20, tcpLen)
        pkt[36] = ((tcpChecksum shr 8) and 0xFF).toByte()
        pkt[37] = (tcpChecksum and 0xFF).toByte()
        return pkt
    }

    private fun writeIpv4Header(
        pkt: ByteArray,
        totalLen: Int,
        protocol: Int,
        srcIp: ByteArray,
        dstIp: ByteArray
    ) {
        pkt[0] = 0x45.toByte()
        pkt[1] = 0x00
        pkt[2] = ((totalLen shr 8) and 0xFF).toByte()
        pkt[3] = (totalLen and 0xFF).toByte()
        pkt[4] = 0x00
        pkt[5] = 0x00
        pkt[6] = 0x40
        pkt[7] = 0x00
        pkt[8] = 64
        pkt[9] = protocol.toByte()
        pkt[10] = 0
        pkt[11] = 0
        System.arraycopy(srcIp, 0, pkt, 12, 4)
        System.arraycopy(dstIp, 0, pkt, 16, 4)

        val checksum = onesComplementChecksum(pkt, 0, 20)
        pkt[10] = ((checksum shr 8) and 0xFF).toByte()
        pkt[11] = (checksum and 0xFF).toByte()
    }

    fun computeTcpChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        tcpSegment: ByteArray,
        offset: Int,
        length: Int
    ): Int {
        var sum = 0L
        // Pseudo header: src IP (4) + dst IP (4) + zero + protocol (6) + TCP length
        for (i in 0 until 4 step 2) {
            sum += ((srcIp[i].toInt() and 0xFF) shl 8) or (srcIp[i + 1].toInt() and 0xFF)
            sum += ((dstIp[i].toInt() and 0xFF) shl 8) or (dstIp[i + 1].toInt() and 0xFF)
        }
        sum += 6L
        sum += length.toLong()
        sum += sumWords(tcpSegment, offset, length)
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFFL) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFFL).toInt()
    }

    fun onesComplementChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = sumWords(data, offset, length)
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFFL) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFFL).toInt()
    }

    private fun sumWords(data: ByteArray, offset: Int, length: Int): Long {
        var sum = 0L
        var i = 0
        while (i + 1 < length) {
            sum += ((data[offset + i].toInt() and 0xFF) shl 8) or (data[offset + i + 1].toInt() and 0xFF)
            i += 2
        }
        if (i < length) {
            sum += (data[offset + i].toInt() and 0xFF) shl 8
        }
        return sum
    }

    fun readUInt16(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

    fun readUInt32(data: ByteArray, offset: Int): Long =
        ((data[offset].toLong() and 0xFFL) shl 24) or
            ((data[offset + 1].toLong() and 0xFFL) shl 16) or
            ((data[offset + 2].toLong() and 0xFFL) shl 8) or
            (data[offset + 3].toLong() and 0xFFL)

    private fun writeUInt32(data: ByteArray, offset: Int, value: Long) {
        data[offset] = ((value ushr 24) and 0xFFL).toByte()
        data[offset + 1] = ((value ushr 16) and 0xFFL).toByte()
        data[offset + 2] = ((value ushr 8) and 0xFFL).toByte()
        data[offset + 3] = (value and 0xFFL).toByte()
    }

    fun readIpv4(data: ByteArray, offset: Int): ByteArray = data.copyOfRange(offset, offset + 4)

    fun ipv4ToString(ip: ByteArray): String =
        "${ip[0].toInt() and 0xFF}.${ip[1].toInt() and 0xFF}.${ip[2].toInt() and 0xFF}.${ip[3].toInt() and 0xFF}"
}
