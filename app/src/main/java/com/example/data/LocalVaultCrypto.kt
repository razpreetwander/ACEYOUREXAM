package com.example.data

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Decodes and decrypts GZIP + AES-256-GCM `.bin` files bundled in `assets/vault/`.
 * Binary layout:
 * - Bytes 0..3: Magic `"AYEV"`
 * - Byte  4:    Format version (`0x01`)
 * - Byte  5:    IV length (`12`)
 * - Bytes 6..17: 12-byte random GCM IV
 * - Remaining:  AES-256-GCM ciphertext + 16-byte authentication tag over GZIP-compressed UTF-8 payload
 */
object LocalVaultCrypto {
    private val MAGIC = byteArrayOf(0x41, 0x59, 0x45, 0x56) // "AYEV"
    private const val FORMAT_VERSION: Byte = 0x01
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128

    // Split key material reconstructed only in memory; keep bit-identical with tools/VaultPackager.java
    private val SEED_A = byteArrayOf(0x3F, 0x71, 0x19, 0x5A, 0x4C, 0x62, 0x2E, 0x0D)
    private val SEED_B = byteArrayOf(0x6C, 0x1E, 0x77, 0x33, 0x2B, 0x49, 0x55, 0x60)
    private val SEED_C = byteArrayOf(0x52, 0x48, 0x3A, 0x6F, 0x17, 0x7E, 0x24, 0x11)
    private val PEPPER = "com.xsuperme.aceyourexaam#v1_vault".toByteArray(StandardCharsets.UTF_8)

    @Volatile
    private var cachedKeySpec: SecretKeySpec? = null

    private fun getKeySpec(): SecretKeySpec {
        cachedKeySpec?.let { return it }
        synchronized(this) {
            cachedKeySpec?.let { return it }
            val md = MessageDigest.getInstance("SHA-256")
            val mixed = ByteArray(24)
            for (i in 0 until 8) {
                mixed[i] = (SEED_A[i].toInt() xor (0x2A + i)).toByte()
                mixed[8 + i] = (SEED_B[i].toInt() xor (0x4D - i)).toByte()
                mixed[16 + i] = (SEED_C[i].toInt() xor (SEED_A[7 - i].toInt() and 0xFF)).toByte()
            }
            md.update(mixed)
            md.update(PEPPER)
            val digest = md.digest()
            return SecretKeySpec(digest, "AES").also { cachedKeySpec = it }
        }
    }

    /** Reads and decrypts a UTF-8 JSON string from an APK asset path under `assets/`. */
    fun readAssetUtf8(context: Context, assetPath: String): String? {
        return try {
            context.assets.open(assetPath).use { input ->
                val rawBytes = input.readBytes()
                decryptToUtf8(rawBytes)
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** Decrypts and GZIP-decompresses an `AYEV` payload into a UTF-8 string. */
    fun decryptToUtf8(encryptedBytes: ByteArray): String {
        require(encryptedBytes.size > 6 + GCM_IV_LEN + 16) { "Vault payload too short" }
        for (i in 0 until 4) {
            require(encryptedBytes[i] == MAGIC[i]) { "Invalid vault magic header" }
        }
        require(encryptedBytes[4] == FORMAT_VERSION) { "Unsupported vault version" }
        val ivLen = encryptedBytes[5].toInt() and 0xFF
        require(ivLen == GCM_IV_LEN) { "Invalid GCM IV length" }

        val iv = encryptedBytes.copyOfRange(6, 6 + ivLen)
        val cipherOffset = 6 + ivLen
        val cipherLen = encryptedBytes.size - cipherOffset

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getKeySpec(), GCMParameterSpec(GCM_TAG_BITS, iv))
        val gzipped = cipher.doFinal(encryptedBytes, cipherOffset, cipherLen)

        GZIPInputStream(ByteArrayInputStream(gzipped)).use { gzip ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var read: Int
            while (gzip.read(buf).also { read = it } != -1) {
                out.write(buf, 0, read)
            }
            return out.toString(StandardCharsets.UTF_8.name())
        }
    }

    /** Encrypts UTF-8 text into `AYEV` format (useful for offline exports/tests). */
    fun encryptUtf8(plainText: String): ByteArray {
        val gzipOut = ByteArrayOutputStream()
        GZIPOutputStream(gzipOut).use { gzip ->
            gzip.write(plainText.toByteArray(StandardCharsets.UTF_8))
        }
        val gzipped = gzipOut.toByteArray()

        val iv = ByteArray(GCM_IV_LEN)
        SecureRandom().nextBytes(iv)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getKeySpec(), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(gzipped)

        val result = ByteArrayOutputStream(6 + iv.size + ciphertext.size)
        result.write(MAGIC)
        result.write(FORMAT_VERSION.toInt())
        result.write(iv.size)
        result.write(iv)
        result.write(ciphertext)
        return result.toByteArray()
    }
}
