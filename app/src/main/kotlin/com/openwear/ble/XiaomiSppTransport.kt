package com.openwear.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Classic Bluetooth SPP (RFCOMM) transport for Xiaomi / Redmi Watch 3 Active (lchz.watch.m65a).
 * Frames packets using the observed BADCFE01 8-byte header observed in Mi Fitness Transfer.device.log.
 */
class XiaomiSppTransport(
    private val protocol: XiaomiBleProtocol,
    private val log: (String) -> Unit,
    private val onConnected: (BluetoothDevice) -> Unit,
    private val onDisconnected: (String) -> Unit,
    private val onAuthState: (String) -> Unit,
    private val onTelemetry: (battery: Int?, steps: Int?, hr: Int?) -> Unit
) {
    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
        private val MAGIC = byteArrayOf(0xBA.toByte(), 0xDC.toByte(), 0xFE.toByte(), 0x01)
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var socket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var readJob: Job? = null
    private var txSn: Byte = 0

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice, authKeyHex: String) {
        disconnect()
        if (!protocol.setAuthKeyHex(authKeyHex)) {
            onAuthState("Enter valid 32-char Auth Key first")
            return
        }
        onAuthState("Connecting SPP socket to ${device.name ?: device.address}...")
        scope.launch {
            try {
                runCatching { BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery() }
                val sock = runCatching {
                    device.createRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
                }.getOrElse {
                    // Fallback RFCOMM channel 1 reflection if standard SPP UUID isn't advertised
                    val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                    (m.invoke(device, 1) as BluetoothSocket).also { it.connect() }
                }
                socket = sock
                outputStream = sock.outputStream
                log("SPP CONNECTED to ${device.name} (${device.address})")
                onConnected(device)
                onAuthState("SPP connected — starting WearAuth...")
                startReadLoop(sock.inputStream)

                // Send initial WearAuth / Nonce packet wrapped in BADCFE01 frame
                sendSppFrame(channelFlags = 0x82.toByte(), opCode = 0x02, payload = protocol.buildAuthStartPacket())
            } catch (e: Exception) {
                log("SPP CONNECT FAILED: ${e.message}")
                onAuthState("SPP connect failed: ${e.message}")
                disconnect()
                onDisconnected(e.message ?: "SPP failed")
            }
        }
    }

    fun sendNotification(title: String, body: String) {
        val pkt = protocol.buildNotificationPacket(title, body) ?: return
        scope.launch {
            sendSppFrame(channelFlags = 0x82.toByte(), opCode = 0x02, payload = pkt)
        }
    }

    fun disconnect() {
        readJob?.cancel()
        readJob = null
        runCatching { socket?.close() }
        socket = null
        outputStream = null
        protocol.resetSession()
    }

    private fun startReadLoop(input: InputStream) {
        readJob = scope.launch {
            val buf = ByteArray(4096)
            val acc = mutableListOf<Byte>()
            try {
                while (isActive) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    val chunkHex = (0 until n).joinToString(" ") { "%02X".format(buf[it]) }
                    log("SPP RAW RX ($n B): $chunkHex")
                    for (i in 0 until n) acc.add(buf[i])
                    parseAccumulatedFrames(acc)
                }
            } catch (e: Exception) {
                log("SPP READ ENDED: ${e.message}")
            } finally {
                onDisconnected("SPP disconnected")
            }
        }
    }

    private fun parseAccumulatedFrames(acc: MutableList<Byte>) {
        while (acc.size >= 8) {
            // Find magic BADCFE01
            val idx = findMagic(acc)
            if (idx < 0) {
                acc.clear()
                return
            }
            if (idx > 0) {
                repeat(idx) { acc.removeAt(0) }
            }
            if (acc.size < 8) return
            val dataLen = (acc[5].toInt() and 0xFF) or ((acc[6].toInt() and 0xFF) shl 8)
            val totalLen = dataLen + 8
            if (dataLen <= 0 || dataLen > 4096) {
                acc.removeAt(0)
                continue
            }
            if (acc.size < totalLen) return

            val frame = ByteArray(totalLen) { acc[it] }
            repeat(totalLen) { acc.removeAt(0) }

            // Frame layout: [BA DC FE 01 (4)] [flags (1)] [dataLen LE (2)] [opCode (1)] [opCodeSN (1)] [dataType (1)] [payload (dataLen-3)] [tail (1)]
            if (totalLen < 11) continue
            val payload = frame.copyOfRange(10, totalLen - 1)
            val hdrHex = frame.copyOfRange(0, 10).joinToString("") { "%02X".format(it) }
            log("SPP RX [$hdrHex] (${payload.size}B)")

            val res = protocol.handleIncoming(payload)
            res.outgoingPackets.forEach { outPkt ->
                sendSppFrame(channelFlags = 0x82.toByte(), opCode = 0x02, payload = outPkt)
            }
            if (res.authSucceeded) {
                onAuthState("Authenticated (Redmi SPP session active)")
                protocol.buildTimeSyncPacket()?.let { tsPkt ->
                    sendSppFrame(channelFlags = 0x82.toByte(), opCode = 0x02, payload = tsPkt)
                }
            }
            if (res.batteryPercent != null || res.steps != null || res.heartRate != null) {
                onTelemetry(res.batteryPercent, res.steps, res.heartRate)
            }
        }
    }

    private fun findMagic(acc: List<Byte>): Int {
        for (i in 0..(acc.size - 4)) {
            if (acc[i] == MAGIC[0] && acc[i + 1] == MAGIC[1] && acc[i + 2] == MAGIC[2] && acc[i + 3] == MAGIC[3]) {
                return i
            }
        }
        return -1
    }

    private fun sendSppFrame(channelFlags: Byte, opCode: Byte, payload: ByteArray) {
        val os = outputStream ?: return
        // Strip 2-byte BLE framing prefix if present so SppPacket carries pure protobuf payload
        val body = if (payload.size >= 2 && payload[0] == 0x00.toByte() && (payload[1] == 0x00.toByte() || payload[1] == 0x01.toByte())) {
            payload.copyOfRange(2, payload.size)
        } else {
            payload
        }
        val dataLen = body.size + 3 // opCode (1) + opCodeSN (1) + dataType (1) + body
        val frame = ByteArray(8 + dataLen) // 7-byte header + dataLen + 1-byte tail
        System.arraycopy(MAGIC, 0, frame, 0, 4)
        frame[4] = channelFlags
        frame[5] = (dataLen and 0xFF).toByte()
        frame[6] = ((dataLen shr 8) and 0xFF).toByte()
        frame[7] = opCode
        frame[8] = txSn
        frame[9] = 0x02 // dataType = 2 (Protobuf)
        System.arraycopy(body, 0, frame, 10, body.size)
        var xor = 0
        for (i in 4 until frame.size - 1) xor = xor xor (frame[i].toInt() and 0xFF)
        frame[frame.size - 1] = (xor and 0xFF).toByte()
        txSn++
        runCatching {
            os.write(frame)
            os.flush()
            log("SPP TX [BADCFE01] dataLen=$dataLen body=${body.size} op=${"%02X".format(opCode)}")
        }.onFailure { e ->
            log("SPP TX ERROR: ${e.message}")
        }
    }
}
