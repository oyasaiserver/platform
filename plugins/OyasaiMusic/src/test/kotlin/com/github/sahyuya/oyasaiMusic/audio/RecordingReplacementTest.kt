package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.db.DatabaseManager
import com.github.sahyuya.oyasaiMusic.db.SongRepository
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import java.nio.file.DirectoryNotEmptyException
import java.nio.file.Files
import java.nio.file.Path
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.logging.Filter
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class RecordingReplacementTest {
  @TempDir lateinit var directory: Path

  @Test
  fun `close waits for the recording transaction to commit`() {
    val db = DatabaseManager(directory.resolve("music.db").toFile())
    val songs = SongRepository(db)
    val close = FutureTask { db.close() }
    val closer = Thread(close).apply { isDaemon = true }
    db.connect()
    try {
      val id = db.transaction { connection ->
        val id = songs.insertDraft(UUID(0, 1), "original", 120, "MUSIC_DISC_13", 0, "old.bin")
        closer.start()
        // 終了処理がロックを待つか、先に接続を閉じるまで取引を確定させない。
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (
            !close.isDone && closer.state != Thread.State.BLOCKED && System.nanoTime() < deadline
        ) {
          Thread.yield()
        }
        assertFalse(connection.isClosed)
        assertEquals(Thread.State.BLOCKED, closer.state)
        id
      }
      close.get(5, TimeUnit.SECONDS)
      assertFailsWith<IllegalStateException> { db.transaction {} }
      db.connect()
      assertEquals("old.bin", assertNotNull(songs.findById(id)).fileName)
    } finally {
      db.close()
    }
  }

  private val warnings = mutableListOf<String>()
  private val logger =
      Logger.getAnonymousLogger().apply {
        filter = Filter { record ->
          warnings.add(record.message)
          false
        }
      }
  private val original = listOf(NoteEvent(0, 1, 7, 80, 0))
  private val replacement = listOf(NoteEvent(100, 2, 12, 90, -10))
  private val old
    get() = directory.resolve("author/old.bin").toFile()

  private fun withSong(
      test: (DatabaseManager, SongRepository, RecordingReplacementTarget) -> Unit
  ) {
    val db = DatabaseManager(directory.resolve("music.db").toFile())
    db.connect()
    try {
      val songs = SongRepository(db)
      SongAudioFile.write(old, original)
      val id = songs.insertDraft(UUID(0, 1), "original", 120, "MUSIC_DISC_13", 0, "author/old.bin")
      val song = assertNotNull(songs.findById(id))
      test(db, songs, RecordingReplacementTarget(id, song.fileName, song.recordIdentity))
    } finally {
      db.close()
    }
  }

  @Test
  fun `lost commit result preserves the registered replacement and the old file`() =
      withSong { db, songs, target ->
        val failure = SQLException("lost commit result")
        val thrown =
            assertFailsWith<SQLException> {
              target.replaceAudio(directory.toFile(), db, songs, replacement, null, logger) {
                  replace ->
                assertEquals(target.songId, replace().id)
                throw failure
              }
            }
        assertSame(failure, thrown)
        assertTrue(thrown.suppressed.isEmpty())
        val saved = assertNotNull(songs.findById(target.songId))
        assertEquals(
            replacement,
            SongAudioFile.read(directory.resolve(saved.fileName).toFile()).notes,
        )
        assertEquals(original, SongAudioFile.read(old).notes)
      }

  @Test
  fun `closed database after commit cannot cause deletion even on cancellation`() =
      withSong { db, songs, target ->
        val failure = CancellationException()
        val thrown =
            assertFailsWith<CancellationException> {
              target.replaceAudio(directory.toFile(), db, songs, replacement, 90, logger) { replace
                ->
                assertEquals(target.songId, replace().id)
                db.close()
                throw failure
              }
            }
        assertSame(failure, thrown)
        assertIs<IllegalStateException>(thrown.suppressed.single())
        assertTrue(warnings.isEmpty())
        db.connect()
        val saved = assertNotNull(songs.findById(target.songId))
        assertEquals(90, saved.bpm)
        assertEquals(
            replacement,
            SongAudioFile.read(directory.resolve(saved.fileName).toFile()).notes,
        )
        assertEquals(original, SongAudioFile.read(old).notes)
      }

  @Test
  fun `stale target removes only the rejected replacement even after database shutdown`() =
      withSong { db, songs, target ->
        val stale = target.copy(recordIdentity = "stale")
        val failure =
            assertFailsWith<IllegalStateException> {
              stale.replaceAudio(directory.toFile(), db, songs, replacement, null, logger) { replace
                ->
                try {
                  replace()
                } finally {
                  db.close()
                }
              }
            }
        assertEquals("置換先の楽曲または音源が変更されました。", failure.message)
        db.connect()
        assertTrue(target.matches(songs.findById(target.songId)))
        assertEquals(listOf(old), old.parentFile.listFiles()?.toList())
        assertEquals(original, SongAudioFile.read(old).notes)
      }

  @Test
  fun `failed cleanup preserves the stale target error and warns about the rejected file`() =
      withSong { db, songs, target ->
        val stale = target.copy(recordIdentity = "stale")
        val failure =
            assertFailsWith<IllegalStateException> {
              stale.replaceAudio(directory.toFile(), db, songs, replacement, null, logger) { replace
                ->
                val temporary = old.parentFile.listFiles()!!.single { it != old }.toPath()
                Files.delete(temporary)
                Files.createDirectory(temporary)
                Files.createFile(temporary.resolve("occupied"))
                replace()
              }
            }
        assertEquals("置換先の楽曲または音源が変更されました。", failure.message)
        assertIs<DirectoryNotEmptyException>(failure.suppressed.single())
        val rejected = old.parentFile.listFiles()!!.single { it != old }
        assertEquals("差し替え用の一時音源を削除できませんでした: ${rejected.name}", warnings.single())
        assertTrue(target.matches(songs.findById(target.songId)))
        assertEquals(original, SongAudioFile.read(old).notes)
      }

  @Test
  fun `rolled back replacement removes only the unregistered file`() =
      withSong { db, songs, target ->
        assertFailsWith<CancellationException> {
          target.replaceAudio(directory.toFile(), db, songs, replacement, null, logger) { replace ->
            db.transaction {
              assertEquals(target.songId, replace().id)
              throw CancellationException()
            }
          }
        }
        assertTrue(target.matches(songs.findById(target.songId)))
        assertEquals(listOf(old), old.parentFile.listFiles()?.toList())
        assertEquals(original, SongAudioFile.read(old).notes)
      }

  @Test
  fun `successful BPM update removes the old file and leaves playable audio`() =
      withSong { db, songs, target ->
        val updated = target.replaceAudio(directory.toFile(), db, songs, replacement, 90, logger)
        assertEquals(updated, songs.findById(target.songId))
        assertEquals(90, updated.bpm)
        assertTrue(updated.supportsPositional)
        assertEquals(
            replacement,
            SongAudioFile.read(directory.resolve(updated.fileName).toFile()).notes,
        )
        assertFalse(old.exists())
      }
}
