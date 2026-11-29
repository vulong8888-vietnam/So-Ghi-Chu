package com.example.ghichu

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Sai mật khẩu (hoặc tệp bị hỏng) khi giải mã bản sao lưu. */
class WrongPasswordException : Exception()

/** Bật mã hóa nhưng không còn mật khẩu để dùng (ví dụ khóa Keystore bị mất sau khi đổi máy). */
class MissingPasswordException : Exception()

/**
 * Mã hóa bản sao lưu: khóa 256-bit suy ra từ mật khẩu bằng PBKDF2-HMAC-SHA256 (muối ngẫu nhiên 16 byte),
 * mã hóa AES-256-GCM (IV ngẫu nhiên 12 byte, có xác thực nên sai mật khẩu / sửa tệp đều bị phát hiện).
 * Tệp kết quả là JSON văn bản nên mọi dịch vụ đám mây đều lưu được.
 */
object BackupCrypto {
    private const val ENC_APP = "ghichu-enc"
    private const val ITERATIONS = 150_000
    private const val AAD = "ghichu-backup-v1"

    fun isEncrypted(text: String): Boolean =
        try { JSONObject(text).optString("app") == ENC_APP } catch (_: Exception) { false }

    fun encrypt(plain: String, password: String): String {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val key = pbkdf2(password, salt, ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(AAD.toByteArray())
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject().put("app", ENC_APP).put("version", 1)
            .put("kdf", "PBKDF2-HMAC-SHA256").put("iter", ITERATIONS)
            .put("salt", b64(salt)).put("iv", b64(iv)).put("data", b64(data))
            .toString(1)
    }

    fun decrypt(text: String, password: String): String {
        val o = JSONObject(text)
        val iter = o.getInt("iter")
        require(iter in 10_000..2_000_000) { "Bad iteration count" }
        val key = pbkdf2(password, unb64(o.getString("salt")), iter)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, unb64(o.getString("iv"))))
        cipher.updateAAD(AAD.toByteArray())
        try {
            return String(cipher.doFinal(unb64(o.getString("data"))), Charsets.UTF_8)
        } catch (e: BadPaddingException) { // gồm AEADBadTagException
            throw WrongPasswordException()
        }
    }

    // PBKDF2-HMAC-SHA256, một khối 32 byte. Tự cài đặt vì PBKDF2WithHmacSHA256 của hệ thống chỉ có từ Android 8.
    private fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        mac.update(salt)
        mac.update(byteArrayOf(0, 0, 0, 1))
        var u = mac.doFinal()
        val t = u.copyOf()
        repeat(iterations - 1) {
            u = mac.doFinal(u)
            for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
        }
        return t
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}

/**
 * Cất mật khẩu sao lưu (để sao lưu tự động chạy được khi không có người dùng) dưới dạng đã mã hóa bằng
 * khóa AES nằm trong Android Keystore. Khóa này không lấy ra được khỏi máy.
 */
object SecretStore {
    private const val ALIAS = "ghichu_backup_pw"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return gen.generateKey()
    }

    fun wrap(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    /** null nếu không giải được (khóa Keystore không còn, ví dụ sau khi khôi phục sang máy khác). */
    fun unwrap(s: String): String? = try {
        val (iv, ct) = s.split(":")
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        String(c.doFinal(Base64.decode(ct, Base64.NO_WRAP)), Charsets.UTF_8)
    } catch (_: Exception) { null }
}
