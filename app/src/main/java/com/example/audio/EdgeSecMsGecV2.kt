package com.example.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Exact Kotlin port of `rany2/edge-tts` v7.3+ `Sec-MS-GEC` v2 DRM token generator
 * (`<16-hex CS64>-<64-hex custom SHA-256>`) with RFC-2616 server Date clock-skew correction.
 */
internal object EdgeSecMsGecV2 {
    const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    const val WIN_EPOCH_SECONDS = 11_644_473_600L

    private const val U32 = 0xFFFF_FFFFL
    private const val REPEAT_32 = 0x1_0000_0001L
    private const val SHA256_ADJUSTMENT = 0xC9DC_06A7L
    private const val SHA256_SIGMA0_ADJUSTMENT = 0x059C_0B80L
    private const val SHA256_SIGMA1_ADJUSTMENT = 0x000B_92C0L
    private const val CS64_FACTOR = 0x8289_3933L
    private const val CS64_ADJUSTMENT0 = 0xF2F9_0B1AL
    private const val CS64_ADJUSTMENT1 = 0x0B1A_0000L

    private val SHA256_INITIAL = longArrayOf(
        0x6A09_E667L, 0xBB67_AE85L, 0x3C6E_F372L, 0xA54F_F53AL,
        0x510E_527FL, 0x9B05_688CL, 0x1F83_D9ABL, 0x5BE0_CD19L
    )

    private val SHA256_STATE = longArrayOf(
        0xFD9F_BEA2L, 0x9124_3CE7L, 0xBE49_9094L, 0xCD2E_1E0AL,
        0x6C00_6F49L, 0x04BD_35ABL, 0xFEB0_A7E4L, 0x03EF_FBD2L
    )

    private val SHA256_SCHEDULE = longArrayOf(
        0xEB24_BF9EL, 0x1558_691FL, 0xA0C0_9EE2L, 0x0CFA_32BAL,
        0xA622_EE8CL, 0xD1DD_9491L, 0xC0DD_25A0L, 0xF9E7_0AB6L,
        0xF0C3_1573L, 0x7058_CE4EL, 0x7188_E606L, 0x00E5_AB33L,
        0xD258_B060L, 0x7276_6564L
    )

    private val SHA256_ROUND_CONSTANTS = longArrayOf(
        0x428A_2F98L, 0x7137_4491L, 0xB5C0_FBCFL, 0xE9B5_DBA5L,
        0x3956_C25BL, 0x59F1_11F1L, 0x923F_82A4L, 0xAB1C_5ED5L,
        0xD807_AA98L, 0x1283_5B01L, 0x2431_85BEL, 0x550C_7DC3L,
        0x72BE_5D74L, 0x80DE_B1FEL, 0x9BDC_06A7L, 0xC19B_F174L,
        0xE49B_69C1L, 0xEFBE_4786L, 0x0FC1_9DC6L, 0x240C_A1CCL,
        0x2DE9_2C6FL, 0x4A74_84AAL, 0x5CB0_A9DCL, 0x76F9_88DAL,
        0x983E_5152L, 0xA831_C66DL, 0xB003_27C8L, 0xBF59_7FC7L,
        0xC6E0_0BF3L, 0xD5A7_9147L, 0x06CA_6351L, 0x1429_2967L,
        0x27B7_0A85L, 0x2E1B_2138L, 0x4D2C_6DFCL, 0x5338_0D13L,
        0x650A_7354L, 0x766A_0ABBL, 0x81C2_C92EL, 0x9272_2C85L,
        0xA2BF_E8A1L, 0xA81A_664BL, 0xC24B_8B70L, 0xC76C_51A3L,
        0xD192_E819L, 0xD699_0624L, 0xF40E_3585L, 0x106A_A070L,
        0x19A4_C116L, 0x1E37_6C08L, 0x2748_774CL, 0x34B0_BCB5L,
        0x391C_0CB3L, 0x4ED8_AA4AL, 0x5B9C_CA4FL, 0x682E_6FF3L,
        0x748F_82EEL, 0x78A5_636FL, 0x84C8_7814L, 0x8CC7_0208L,
        0x90BE_FFFAL, 0xA450_6CEBL, 0xBEF9_A3F7L, 0xC671_78F2L
    )

