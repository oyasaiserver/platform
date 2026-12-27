package com.github.sahyuya.oyasaiMusic.db

import com.github.sahyuya.oyasaiMusic.model.Song
import java.nio.file.Path
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir

class PlaylistReorderTest {
  @TempDir lateinit var directory: Path
  private lateinit var db: DatabaseManager
  private lateinit var library: SongRepository
  private lateinit var playlists: PlaylistRepository
  private val owner = UUID(0, 1)
  private val author = UUID(0, 2)
  private var playlist = 0L

  @BeforeEach
  fun start() {
    db = DatabaseManager(directory.resolve("music.db").toFile())
    db.connect()
    library = SongRepository(db)
    playlists = PlaylistRepository(db)
  }

  @AfterEach fun stop() = db.close()

  private fun add(name: Char): Song {
    val id = library.insertDraft(author, name.toString(), 120, "MUSIC_DISC_13", 0, "$name.bin")
    if (name != 'X' && name != 'Y') library.setPublishedAndClaimFirstAnnouncement(id, true)
    val song = requireNotNull(library.findById(id))
    assertEquals(
        PlaylistRepository.AddSongResult.ADDED,
        playlists.addSong(playlist, owner, id, song.recordIdentity),
    )
    return song
  }

  private fun create(names: String): List<Song> {
    playlist = requireNotNull(playlists.create(owner, names))
    names.forEach(::add)
    return playlists.listSongs(playlist).filter { it.published }
  }

  private fun order() = playlists.listSongs(playlist).joinToString("") { it.title }

  private fun move(visible: List<Song>, from: Song, target: Song?): Boolean {
    return playlists.reorderVisibleSongs(playlist, visible, from, target)
  }

  @Test
  fun `upward move with a hidden first song uses the clicked song`() {
    val view = create("XBCD")
    assertTrue(move(view, view[2], view[1]))
    assertEquals("XBDC", order())
  }

  @Test
  fun `moving down never shifts a hidden middle song`() {
    val view = create("BXCD")
    assertTrue(move(view, view[0], view[1]))
    assertEquals("CXBD", order())
  }

  @Test
  fun `an empty slot means last visible slot even with a hidden tail`() {
    val view = create("BXCDY")
    assertTrue(move(view, view[0], null))
    assertEquals("CXDBY", order())
  }

  @Test
  fun `without hidden songs both directions and empty slots retain their meaning`() {
    val view = create("BCD")
    assertTrue(move(view, view[2], view[0]))
    assertEquals("DBC", order())
    val next = playlists.listSongs(playlist)
    assertTrue(move(next, next[0], next[1]))
    assertEquals("BDC", order())
    val last = playlists.listSongs(playlist)
    assertTrue(move(last, last[1], null))
    assertEquals("BCD", order())
  }

  @Test
  fun `a removed destination never turns into an empty slot`() {
    val view = create("XBCDE")
    playlists.removeSong(playlist, requireNotNull(view[1].id))
    val changed = move(view, view[3], view[1])
    assertEquals("XBDE", order())
    assertFalse(changed)
  }

  @Test
  fun `removing the source leaves every other song in its original position`() {
    val view = create("XBCD")
    playlists.removeSong(playlist, requireNotNull(view[2].id))
    val changed = move(view, view[2], view[0])
    assertEquals("XBC", order())
    assertFalse(changed)
  }

  @Test
  fun `a different song reusing the same id cannot be moved by an old screen`() {
    val view = create("BCD")
    val removed = view[1]
    library.deleteMatching(requireNotNull(removed.id), removed.recordIdentity)
    val replacement = add('E')
    assertEquals(removed.id, replacement.id)
    val changed = move(view, removed, view[0])
    assertEquals("BDE", order())
    assertFalse(changed)
  }

  @Test
  fun `a hole left by removal does not renumber a hidden entry`() {
    val view = create("ABXCD")
    playlists.removeSong(playlist, requireNotNull(view[0].id))
    val remaining = view.drop(1)
    assertTrue(move(remaining, remaining[2], remaining[0]))
    assertEquals("DXBC", order())
    db.transaction { conn ->
      conn.createStatement().use { st ->
        st.executeQuery(
                "SELECT position FROM playlist_songs ps JOIN songs s ON ps.song_id=s.id WHERE s.title='X'"
            )
            .use {
              assertTrue(it.next())
              assertEquals(2, it.getInt(1))
            }
      }
    }
  }

  @Test
  fun `a second move from a stale view cannot undo the first one`() {
    val view = create("BCXD")
    assertTrue(move(view, view[2], view[0]))
    assertFalse(move(view, view[1], view[2]))
    assertEquals("DBXC", order())
  }

  @Test
  fun `placing a song onto itself or the last visible song into a blank is a no-op`() {
    val view = create("BXCDY")
    assertFalse(move(view, view[0], view[0]))
    assertFalse(move(view, view[2], null))
    assertEquals("BXCDY", order())
  }
}
