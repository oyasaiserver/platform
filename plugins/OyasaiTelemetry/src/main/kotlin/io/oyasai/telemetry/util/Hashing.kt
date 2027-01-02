package io.oyasai.telemetry.util

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

object Hashing {
  private val HEX = "0123456789abcdef".toCharArray()

  fun sha256Hex(input: String): String {
    val digest =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
    return toHex(digest)
  }

  /**
   * Returns salted SHA-256 hex (64 chars), or null if salt is blank (never stores unsalted IPs).
   */
  fun hashIp(rawIp: String?, salt: String?): String? {
    if (rawIp.isNullOrBlank() || salt.isNullOrBlank()) return null
    return sha256Hex("$salt:$rawIp")
  }

  /** Returns first 16 hex chars of SHA-256 of a skin texture URL for change detection. */
  fun hashSkinUrl(url: String?): String? {
    if (url.isNullOrBlank()) return null
    return sha256Hex(url).substring(0, 16)
  }

  private fun toHex(bytes: ByteArray): String {
    val out = CharArray(bytes.size * 2)
    for (i in bytes.indices) {
      val v = bytes[i].toInt() and 0xFF
      out[i * 2] = HEX[v ushr 4]
      out[i * 2 + 1] = HEX[v and 0x0F]
    }
    return String(out)
  }
}
