package com.github.sahyuya.oyasaiMusic.interop

import java.io.EOFException
import java.util.HexFormat
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class UploadPacketCompatibilityTest {
  private val id = UUID.fromString("00112233-4455-6677-8899-aabbccddeeff")

  private fun hex(s: String) = HexFormat.of().parseHex(s.replace(" ", ""))

  private fun message(type: String, payload: String = "") =
      hex("01 $type 0011223344556677 8899aabbccddeeff $payload")

  // 32バイトの欄に入れる連番。実際の楽曲やハッシュ生成処理に依存しない。
  private val hash = "000102030405060708090a0b0c0d0e0f 101112131415161718191a1b1c1d1e1f"
  private val request = message("01")
  private val begin = message("02", "0002 00005003 00005003 00006007 0000012c $hash")
  private val chunk = message("03", "0001 0002 0003 ff0080")
  private val finish = message("04", hash)
  private val abort = message("05", "ff")

  @Test
  fun `all five client message layouts preserve the uuid payloads and byte order`() {
    assertEquals("oyasaimusic:upload_v1", UploadPacketCodec.CHANNEL)
    assertEquals(UploadPacketCodec.Request(id), UploadPacketCodec.decodeClient(request))
    val manifest = assertIs<UploadPacketCodec.Begin>(UploadPacketCodec.decodeClient(begin))
    assertEquals(id, manifest.id)
    assertEquals(2, manifest.chunks)
    assertEquals(20483, manifest.compressedBytes)
    assertEquals(20483, manifest.transportBytes)
    assertEquals(24583, manifest.oymiBytes)
    assertEquals(300, manifest.notes)
    assertContentEquals(hex(hash), manifest.canonicalHash)
    val part = assertIs<UploadPacketCodec.Chunk>(UploadPacketCodec.decodeClient(chunk))
    assertEquals(id, part.id)
    assertEquals(1, part.sequence)
    assertEquals(2, part.total)
    assertContentEquals(hex("ff0080"), part.bytes)
    val last = assertIs<UploadPacketCodec.Finish>(UploadPacketCodec.decodeClient(finish))
    assertEquals(id, last.id)
    assertContentEquals(hex(hash), last.canonicalHash)
    assertEquals(UploadPacketCodec.Abort(id, 255), UploadPacketCodec.decodeClient(abort))
  }

  @Test
  fun `server ready capabilities and status bytes are stable`() {
    assertContentEquals(
        message("40", "0000000f 00100000 00100000 0040 5000"),
        UploadPacketCodec.ready(id),
    )
    assertContentEquals(
        message("41", "01 0000"),
        UploadPacketCodec.status(id, UploadPacketCodec.STATUS_PROCESSING),
    )
    assertContentEquals(
        message("41", "02 0002 4f4b"),
        UploadPacketCodec.status(id, UploadPacketCodec.STATUS_DONE, "OK"),
    )
    val detail = " ~".repeat(32)
    assertContentEquals(
        message("41", "03 0040") + detail.toByteArray(),
        UploadPacketCodec.status(id, UploadPacketCodec.STATUS_ERROR, detail),
    )
    for (text in listOf("x".repeat(65), "\n", "\u007f", "あ")) {
      assertFailsWith<IllegalArgumentException> { UploadPacketCodec.status(id, 3, text) }
    }
    for (code in listOf(0, 4)) assertFailsWith<IllegalArgumentException> {
      UploadPacketCodec.status(id, code)
    }
  }

  @Test
  fun `each client frame rejects cuts trailing data unknown versions and types`() {
    for (frame in listOf(request, begin, chunk, finish, abort)) {
      for (size in frame.indices) {
        val error =
            runCatching { UploadPacketCodec.decodeClient(frame.copyOf(size)) }.exceptionOrNull()
        assertTrue(
            error is EOFException || error is IllegalArgumentException,
            "type=${frame[1]} size=$size",
        )
      }
      invalid(frame + 0)
      invalid(frame.copyOf().apply { this[0] = 2 })
    }
    for (type in listOf("00", "06", "40", "41", "ff")) invalid(message(type))
  }

  private fun invalid(bytes: ByteArray) {
    assertFailsWith<IllegalArgumentException> { UploadPacketCodec.decodeClient(bytes) }
  }

  @Test
  fun `chunk lengths must be complete positive and at most twenty KiB`() {
    val data = ByteArray(20 * 1024) { it.toByte() }
    val max = message("03", "003f 0040 5000") + data
    val part = assertIs<UploadPacketCodec.Chunk>(UploadPacketCodec.decodeClient(max))
    assertEquals(63, part.sequence)
    assertEquals(64, part.total)
    assertContentEquals(data, part.bytes)
    val single =
        assertIs<UploadPacketCodec.Chunk>(
            UploadPacketCodec.decodeClient(message("03", "0000 0001 0001 42"))
        )
    assertContentEquals(byteArrayOf(0x42), single.bytes)
    invalid(message("03", "0000 0001 0000"))
    invalid(message("03", "0000 0001 0002 42"))
    invalid(message("03", "0000 0001 5001") + data + 0)
    assertEquals(24 * 1024, UploadPacketCodec.MAX_PACKET_BYTES)
    invalid(request.copyOf(24 * 1024 + 1))
  }
}