    private val SHA256_BLOCK_CONSTANTS = SHA256_ROUND_CONSTANTS.copyOf().also {
        it[14] = SHA256_ADJUSTMENT
    }

    private val CS64_COEFFICIENTS = arrayOf(
        0xE82E_91B1L to 0xB327_00D0L,
        0x44DE_24C6L to 0x88DF_F51DL,
        0x3BEB_65BCL to 0x2951_4038L,
        0xC89C_5933L to 0xB328_CBDFL,
        0x8D1E_C211L to 0xD405_B4D5L,
        0x314E_F5D5L to 0x26E5_5F3CL,
        0xE924_91B1L to 0x6078_01C6L,
        0xF0A5_B9D5L to 0x82B2_C1FBL,
        0x0606_4CF3L to 0xFA51_A3DAL,
        0xDA79_FA60L to 0x207C_C464L,
        0xBED2_0560L to 0x3C3C_74F3L,
        0x89F9_C9F8L to 0xD2D1_4B61L,
        0x35FA_38C6L to 0xBB04_A2C1L,
        0xCB49_E3C6L to 0xC562_6167L
    )

    private val secureRandom = SecureRandom()
    @Volatile
    private var clockSkewSeconds: Long = 0L

    fun currentAdjustedUnixSeconds(): Long = (System.currentTimeMillis() / 1000L) + clockSkewSeconds

