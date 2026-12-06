package com.openwear.ble

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Xiaomi / Redmi Watch 3 Active (M2235W1) Protobuf + HMAC-SHA256 + AES-128-CCM BLE protocol handler.
 * Operates over GATT service 0xFE95 (write 0x0052, notify 0x0051).
 */
class XiaomiBleProtocol(
    private val log: (String) -> Unit
) {
    private var authKeyBytes: ByteArray? = null
    private var clientNonce: ByteArray = ByteArray(16)
    private var watchNonce: ByteArray = ByteArray(16)

    private var decryptKey: ByteArray? = null
    private var encryptKey: ByteArray? = null
    private var decryptIv: ByteArray? = null
    private var encryptIv: ByteArray? = null

    private var txCounter: Int = 0
    private var rxCounter: Int = 0
    var isAuthenticated: Boolean = false
        private set

    fun setAuthKeyHex(hex: String): Boolean {
        val clean = hex.trim().lowercase().filter { it in '0'..'9' || it in 'a'..'f' }
        if (clean.length != 32) {
            authKeyBytes = null
            return false
        }
        authKeyBytes = ByteArray(16) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return true
    }

    fun resetSession() {
        isAuthenticated = false
        decryptKey = null
        encryptKey = null
        decryptIv = null
        encryptIv = null
        txCounter = 0
        rxCounter = 0
    }

    /**
     * Step 1: Build initial Auth Nonce request (Command type=1, subtype=26).
     */
    fun buildAuthStartPacket(): ByteArray {
        resetSession()
        SecureRandom().nextBytes(clientNonce)
        // PhoneNonce: field 1 (bytes clientNonce)
        val phoneNonce = pbFieldBytes(1, clientNonce)
        // Auth: field 1 = userId(0), field 2 = phoneNonce
        val auth = pbFieldBytes(2, phoneNonce)
        // Command: field 1 = type(1=AUTH), field 2 = subtype(26), field 3 = auth
        val cmd = pbFieldVarint(1, 1) + pbFieldVarint(2, 26) + pbFieldBytes(3, auth)
        return frameUnencrypted(cmd)
    }

    /**
     * Process incoming 0x0051 notification packet.
     * Returns optional response packet(s) to send back, plus decoded telemetry summary.
     */
    data class HandleResult(
        val outgoingPackets: List<ByteArray> = emptyList(),
        val authSucceeded: Boolean = false,
        val batteryPercent: Int? = null,
        val steps: Int? = null,
        val heartRate: Int? = null
    )

    fun handleIncoming(raw: ByteArray): HandleResult {
        if (raw.size < 4) return HandleResult()
        // Strip 2-byte/4-byte framing header if present; inspect payload
        val payload = if (raw.size > 4 && (raw[0].toInt() and 0xFF) == 0x00 && (raw[1].toInt() and 0xFF) == 0x00) {
            raw.copyOfRange(2, raw.size)
        } else {
            raw
        }

        if (!isAuthenticated) {
            val fields = parsePbFields(payload)
            // WatchNonce nested inside Auth response (field 3 -> field 3 -> field 1 = watchNonce, field 2 = watchHmac)
            val authBytes = fields[3]?.firstOrNull() ?: payload
            val authFields = parsePbFields(authBytes)
            val watchNonceMsg = authFields[3]?.firstOrNull()
            if (watchNonceMsg != null) {
                val wnFields = parsePbFields(watchNonceMsg)
                val wNonce = wnFields[1]?.firstOrNull()
                if (wNonce != null && wNonce.size >= 16) {
                    watchNonce = wNonce.copyOfRange(0, 16)
                    val key = authKeyBytes
                    if (key == null) {
                        log("XIAOMI AUTH BLOCKED: 32-char Auth Key not configured")
                        return HandleResult()
                    }
                    deriveSessionKeys(key, clientNonce, watchNonce)
                    val verifyPacket = buildAuthVerifyPacket(key)
                    isAuthenticated = true
                    log("XIAOMI AUTH KEYS DERIVED — sending HMAC verification")
                    return HandleResult(outgoingPackets = listOf(verifyPacket), authSucceeded = true)
                }
            }
            log("XIAOMI RX (pre-auth): ${raw.joinToString(" ") { "%02X".format(it) }}")
            return HandleResult()
        }

        // Encrypted session packet
        val decrypted = decryptPacket(payload)
        if (decrypted == null) {
            log("XIAOMI RX (raw/unparsed): ${raw.joinToString(" ") { "%02X".format(it) }}")
            return HandleResult()
        }
        val fields = parsePbFields(decrypted)
        val cmdType = fields[1]?.firstOrNull()?.let { readVarint(it) } ?: -1
        val subType = fields[2]?.firstOrNull()?.let { readVarint(it) } ?: -1
        log("XIAOMI CMD type=$cmdType sub=$subType len=${decrypted.size}")

        // Extract battery / steps / HR if present in system or health response
        var bat: Int? = null
        var stepsVal: Int? = null
        var hrVal: Int? = null
        if (cmdType == 2L && subType == 3L) { // Battery / Status
            val statusBytes = fields[4]?.firstOrNull()
            if (statusBytes != null) {
                val sf = parsePbFields(statusBytes)
                bat = sf[1]?.firstOrNull()?.let { readVarint(it).toInt() }?.takeIf { it in 0..100 }
            }
        }
        return HandleResult(batteryPercent = bat, steps = stepsVal, heartRate = hrVal)
    }

    fun buildTimeSyncPacket(): ByteArray? {
        if (!isAuthenticated) return null
        val cal = java.util.Calendar.getInstance()
        val dateBytes = pbFieldVarint(1, cal.get(java.util.Calendar.YEAR).toLong()) +
            pbFieldVarint(2, (cal.get(java.util.Calendar.MONTH) + 1).toLong()) +
            pbFieldVarint(3, cal.get(java.util.Calendar.DAY_OF_MONTH).toLong())
        val timeBytes = pbFieldVarint(1, cal.get(java.util.Calendar.HOUR_OF_DAY).toLong()) +
            pbFieldVarint(2, cal.get(java.util.Calendar.MINUTE).toLong()) +
            pbFieldVarint(3, cal.get(java.util.Calendar.SECOND).toLong())
        val setTime = pbFieldBytes(1, dateBytes) + pbFieldBytes(2, timeBytes)
        val sys = pbFieldBytes(1, setTime)
        val cmd = pbFieldVarint(1, 2) + pbFieldVarint(2, 1) + pbFieldBytes(4, sys)
        return encryptPacket(cmd)
    }

    fun buildNotificationPacket(title: String, body: String): ByteArray? {
        if (!isAuthenticated) return null
        val appMsg = pbFieldBytes(1, "DWear".toByteArray()) +
            pbFieldBytes(2, title.take(40).toByteArray()) +
            pbFieldBytes(3, body.take(120).toByteArray())
        val notify = pbFieldBytes(1, appMsg)
        val cmd = pbFieldVarint(1, 7) + pbFieldVarint(2, 1) + pbFieldBytes(9, notify)
        return encryptPacket(cmd)
    }

    private fun buildAuthVerifyPacket(key: ByteArray): ByteArray {
        val hmac = hmacSha256(key, watchNonce + clientNonce)
        val step3 = pbFieldBytes(1, hmac)
        val auth = pbFieldBytes(4, step3)
        val cmd = pbFieldVarint(1, 1) + pbFieldVarint(2, 27) + pbFieldBytes(3, auth)
        return frameUnencrypted(cmd)
    }

    private fun deriveSessionKeys(authKey: ByteArray, cNonce: ByteArray, wNonce: ByteArray) {
        val prk = hmacSha256(cNonce + wNonce, authKey)
        val okm = hkdfExpand(prk, "miwear-auth".toByteArray(), 64)
        decryptKey = okm.copyOfRange(0, 16)
        encryptKey = okm.copyOfRange(16, 32)
        decryptIv = okm.copyOfRange(32, 44)
        encryptIv = okm.copyOfRange(44, 56)
    }

    private fun frameUnencrypted(payload: ByteArray): ByteArray {
        return byteArrayOf(0x00, 0x00) + payload
    }

    private fun encryptPacket(plain: ByteArray): ByteArray? {
        val key = encryptKey ?: return null
        val baseIv = encryptIv ?: return null
        val nonce = baseIv.copyOf()
        val cnt = txCounter++
        nonce[8] = (cnt and 0xFF).toByte()
        nonce[9] = ((cnt shr 8) and 0xFF).toByte()
        nonce[10] = ((cnt shr 16) and 0xFF).toByte()
        nonce[11] = ((cnt shr 24) and 0xFF).toByte()
        val enc = aesCcmEncrypt(key, nonce, plain, tagLen = 4)
        return byteArrayOf(0x00, 0x01) + enc
    }

    private fun decryptPacket(cipherWithTag: ByteArray): ByteArray? {
        val key = decryptKey ?: return null
        val baseIv = decryptIv ?: return null
        if (cipherWithTag.size < 5) return null
        val nonce = baseIv.copyOf()
        val cnt = rxCounter++
        nonce[8] = (cnt and 0xFF).toByte()
        nonce[9] = ((cnt shr 8) and 0xFF).toByte()
        nonce[10] = ((cnt shr 16) and 0xFF).toByte()
        nonce[11] = ((cnt shr 24) and 0xFF).toByte()
        return aesCcmDecrypt(key, nonce, cipherWithTag, tagLen = 4)
    }

    // --- Minimal Protobuf Wire Codec ---
    private fun pbFieldVarint(fieldNum: Int, value: Long): ByteArray {
        return writeVarint(((fieldNum shl 3) or 0).toLong()) + writeVarint(value)
    }

    private fun pbFieldBytes(fieldNum: Int, bytes: ByteArray): ByteArray {
        return writeVarint(((fieldNum shl 3) or 2).toLong()) + writeVarint(bytes.size.toLong()) + bytes
    }

    private fun writeVarint(v: Long): ByteArray {
        var x = v
        val out = ByteArrayOutputStream()
        while (true) {
            if ((x and 0x7FL.inv()) == 0L) {
                out.write(x.toInt())
                break
            } else {
                out.write((x.toInt() and 0x7F) or 0x80)
                x = x ushr 7
            }
        }
        return out.toByteArray()
    }

    private fun readVarint(bytes: ByteArray): Long {
        var res = 0L
        var shift = 0
        for (b in bytes) {
            res = res or ((b.toLong() and 0x7FL) shl shift)
            if ((b.toInt() and 0x80) == 0) break
            shift += 7
        }
        return res
    }

    private fun parsePbFields(data: ByteArray): Map<Int, List<ByteArray>> {
        val map = mutableMapOf<Int, MutableList<ByteArray>>()
        var i = 0
        while (i < data.size) {
            val (tag, nextIdx) = readVarintAt(data, i)
            i = nextIdx
            val fieldNum = (tag ushr 3).toInt()
            val wireType = (tag and 7L).toInt()
            when (wireType) {
                0 -> {
                    val start = i
                    val (_, end) = readVarintAt(data, i)
                    i = end
                    map.getOrPut(fieldNum) { mutableListOf() }.add(data.copyOfRange(start, end))
                }
                2 -> {
                    val (len, bodyStart) = readVarintAt(data, i)
                    val end = (bodyStart + len.toInt()).coerceAtMost(data.size)
                    if (bodyStart <= end) {
                        map.getOrPut(fieldNum) { mutableListOf() }.add(data.copyOfRange(bodyStart, end))
                    }
                    i = end
                }
                1 -> i = (i + 8).coerceAtMost(data.size)
                5 -> i = (i + 4).coerceAtMost(data.size)
                else -> break
            }
        }
        return map
    }

    private fun readVarintAt(data: ByteArray, start: Int): Pair<Long, Int> {
        var res = 0L
        var shift = 0
        var i = start
        while (i < data.size) {
            val b = data[i].toInt() and 0xFF
            res = res or ((b.toLong() and 0x7FL) shl shift)
            i++
            if ((b and 0x80) == 0) break
            shift += 7
        }
        return res to i
    }

    // --- Crypto Helpers (HMAC-SHA256, HKDF, Pure AES-128-CCM via AES/ECB) ---
    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun hkdfExpand(prk: ByteArray, info: ByteArray, length: Int): ByteArray {
        val out = ByteArrayOutputStream()
        var t = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            out.write(t)
            counter++
        }
        return out.toByteArray().copyOfRange(0, length)
    }

    private fun aesEcbBlock(key: ByteArray, block: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        return cipher.doFinal(block)
    }

    private fun aesCcmEncrypt(key: ByteArray, nonce12: ByteArray, plain: ByteArray, tagLen: Int): ByteArray {
        val L = 15 - nonce12.size // 3
        val flagsB0 = (((tagLen - 2) / 2) shl 3) or (L - 1)
        val b0 = ByteArray(16)
        b0[0] = flagsB0.toByte()
        System.arraycopy(nonce12, 0, b0, 1, 12)
        b0[13] = ((plain.size shr 16) and 0xFF).toByte()
        b0[14] = ((plain.size shr 8) and 0xFF).toByte()
        b0[15] = (plain.size and 0xFF).toByte()

        var x = aesEcbBlock(key, b0)
        var off = 0
        while (off < plain.size) {
            val blk = ByteArray(16)
            val n = (plain.size - off).coerceAtMost(16)
            System.arraycopy(plain, off, blk, 0, n)
            for (j in 0 until 16) blk[j] = (blk[j].toInt() xor x[j].toInt()).toByte()
            x = aesEcbBlock(key, blk)
            off += 16
        }
        val t = x.copyOfRange(0, tagLen)

        val a0 = ByteArray(16)
        a0[0] = (L - 1).toByte()
        System.arraycopy(nonce12, 0, a0, 1, 12)
        val s0 = aesEcbBlock(key, a0)
        val encTag = ByteArray(tagLen) { i -> (t[i].toInt() xor s0[i].toInt()).toByte() }

        val out = ByteArray(plain.size + tagLen)
        var ctr = 1
        off = 0
        while (off < plain.size) {
            val ai = a0.copyOf()
            ai[13] = ((ctr shr 16) and 0xFF).toByte()
            ai[14] = ((ctr shr 8) and 0xFF).toByte()
            ai[15] = (ctr and 0xFF).toByte()
            val si = aesEcbBlock(key, ai)
            val n = (plain.size - off).coerceAtMost(16)
            for (j in 0 until n) {
                out[off + j] = (plain[off + j].toInt() xor si[j].toInt()).toByte()
            }
            off += 16
            ctr++
        }
        System.arraycopy(encTag, 0, out, plain.size, tagLen)
        return out
    }

    private fun aesCcmDecrypt(key: ByteArray, nonce12: ByteArray, cipherWithTag: ByteArray, tagLen: Int): ByteArray? {
        if (cipherWithTag.size < tagLen) return null
        val plainLen = cipherWithTag.size - tagLen
        val L = 15 - nonce12.size
        val a0 = ByteArray(16)
        a0[0] = (L - 1).toByte()
        System.arraycopy(nonce12, 0, a0, 1, 12)

        val plain = ByteArray(plainLen)
        var ctr = 1
        var off = 0
        while (off < plainLen) {
            val ai = a0.copyOf()
            ai[13] = ((ctr shr 16) and 0xFF).toByte()
            ai[14] = ((ctr shr 8) and 0xFF).toByte()
            ai[15] = (ctr and 0xFF).toByte()
            val si = aesEcbBlock(key, ai)
            val n = (plainLen - off).coerceAtMost(16)
            for (j in 0 until n) {
                plain[off + j] = (cipherWithTag[off + j].toInt() xor si[j].toInt()).toByte()
            }
            off += 16
            ctr++
        }

        // Verify CBC-MAC tag
        val reEnc = aesCcmEncrypt(key, nonce12, plain, tagLen)
        for (i in 0 until tagLen) {
            if (reEnc[plainLen + i] != cipherWithTag[plainLen + i]) return null
        }
        return plain
    }
}
