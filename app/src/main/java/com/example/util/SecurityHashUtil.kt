package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom

object SecurityHashUtil {

  private const val OTP_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789"
  private val secureRandom = SecureRandom()

  fun generateSaltHex(byteLength: Int = 16): String {
    val bytes = ByteArray(byteLength)
    secureRandom.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  fun hashSecretWithSalt(secret: String, saltHex: String): String {
    return sha256Hex("$saltHex:${secret.trim()}")
  }

  fun constantTimeEquals(a: String, b: String): Boolean {
    val aBytes = a.toByteArray(Charsets.UTF_8)
    val bBytes = b.toByteArray(Charsets.UTF_8)
    return MessageDigest.isEqual(aBytes, bBytes)
  }

  fun generateAlphanumericOtp(length: Int = 6): String {
    return buildString(length) {
      repeat(length) {
        append(OTP_ALPHABET[secureRandom.nextInt(OTP_ALPHABET.length)])
      }
    }
  }
}