    fun adjustClockSkewFromServerDate(dateHeader: String?): Boolean {
        if (dateHeader.isNullOrBlank()) return false
        val patterns = arrayOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEEE, dd-MMM-yy HH:mm:ss zzz",
            "EEE MMM d HH:mm:ss yyyy"
        )
        for (pattern in patterns) {
            val parsedMs = runCatching {
                val fmt = SimpleDateFormat(pattern, Locale.US)
                fmt.timeZone = TimeZone.getTimeZone("GMT")
                fmt.parse(dateHeader.trim())?.time
            }.getOrNull()
            if (parsedMs != null) {
                val serverSec = parsedMs / 1000L
                val localSec = System.currentTimeMillis() / 1000L
                val newSkew = serverSec - localSec
                if (newSkew != clockSkewSeconds) {
                    clockSkewSeconds = newSkew
                    return true
                }
                return false
            }
        }
        return false
    }

    fun generateMuid(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.toUpperHex()
    }

    fun generate(unixSeconds: Long = currentAdjustedUnixSeconds()): String {
        var ticks = unixSeconds + WIN_EPOCH_SECONDS
        ticks -= ticks % 300L
        ticks *= 10_000_000L
        val data = "${ticks}$TRUSTED_CLIENT_TOKEN".toByteArray(Charsets.US_ASCII)
        val digest = sha256Digest(data)
        val (csA, csB) = cs64Digest(data, digest)
        val csBytes = ByteBuffer.allocate(8)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(csA.toInt())
            .putInt(csB.toInt())
            .array()
        return "${csBytes.toUpperHex()}-${digest.toUpperHex()}"
    }

    private fun mul32(a: Long, b: Long): Long = ((a and U32) * (b and U32)) and U32

    private fun rol16(value: Long): Long {
        val v = value and U32
        return ((v shl 16) or (v ushr 16)) and U32
    }

    private fun sigma0(value: Long): Long {
        val v = value and U32
        return ((v ushr 7) xor (v shl 25) xor (v ushr 18) xor (v shl 14) xor (v ushr 3)) and U32
    }

    private fun sigma1(value: Long): Long {
        val v = value and U32
        return ((v ushr 17) xor (v shl 15) xor (v ushr 19) xor (v shl 13) xor (v ushr 10)) and U32
    }

    private fun expandSchedule(words: LongArray, firstWord: Int) {
        for (i in firstWord until 64) {
            val x = words[i - 2] and U32
            val y = words[i - 15] and U32
            val s1 = ((x ushr 17) xor (x shl 15) xor (x ushr 19) xor (x shl 13) xor (x ushr 10)) and U32
            val s0 = ((y ushr 7) xor (y shl 25) xor (y ushr 18) xor (y shl 14) xor (y ushr 3)) and U32
            words[i] = (s1 + words[i - 7] + s0 + words[i - 16]) and U32
        }
    }

    private fun sha256Rounds(state: LongArray, words: LongArray, firstRound: Int): LongArray {
        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]
        val constants = if (firstRound == 14) SHA256_BLOCK_CONSTANTS else SHA256_ROUND_CONSTANTS

        for (i in firstRound until 64) {
            val rotE = e * REPEAT_32
            val rotA = a * REPEAT_32
            val bigS1 = ((rotE ushr 6) xor (rotE ushr 11) xor (rotE ushr 25)) and U32
            val ch = (g xor (e and (f xor g))) and U32
            val t1 = (h + bigS1 + ch + constants[i] + words[i]) and U32
            val bigS0 = ((rotA ushr 2) xor (rotA ushr 13) xor (rotA ushr 22)) and U32
            val maj = ((a and b) or (c and (a or b))) and U32
            val t2 = (bigS0 + maj) and U32

            h = g
            g = f
            f = e
            e = (d + t1) and U32
            d = c
            c = b
            b = a
            a = (t1 + t2) and U32
        }
        return longArrayOf(a, b, c, d, e, f, g, h)
    }

    private fun sha256Init(prefix7: ByteArray): LongArray {
        val words = LongArray(64)
        words[14] = ((prefix7[0].toLong() and 0xFF) shl 16) or
            ((prefix7[1].toLong() and 0xFF) shl 8) or
            (prefix7[2].toLong() and 0xFF)
        words[15] = ((prefix7[3].toLong() and 0xFF) shl 24) or
            ((prefix7[4].toLong() and 0xFF) shl 16) or
            ((prefix7[5].toLong() and 0xFF) shl 8) or
            (prefix7[6].toLong() and 0xFF)

        for (i in 16 until 30) {
            var value = SHA256_SCHEDULE[i - 16]
            if (i - 2 >= 14) {
                val s1 = sigma1(words[i - 2])
                value += if (i == 16) (s1 xor SHA256_SIGMA1_ADJUSTMENT) else s1
            }
            if (i - 7 >= 14) {
                value += words[i - 7]
            }
            if (i - 15 >= 14) {
                val s0 = sigma0(words[i - 15])
                value += if (i == 29) (s0 xor SHA256_SIGMA0_ADJUSTMENT) else s0
            }
            words[i] = value and U32
        }
        words[30] = (
            sigma1(words[28]) +
                words[23] +
                sigma0(words[15]) +
                words[14] +
                SHA256_ADJUSTMENT -
                SHA256_ROUND_CONSTANTS[14]
            ) and U32

        expandSchedule(words, 31)
        val working = sha256Rounds(SHA256_STATE, words, 14)
        return LongArray(8) { idx -> (SHA256_INITIAL[idx] + working[idx]) and U32 }
    }

    private fun sha256Digest(data: ByteArray): ByteArray {
        require(data.size >= 7) { "Token data must contain at least seven bytes" }
        val totalLength = 57L + data.size.toLong()
        val tailLen = data.size - 7
        val zeroCount = ((55 - totalLength.toInt()) % 64 + 64) % 64
        val paddedSize = tailLen + 1 + zeroCount + 8
        val padded = ByteArray(paddedSize)
        System.arraycopy(data, 7, padded, 0, tailLen)
        padded[tailLen] = 0x80.toByte()
        ByteBuffer.wrap(padded, paddedSize - 8, 8)
            .order(ByteOrder.BIG_ENDIAN)
            .putLong(totalLength * 8L)

        var state = sha256Init(data.copyOfRange(0, 7))
        val words = LongArray(64)
        var offset = 0
        while (offset < padded.size) {
            val bb = ByteBuffer.wrap(padded, offset, 64).order(ByteOrder.BIG_ENDIAN)
            for (i in 0 until 16) {
                words[i] = bb.int.toLong() and U32
            }
            expandSchedule(words, 16)
            val working = sha256Rounds(state, words, 0)
            state = LongArray(8) { idx -> (state[idx] + working[idx]) and U32 }
            offset += 64
        }
        val out = ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN)
        for (w in state) out.putInt(w.toInt())
        return out.array()
    }

    private fun wordsLe4Even(data: ByteArray): LongArray {
        val rem = (-data.size) and 3
        val padded = data.copyOf(data.size + rem)
        var count = padded.size / 4
        val hasExtra = (count and 1) == 1
        if (hasExtra) count += 1
        val words = LongArray(count)
        val bb = ByteBuffer.wrap(padded).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until padded.size / 4) {
            words[i] = bb.int.toLong() and U32
        }
        return words
    }

    private fun cs64Digest(data: ByteArray, digest: ByteArray): Pair<Long, Long> {
        val keyBb = ByteBuffer.wrap(digest, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
        val keyA = (keyBb.int.toLong() and U32) or 1L
        val keyB = (keyBb.int.toLong() and U32) or 1L
        val factor0 = mul32(keyA, CS64_FACTOR)
        val factor1 = mul32(keyB, CS64_FACTOR)

        val prefixed = ByteArray(1 + data.size)
        System.arraycopy(data, 0, prefixed, 1, data.size)
        val dataWords = wordsLe4Even(prefixed)

        val totalLen = CS64_COEFFICIENTS.size + dataWords.size
        val terms = LongArray(totalLen)
        val offsets = LongArray(totalLen)

        for (i in CS64_COEFFICIENTS.indices) {
            val (coeff, off) = CS64_COEFFICIENTS[i]
            val f = if ((i and 1) == 0) factor0 else factor1
            terms[i] = mul32(coeff, f)
            offsets[i] = off and U32
        }
        val base = CS64_COEFFICIENTS.size
        for (i in dataWords.indices) {
            val word = dataWords[i]
            val key = if ((i and 1) == 0) keyA else keyB
            val mult = if ((i and 1) == 0) 0xEF05_69FBL else 0xC317_13DBL
            var term = mul32(word, key)
            var offset = mul32(rol16(word), mult)
            if (i == 0) {
                term = (term + mul32(CS64_ADJUSTMENT0, factor0)) and U32
                offset = (offset + CS64_ADJUSTMENT1) and U32
            }
            terms[base + i] = term
            offsets[base + i] = offset
        }

        var swapAcc = 0L
        var swapLast = 0L
        var state = 0L
        var acc = 0L

        var i = 0
        while (i < totalLen) {
            val x = terms[i]
            val y = terms[i + 1]

            var t = rol16((offsets[i] + x) and U32)
            var q = mul32(t, 0x76F5_0F34L)
            swapAcc = (swapAcc + mul32(rol16(q), 0xC3EF_EA97L) + q) and U32

            t = rol16((offsets[i + 1] + y) and U32)
            q = mul32(t, 0x1881_CE3CL)
            swapLast = (mul32(rol16(q), 0x35BD_1EC9L) + q) and U32
            swapAcc = (swapAcc + swapLast) and U32

            state = (mul32(state, keyA) + x) and U32
            state = mul32(rol16(state), 0xCF98_B111L)
            state = mul32(rol16(state), 0x8708_5B9FL)
            state = mul32(rol16(state), 0x12CE_B96DL)
            state = mul32(rol16(state), 0x257E_1D83L)
            acc = (acc + state) and U32

            t = (mul32(state, keyB) + y) and U32
            t = mul32(rol16(t), 0xA274_16F5L)
            t = mul32(rol16(t), 0xD383_96FFL)
            t = mul32(rol16(t), 0x7C93_2B89L)
            state = mul32(rol16(t), 0xBFA4_9F69L)
            acc = (acc + state) and U32

            i += 2
        }

        return ((swapLast xor state) and U32) to ((swapAcc xor acc) and U32)
    }

    private fun ByteArray.toUpperHex(): String {
        val hex = "0123456789ABCDEF"
        return buildString(size * 2) {
            for (b in this@toUpperHex) {
                val v = b.toInt() and 0xFF
                append(hex[v ushr 4])
                append(hex[v and 0x0F])
            }
        }
    }
}
