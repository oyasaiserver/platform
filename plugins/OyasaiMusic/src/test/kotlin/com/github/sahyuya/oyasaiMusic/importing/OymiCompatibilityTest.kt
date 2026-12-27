package com.github.sahyuya.oyasaiMusic.importing

import com.github.sahyuya.oyasaiMusic.audio.VanillaSoundCatalog
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import java.nio.ByteBuffer
import java.nio.file.Path
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.Isolated

@Isolated
class OymiCompatibilityTest {
  @TempDir lateinit var directory: Path

  private fun hex(s: String) = HexFormat.of().parseHex(s.replace(" ", ""))

  private val legacy = hex("0000012c 01 18 64 9c")
  private val cents = hex("0000012c 13 ffe7 64 64")
  private val textSound = """{"0":"minecraft:block.test"}"""
  private val patternSound = """{"0":{"event":"minecraft:block.other","pattern":2}}"""

  // ビッグエンディアンの20バイトのヘッダーとJSON、手書きの音符を組み合わせる。
  private fun fixture(
      version: Int,
      sounds: String? = null,
      notes: ByteArray = if (version == 4) cents else legacy,
      count: Int = 1,
      duration: Int = 300,
      song: String? = null,
  ): ByteArray {
    val json =
        buildString {
              append("""{"format":"oyasai-midi-import","version":$version""")
              if (sounds != null) append(""","customSounds":$sounds""")
              if (song != null) append(""","song":$song""")
              append("}")
            }
            .toByteArray()
    return ByteBuffer.allocate(20)
        .put(hex("4f594d49"))
        .putShort(version.toShort())
        .putShort(0)
        .putInt(json.size)
        .putInt(count)
        .putInt(duration)
        .array() + json + notes
  }

  // サーバーを起動せず、公開の read 経路に合成カタログを与える。テスト後は必ず元へ戻す。
  private fun withCatalog(test: () -> Unit) {
    val field =
        VanillaSoundCatalog::class.java.getDeclaredField("byEvent").apply { isAccessible = true }
    val before = field.get(null)
    val entries =
        VanillaSoundCatalog.parseDefinitions(
            """{"block.test":{"sounds":["one"]},"block.other":{"sounds":["one","two"]}}"""
        )
    try {
      field.set(null, entries.associateBy { it.eventKey })
      test()
    } finally {
      field.set(null, before)
    }
  }

  @Test
  fun `all versions import from bytes and files including both custom sound layouts`() =
      withCatalog {
        val note = NoteEvent(300, 4, 24, 100, -100)
        val fine = NoteEvent(300, 19, 11, 100, 100, pitchCents = -25)
        val fixtures =
            listOf(
                fixture(1) to note,
                fixture(2, textSound) to
                    note.copy(customSound = "minecraft:block.test", customSoundSeed = 0L),
                fixture(3, patternSound) to
                    note.copy(customSound = "minecraft:block.other", customSoundSeed = 0L),
                fixture(4) to fine,
                fixture(4, patternSound) to
                    fine.copy(customSound = "minecraft:block.other", customSoundSeed = 0L),
            )
        val file = directory.resolve("test.oyasai").toFile()
        for ((bytes, event) in fixtures) {
          val expected = OyasaiMidiImportFile.ImportedSong("無題の楽曲", 120, 300, listOf(event))
          assertEquals(expected, OyasaiMidiImportFile.read(bytes))
          file.writeBytes(bytes)
          assertEquals(expected, OyasaiMidiImportFile.read(file))
          for (size in bytes.indices) invalid(bytes.copyOf(size))
          invalid(bytes + 0)
          invalid(bytes.copyOf().apply { this[15] = 2 })
        }
      }

  private fun invalid(bytes: ByteArray) {
    assertFailsWith<IllegalArgumentException> { OyasaiMidiImportFile.read(bytes) }
  }

  @Test
  fun `titles tempo unsigned duration and stable instrument ids are preserved`() {
    val notes =
        (0..19).map { legacy.copyOf().apply { this[4] = it.toByte() } }.reduce { a, b -> a + b }
    val imported =
        OyasaiMidiImportFile.read(
            fixture(
                1,
                notes = notes,
                count = 20,
                duration = -1,
                song = """{"title":"  試験  ","displayBpm":60001}""",
            )
        )
    assertEquals("試験", imported.title)
    assertEquals(60000, imported.bpm)
    assertEquals(0xffffffffL, imported.durationMs)
    assertEquals(listOf(0, 4, 1, 2, 3) + (5..19), imported.notes.map { it.instrument })
    val empty =
        OyasaiMidiImportFile.read(
            fixture(
                1,
                notes = byteArrayOf(),
                count = 0,
                song = """{"title":"${"字".repeat(121)}","displayBpm":0}""",
            )
        )
    assertEquals(120, empty.title.length)
    assertEquals(1, empty.bpm)
    assertEquals(emptyList(), empty.notes)
  }

  @Test
  fun `header metadata and note limits are checked independently`() {
    val bytes = fixture(1)
    for ((at, value) in listOf(0 to 0, 5 to 0, 5 to 5, 7 to 1, 8 to 2, 11 to 1, 12 to 1, 20 to 0)) {
      invalid(bytes.copyOf().apply { this[at] = value.toByte() })
    }
    invalid(fixture(1, count = 1_000_001))
    invalid(fixture(1, duration = 299))
    invalid(fixture(1).apply { this[5] = 4 })
    invalid(fixture(1, notes = hex("80000000 00 00 00 00"), duration = -1))
    for ((at, value) in listOf(4 to 20, 5 to 74, 6 to 101, 7 to -101, 7 to 101)) {
      invalid(fixture(1, notes = legacy.copyOf().apply { this[at] = value.toByte() }))
    }
    val range = hex("00000000 00 eae8 00 9c 0000012c 13 1c84 64 64")
    assertEquals(
        listOf(-5400, 7300),
        OyasaiMidiImportFile.read(fixture(4, notes = range, count = 2)).notes.map { it.pitchCents },
    )
    for (pitch in listOf("eae7", "1c85")) invalid(
        fixture(4, notes = hex("00000000 00 $pitch 00 00"))
    )
  }

  @Test
  fun `sound map requirements and sparse indexes follow the version`() = withCatalog {
    invalid(fixture(1, textSound))
    for (version in 2..3) invalid(fixture(version))
    for (version in 2..4) invalid(fixture(version, "{}"))
    invalid(fixture(2, patternSound))
    invalid(fixture(3, textSound))
    for (bad in listOf(0, 65536, 3)) invalid(fixture(3, patternSound.replace(":2}", ":$bad}")))
    invalid(fixture(3, patternSound.replace("other", "absent")))
    invalid(fixture(2, textSound.replace("0", "1")))
    invalid(fixture(2, textSound.replace("0", "00")))
    invalid(
        fixture(
            2,
            """{"1":"minecraft:block.test","0":"minecraft:block.test"}""",
            legacy + legacy,
            2,
        )
    )
    val sparse =
        OyasaiMidiImportFile.read(fixture(2, textSound.replace("0", "1"), legacy + legacy, 2))
    assertEquals(listOf(null, "minecraft:block.test"), sparse.notes.map { it.customSound })
  }
}
