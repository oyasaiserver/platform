package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import java.io.EOFException
import java.nio.file.Path
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class SongAudioFileCompatibilityTest {
  @TempDir lateinit var dir: Path
  private val file
    get() = dir.resolve("note.bin").toFile()

  private fun read(bytes: ByteArray): SongAudioFile.SongAudio {
    file.writeBytes(bytes)
    return SongAudioFile.read(file)
  }

  private fun hex(value: String) = HexFormat.of().parseHex(value.replace(" ", ""))

  // ヘッダーと音符を手書きし、実装の出力が変わっても期待値を追従させない。
  private val v1 = hex("4f594d42 0001 0000 00000001 0000012c 0000012c 02 0c 64 9c")
  private val v2 = hex("4f594d42 0002 0000 00000001 0000012c 0000012c 02 0c 64 9c 0003 613a62")
  private val v3 =
      hex("4f594d42 0003 0000 00000001 0000012c 0000012c 02 0c 64 9c 0003 613a62 0102030405060708")
  private val v4 =
      hex("4f594d42 0004 0000 00000001 0000012c 0000012c 13 ffe7 64 64 0000 0000000000000000")
  private val plain = NoteEvent(300, 2, 12, 100, -100)
  private val custom = plain.copy(customSound = "a:b")
  private val seeded = custom.copy(customSoundSeed = 0x0102030405060708L)
  private val cents = NoteEvent(300, 19, 11, 100, 100, pitchCents = -25)

  @Test
  fun `fixed files cover all versions and both writer layouts`() {
    listOf(v1 to plain, v2 to custom, v3 to seeded, v4 to cents).forEachIndexed {
        index,
        (bytes, note) ->
      assertEquals(SongAudioFile.SongAudio(index + 1, 300, listOf(note)), read(bytes))
      if (index >= 2) {
        SongAudioFile.write(file, listOf(note))
        assertContentEquals(bytes, file.readBytes())
      }
    }
  }

  @Test
  fun `legacy fields keep unsigned ids folded pitch and clamped levels`() {
    val bytes = hex("4f594d42 0001 1234 00000001 00000000 00000000 ff 19 ff 80")
    assertEquals(NoteEvent(0, 255, 13, 100, -100, pitchCents = 2500), read(bytes).notes.single())
    val zeroSeed = v3.copyOf().apply { fill(0, 29) }
    assertEquals(0L, read(zeroSeed).notes.single().customSoundSeed)
    assertTrue(read(hex("4f594d42 0003 0000 00000000 00000000")).notes.isEmpty())
  }

  @Test
  fun `every cut extra byte and mismatched header fails`() {
    for (bytes in listOf(v1, v2, v3, v4)) {
      for (size in bytes.indices) {
        val error = runCatching { read(bytes.copyOf(size)) }.exceptionOrNull()
        assertTrue(error is EOFException || error is IllegalArgumentException, "cut $size")
      }
      assertFailsWith<IllegalArgumentException> { read(bytes + 0) }
      for ((at, value) in listOf(0 to 0, 5 to 5, 11 to 0, 8 to 1, 12 to -1)) {
        assertFailsWith<IllegalArgumentException> {
          read(bytes.copyOf().apply { this[at] = value.toByte() })
        }
      }
    }
  }

  @Test
  fun `sound length is in bytes and the upper limit is inclusive`() {
    val prefix = v2.copyOf(24)
    val sound = "a".repeat(256)
    assertEquals(sound, read(prefix + hex("0100") + sound.toByteArray()).notes.single().customSound)
    assertFailsWith<IllegalArgumentException> {
      read(prefix + hex("0101") + (sound + "a").toByteArray())
    }
  }

  @Test
  fun `v4 enforces ranges ordering duration reserved bytes and seed ownership`() {
    fun pitch(code: String) = v4.copyOf().apply { hex(code).copyInto(this, 21) }
    assertEquals(-5400, read(pitch("eae8")).notes.single().pitchCents)
    assertEquals(7300, read(pitch("1c84")).notes.single().pitchCents)
    for (code in listOf("eae7", "1c85")) assertFailsWith<IllegalArgumentException> {
      read(pitch(code))
    }
    for ((at, value) in
        listOf(7 to 1, 19 to 45, 20 to 20, 23 to 101, 24 to -101, 24 to 101, 34 to 1)) {
      assertFailsWith<IllegalArgumentException> {
        read(v4.copyOf().apply { this[at] = value.toByte() })
      }
    }
    val last = v4.copyOfRange(16, v4.size).apply { this[3] = 43 }
    assertFailsWith<IllegalArgumentException> { read(v4.copyOf().apply { this[11] = 2 } + last) }
    SongAudioFile.write(file, listOf(cents, plain.copy(timeMs = 50), seeded))
    assertEquals(listOf(plain.copy(timeMs = 50), cents, seeded), SongAudioFile.read(file).notes)
  }

  @Test
  fun `v4 reader rejects an instrument outside the supported range even if serialized`() {
    SongAudioFile.write(file, listOf(cents.copy(instrument = 20)))
    assertFailsWith<IllegalArgumentException> { SongAudioFile.read(file) }
  }
}
