package com.github.sahyuya.oyasaiMusic.interop

import java.io.EOFException
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class OymcCompatibilityTest {
  private fun hex(s: String) = HexFormat.of().parseHex(s.replace(" ", ""))

  // メタデータはそのまま転送される。JSONの内容は取り込み側で検証する。
  private fun compact(version: Int): ByteArray {
    val body =
        if (version == 4) "32 13 ffe7 64 00 fa01 00 1c84 00 c8" else "32 12 e4 00 fa01 fc 00 c8"
    return hex("4f594d43 0$version 02 02 ac02 7b7d $body")
  }

  private fun canonical(version: Int): ByteArray {
    val body =
        if (version == 4) "00000032 13 ffe7 64 9c 0000012c 00 1c84 00 64"
        else "00000032 01 05 64 9c 0000012c 0f 18 00 64"
    return hex("4f594d49 000$version 0000 00000002 00000002 0000012c 7b7d $body")
  }

  @Test
  fun `reconstructs every version byte for byte including time deltas and both pan limits`() {
    for (v in 1..4) assertContentEquals(canonical(v), UploadV2Codec.reconstructOymi(compact(v)))
  }

  @Test
  fun `each truncated prefix surplus byte or inconsistent length is rejected`() {
    for (v in 1..4) {
      val bytes = compact(v)
      for (size in bytes.indices) {
        val error =
            runCatching { UploadV2Codec.reconstructOymi(bytes.copyOf(size)) }.exceptionOrNull()
        assertTrue(error is EOFException || error is IllegalArgumentException, "v$v size=$size")
      }
      invalid(bytes + 0)
      for ((index, value) in
          listOf(0 to 0, 4 to 0, 4 to 5, 5 to 1, 6 to 0, 6 to 1, 6 to 4, 7 to 0xab)) {
        invalid(bytes.copyOf().apply { this[index] = value.toByte() })
      }
    }
  }

  private fun invalid(bytes: ByteArray) {
    assertFailsWith<IllegalArgumentException> { UploadV2Codec.reconstructOymi(bytes) }
  }

  @Test
  fun `rejects invalid varints and out of range fields`() {
    for (length in listOf("8200", "8080808010", "8080808080")) {
      invalid(hex("4f594d43 01 $length 01 00 7b7d 00 00 00 64"))
    }
    for (body in
        listOf(
            "14 0000 00 64",
            "00 eae7 00 64",
            "00 1c85 00 64",
            "00 0000 65 64",
            "00 0000 64 c9",
        )) {
      invalid(hex("4f594d43 04 02 01 00 7b7d 00 $body"))
    }
    invalid(hex("4f594d43 03 02 01 00 7b7d 00 00 65 64"))
    invalid(hex("4f594d43 01 02 01 00 7b7d 00 00 00 c9"))
    assertContentEquals(
        hex("4f594d49 0004 0000 00000002 00000001 00000000 7b7d 00000000 00 eae8 00 00"),
        UploadV2Codec.reconstructOymi(hex("4f594d43 04 02 01 00 7b7d 00 00 eae8 00 64")),
    )
  }

  @Test
  fun `count and byte limits use canonical size as well as compact size`() {
    val notes = ByteArray(100_000 * 4)
    val prefix = hex("4f594d43 01 02 a08d06 00 7b7d")
    val result = UploadV2Codec.reconstructOymi(prefix + notes)
    assertEquals(800_022, result.size)
    assertContentEquals(
        hex("4f594d49 0001 0000 00000002 000186a0 00000000 7b7d"),
        result.copyOf(22),
    )
    invalid(hex("4f594d43 01 02 a18d06 00 7b7d") + notes + ByteArray(4))
    invalid(ByteArray(1_048_577))
    // 20 + 248556 + 100000 * 8 = 1 MiB
    val max = hex("4f594d43 01 ec950f a08d06 00") + ByteArray(248_556) + notes
    assertEquals(1_048_576, UploadV2Codec.reconstructOymi(max).size)
    invalid(max.copyOf().apply { this[5]++ } + 0)
  }
}
