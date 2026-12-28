package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.db.DatabaseManager
import com.github.sahyuya.oyasaiMusic.db.SongRepository
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import java.io.IOException
import java.nio.file.DirectoryNotEmptyException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.sql.SQLException
import java.util.Collections
import java.util.UUID
import java.util.concurrent.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.junit.jupiter.api.io.TempDir

class DraftAudioTest {
  @TempDir lateinit var directory: Path
  private val author = UUID(0, 1)
  private val notes = listOf(NoteEvent(0, 2, 12, 90, -10))
  private val file
    get() = directory.resolve("author/new.bin").toFile()

  @Test
  fun `a rejected write removes the empty reservation`() {
    val tooMany = Collections.nCopies(1_000_001, notes.single())
    assertFailsWith<IllegalArgumentException> {
      saveRecordingAudio<Long>(file, tooMany, isRegistered = { error("unexpected lookup") }) {
        error("unexpected insert")
      }
    }
    assertFalse(file.exists())
  }

  @Test
  fun `partial output is removed and the original write error reaches the caller`() {
    val failure = IOException("write interrupted")
    val thrown =
        assertFailsWith<IOException> {
          saveRecordingAudio<Long>(
              file,
              notes,
              isRegistered = { error("unexpected lookup") },
              write = { output, _ ->
                output.writeBytes(byteArrayOf(1, 2))
                throw failure
              },
          ) {
            error("unexpected insert")
          }
        }
    assertSame(failure, thrown)
    assertFalse(file.exists())
  }

  @Test
  fun `a name collision cannot overwrite or delete an existing song`() {
    val older = listOf(NoteEvent(100, 0, 7, 80, 0))
    SongAudioFile.write(file, older)
    assertFailsWith<FileAlreadyExistsException> {
      saveRecordingAudio<Long>(file, notes, isRegistered = { error("unexpected lookup") }) {
        error("unexpected insert")
      }
    }
    assertEquals(older, SongAudioFile.read(file).notes)
  }

  @Test
  fun `a failed SQLite insert keeps the earlier song and removes only the new file`() {
    val db = DatabaseManager(directory.resolve("music.db").toFile())
    db.connect()
    try {
      val songs = SongRepository(db)
      val old = directory.resolve("old.bin").toFile()
      val oldId =
          saveRecordingAudio<Long>(old, notes, isRegistered = { db.isAudioRegistered(old.name) }) {
            songs.insertDraft(author, "old", 120, "MUSIC_DISC_13", 0, old.name)
          }
      db.transaction { connection ->
        connection.createStatement().use {
          it.execute(
              "CREATE TRIGGER reject_draft AFTER INSERT ON songs " +
                  "BEGIN SELECT RAISE(ABORT, 'insert rejected'); END"
          )
        }
      }
      assertFailsWith<SQLException> {
        saveRecordingAudio<Long>(
            file,
            notes,
            isRegistered = { db.isAudioRegistered("author/new.bin") },
        ) {
          songs.insertDraft(author, "new", 120, "MUSIC_DISC_13", 0, "author/new.bin")
        }
      }
      assertFalse(file.exists())
      assertNull(songs.findById(oldId + 1))
      assertEquals(old.name, assertNotNull(songs.findById(oldId)).fileName)
      assertEquals(notes, SongAudioFile.read(old).notes)
    } finally {
      db.close()
    }
  }

  @Test
  fun `cancellation after writing discards the unregistered audio`() {
    val cancelled = CancellationException()
    val thrown =
        assertFailsWith<CancellationException> {
          saveRecordingAudio<Long>(file, notes, isRegistered = { false }) {
            assertEquals(notes, SongAudioFile.read(file).notes)
            throw cancelled
          }
        }
    assertSame(cancelled, thrown)
    assertFalse(file.exists())
  }

  @Test
  fun `a callback failure after commit cannot delete registered audio`() {
    val db = DatabaseManager(directory.resolve("music.db").toFile())
    db.connect()
    try {
      val songs = SongRepository(db)
      val failure = IllegalStateException("callback rejected")
      var songId: Long? = null
      val thrown =
          assertFailsWith<IllegalStateException> {
            songId =
                saveRecordingAudio<Long>(
                    file,
                    notes,
                    isRegistered = { db.isAudioRegistered("author/new.bin") },
                ) {
                  songs.insertDraft(author, "new", 120, "MUSIC_DISC_13", 0, "author/new.bin")
                }
            throw failure
          }
      assertSame(failure, thrown)
      val saved = assertNotNull(songs.findById(requireNotNull(songId)))
      assertEquals("author/new.bin", saved.fileName)
      assertEquals(notes, SongAudioFile.read(directory.resolve(saved.fileName).toFile()).notes)
    } finally {
      db.close()
    }
  }

