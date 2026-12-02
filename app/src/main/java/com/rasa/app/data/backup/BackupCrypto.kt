package com.rasa.app.data.backup

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * رمزنگاری اختیاری پشتیبان با گذرواژه: AES-256-GCM با کلید مشتق‌شده از PBKDF2-HMAC-SHA256.
 * قالب فایل: MAGIC(8) | salt(16) | iv(12) | ciphertext+tag
 */
object BackupCrypto {
    private val MAGIC = "RASAENC1".toByteArray(Charsets.US_ASCII)
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 120_000

    fun isEncrypted(bytes: ByteArray): Boolean =
        bytes.size > MAGIC.size + SALT_LEN + IV_LEN && bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }

    fun encrypt(plain: ByteArray, password: String): ByteArray {
        require(password.isNotEmpty()) { "گذرواژه خالی است" }
        val rnd = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { rnd.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { rnd.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        return MAGIC + salt + iv + cipher.doFinal(plain)
    }

    fun decrypt(data: ByteArray, password: String): ByteArray {
        if (!isEncrypted(data)) throw BackupException("فایل رمزگذاری‌شده نیست")
        val salt = data.copyOfRange(MAGIC.size, MAGIC.size + SALT_LEN)
        val iv = data.copyOfRange(MAGIC.size + SALT_LEN, MAGIC.size + SALT_LEN + IV_LEN)
        val body = data.copyOfRange(MAGIC.size + SALT_LEN + IV_LEN, data.size)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
            cipher.doFinal(body)
        } catch (e: Exception) {
            throw BackupException("گذرواژه اشتباه است یا فایل آسیب دیده است")
        }
    }
}
