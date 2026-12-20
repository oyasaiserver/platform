package com.github.sahyuya.oyasaiMusic

import com.github.sahyuya.oyasaiMusic.audio.rescaleTime
import com.github.sahyuya.oyasaiMusic.db.*
import com.github.sahyuya.oyasaiMusic.gui.SongAccess
import com.github.sahyuya.oyasaiMusic.util.MusicText
import java.nio.file.Path
import java.util.UUID
import kotlin.test.*
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.io.TempDir

class MusicTextTest {
  @TempDir lateinit var directory: Path

  @Test
  fun literalNames() {
    for (name in listOf("R&B", "rock&roll", "Tom & Jerry", "&#123", "&k", "A&b")) {
      assertEquals(name, MusicText.plain(name))
    }
    assertEquals("&a", MusicText.plain("&&a"))
    assertEquals("HelloWorld", MusicText.plain("&cHello&rWorld"))
    assertEquals("&b", MusicText.searchable("&b"))
    assertEquals("&b", PlainTextComponentSerializer.plainText().serialize(MusicText.display("&b")))
    assertTrue(MusicText.plain("&6&l &r").isBlank())
  }

  @Test
  fun displayMatchesSearch() {
    val name = "&6&l春&rの&#FF8800訪れ"
    val display = MusicText.display(name)
    assertEquals("春の訪れ", PlainTextComponentSerializer.plainText().serialize(display))
    assertEquals("春の訪れ", MusicText.plain(name))
    assertEquals(NamedTextColor.GOLD, MusicText.display("&6&l春").children().single().color())
    assertEquals(
        TextDecoration.State.TRUE,
        MusicText.display("&6&l春").children().single().decoration(TextDecoration.BOLD),
    )
    assertEquals(0xff8800, MusicText.display("&#FF8800春").children().single().color()?.value())
  }

  @Test
  fun searchAfterRenameAndRestart() {
    val db = DatabaseManager(directory.resolve("music.db").toFile())
    db.connect()
    try {
      val owner = UUID.randomUUID()
      val repo = SongRepository(db)
      val access = SongAccess.Snapshot(owner, emptyMap())
      fun search(text: String) = repo.visibleIds(access, SongSort.TITLE_ASC, owner, text, true)
      val id = repo.insertDraft(owner, "&a春&bの&c訪れ", 120, "MUSIC_DISC_13", 0, "a.bin")
      assertEquals(listOf(id), search("春の訪れ"))
      assertEquals(listOf(id), search("&6春の"))
      assertTrue(search("%").isEmpty())
      assertTrue(
          repo.updateSettings(id, assertNotNull(repo.findById(id)).recordIdentity, title = "&lR&B")
      )
      db.close()
      db.connect()
      assertEquals(listOf(id), search("R&B"))
      assertTrue(search("春").isEmpty())
    } finally {
      db.close()
    }
  }

  @Test
  fun bpmConversion() {
    assertEquals(500, rescaleTime(1000, 120, 240))
    assertFailsWith<ArithmeticException> { rescaleTime(Int.MAX_VALUE, 120, 1) }
    assertFailsWith<IllegalArgumentException> { rescaleTime(1, 120, 60001) }
  }
}