  @Test
  fun `cleanup failure is suppressed on the original exception`() {
    val failure = IOException("write interrupted")
    val warning = IllegalStateException("warning failed")
    val thrown =
        assertFailsWith<IOException> {
          saveRecordingAudio<Long>(
              file,
              notes,
              isRegistered = { error("unexpected lookup") },
              onDeleteFailure = { throw warning },
              write = { output, _ ->
                val path = output.toPath()
                Files.delete(path)
                Files.createDirectory(path)
                Files.createFile(path.resolve("occupied"))
                throw failure
              },
          ) {
            error("unexpected insert")
          }
        }
    assertSame(failure, thrown)
    assertEquals(2, thrown.suppressed.size)
    assertIs<DirectoryNotEmptyException>(thrown.suppressed[0])
    assertSame(warning, thrown.suppressed[1])
  }

  @Test
  fun `a registration error after SQLite commit keeps the referenced audio`() {
    val db = DatabaseManager(directory.resolve("music.db").toFile())
    db.connect()
    try {
      val songs = SongRepository(db)
      val failure = SQLException("commit completed but its result was lost")
      var songId: Long? = null
      val thrown =
          assertFailsWith<SQLException> {
            saveRecordingAudio<Long>(
                file,
                notes,
                isRegistered = { db.isAudioRegistered("author/new.bin") },
            ) {
              songId = songs.insertDraft(author, "new", 120, "MUSIC_DISC_13", 0, "author/new.bin")
              throw failure
            }
          }
      assertSame(failure, thrown)
      val saved = assertNotNull(songs.findById(requireNotNull(songId)))
      assertEquals(notes, SongAudioFile.read(directory.resolve(saved.fileName).toFile()).notes)
    } finally {
      db.close()
    }
  }

  @Test
  fun `a failed registration check leaves the audio and preserves both errors`() {
    val failure = SQLException("commit outcome unknown")
    val lookup = SQLException("connection closed")
    val thrown =
        assertFailsWith<SQLException> {
          saveRecordingAudio<Long>(file, notes, isRegistered = { throw lookup }) { throw failure }
        }
    assertSame(failure, thrown)
    assertSame(lookup, thrown.suppressed.single())
    assertEquals(notes, SongAudioFile.read(file).notes)
  }

  @Test
  fun `cancelling a real ticket before and during insert removes unregistered audio`() {
    val db = DatabaseManager(directory.resolve("music.db").toFile())
    db.connect()
    try {
      val songs = SongRepository(db)
      val jobs = CircuitJobs()
      val pos = CircuitPos(0, 0, 0)
      val ticket =
          requireNotNull(
              jobs.submit(
                  playerId = author,
                  enabled = { true },
                  worker = {},
                  main = {},
                  capture = { CircuitSnapshot(CircuitRegion(pos, pos), emptyMap()) },
                  eligible = { true },
                  onError = { throw it },
                  onEmpty = {},
                  save = { _, _ -> Unit },
                  onSaved = { _, _ -> },
              )
          )
      var songId: Long? = null
      assertFailsWith<CancellationException> {
        saveRecordingAudio<Long>(
            file,
            notes,
            isRegistered = { db.isAudioRegistered("author/new.bin") },
            persist = { ticket.persist(db, it) },
        ) {
          val inserted = songs.insertDraft(author, "new", 120, "MUSIC_DISC_13", 0, "author/new.bin")
          songId = inserted
          jobs.cancel(author)
          inserted
        }
      }
      assertNull(songs.findById(requireNotNull(songId)))
      assertFalse(file.exists())

      // 同じ失効済みの依頼は INSERT に到達しないため、DB を再照会しなくても削除できる。
      assertFailsWith<CancellationException> {
        saveRecordingAudio<Long>(
            file,
            notes,
            isRegistered = { error("unexpected lookup") },
            persist = { ticket.persist(db, it) },
        ) {
          error("unexpected insert")
        }
      }
      assertFalse(file.exists())
    } finally {
      db.close()
    }
  }
}
