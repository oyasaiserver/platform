package com.baakun.dynamicprofile.storage

import com.baakun.dynamicprofile.data.PromotionRecord
import com.baakun.dynamicprofile.data.Stats
import java.io.File
import java.sql.Connection
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class ProfileDatabaseBoundaryTest {
  @TempDir lateinit var folder: File

  private val file
    get() = File(folder, "data/profiles.db")

  private val first = UUID(0, 1)
  private val second = UUID(0, 2)

  private fun ProfileDatabase.version(feature: String): Int? = read { c ->
    c.prepareStatement("SELECT version FROM schema_versions WHERE feature = ?").use { s ->
      s.setString(1, feature)
      s.executeQuery().use { rows -> if (rows.next()) rows.getInt(1) else null }
    }
  }

  private fun sql(statement: String): (Connection) -> Unit = { c ->
    c.createStatement().use { it.executeUpdate(statement) }
  }

  private fun ProfileDatabase.entries(): List<Int> = read { c ->
    c.createStatement().use { s ->
      s.executeQuery("SELECT n FROM entries ORDER BY n").use { rows ->
        buildList { while (rows.next()) add(rows.getInt(1)) }
      }
    }
  }

  private val create = sql("CREATE TABLE entries (n INTEGER PRIMARY KEY)")

  @Test
  fun featureVersionsAreIndependentAndOnlyNewStepsRunAfterRestart() {
    ProfileDatabase(file).use { db ->
      db.migrate("ranks_2", listOf(create, sql("INSERT INTO entries VALUES (8)")))
      db.migrate("titles", listOf(sql("INSERT INTO entries VALUES (3)")))
    }
    ProfileDatabase(file).use { db ->
      val steps =
          listOf(
              create,
              sql("INSERT INTO entries VALUES (8)"),
              sql("INSERT INTO entries VALUES (13)"),
          )
      db.migrate("ranks_2", steps)
      db.migrate("ranks_2", steps)
      assertEquals(listOf(3, 8, 13), db.entries())
      assertEquals(3, db.version("ranks_2"))
      assertEquals(1, db.version("titles"))
    }
  }

  @Test
  fun invalidFeatureNamesNeverRunAnyStep() {
    ProfileDatabase(file).use { db ->
      db.migrate("known", listOf(create))
      for (feature in listOf("", "_prefix", "9first", "capS", "with space", "a-b")) {
        assertFailsWith<IllegalArgumentException> {
          db.migrate(feature, listOf(sql("INSERT INTO entries VALUES (1)")))
        }
      }
      assertTrue(db.entries().isEmpty())
    }
  }

  @Test
  fun olderPluginCannotDowngradeANewerSchema() {
    ProfileDatabase(file).use { db ->
      db.migrate("items", listOf(create, sql("INSERT INTO entries VALUES (4)")))
      val failure =
          assertFailsWith<ExecutionException> {
            db.migrate("items", listOf(sql("DELETE FROM entries")))
          }
      assertIs<IllegalStateException>(failure.cause)
      assertEquals(2, db.version("items"))
      assertEquals(listOf(4), db.entries())
    }
  }

  @Test
  fun laterStepFailureRollsBackTheEntirePendingBatchAndItsVersions() {
    ProfileDatabase(file).use { db ->
      db.migrate("items", listOf(create))
      val insert = sql("INSERT INTO entries VALUES (7)")
      val failure =
          assertFailsWith<ExecutionException> {
            db.migrate("items", listOf(create, insert, insert))
          }
      assertIs<java.sql.SQLException>(failure.cause)
      assertEquals(1, db.version("items"))
      assertTrue(db.entries().isEmpty())
      db.migrate("items", listOf(create, insert, sql("INSERT INTO entries VALUES (12)")))
      assertEquals(listOf(7, 12), db.entries())
      assertEquals(3, db.version("items"))
    }
  }

  @Test
  fun readerSeesOnlyCommittedStepsEvenDuringAMigration() {
    ProfileDatabase(file).use { db ->
      db.migrate("items", listOf(create))
      val inspect: (Connection) -> Unit = {
        assertEquals(1, db.version("items"))
        assertTrue(db.entries().isEmpty())
      }
      db.migrate("items", listOf(create, sql("INSERT INTO entries VALUES (2)"), inspect))
      assertEquals(listOf(2), db.entries())
      assertEquals(3, db.version("items"))
    }
  }

  private fun profile(id: UUID, exp: Int, vararg notes: String): Stats =
      Stats(uuid = id.toString(), exp = exp).apply {
        notes.forEach {
          promotions.records.add(PromotionRecord(note = it, playedSec = Long.MAX_VALUE))
        }
      }

  @Test
  fun replacingHistoryTruncatesOldPositionsAndPreservesOtherPlayersAndDuplicateNotes() {
    ProfileDatabase(file).use { db ->
      db.save(first, profile(first, 1, "old", "stale"))
      db.save(second, profile(second, 2, "Z", "A", "Z"))
      db.save(first, profile(first, 3))
      db.flush()
    }
    ProfileDatabase(file).use { db ->
      val profiles = db.loadAll()
      assertEquals(3, profiles.getValue(first).exp)
      assertTrue(profiles.getValue(first).promotions.records.isEmpty())
      val history = profiles.getValue(second).promotions.records
      assertEquals(listOf("Z", "A", "Z"), history.map { it.note })
      assertTrue(history.all { it.playedSec == Long.MAX_VALUE })
    }
  }

  @Test
  fun deletingAProfileCascadesOnlyToItsOwnHistory() {
    ProfileDatabase(file).use { db ->
      db.save(first, profile(first, 1, "remove"))
      db.save(second, profile(second, 2, "keep"))
      db.write { c ->
        c.prepareStatement("DELETE FROM profiles WHERE uuid = ?").use {
          it.setString(1, first.toString())
          it.executeUpdate()
        }
      }
      db.flush()
      val profiles = db.loadAll()
      assertEquals(setOf(second), profiles.keys)
      assertEquals("keep", profiles.getValue(second).promotions.records.single().note)
      db.read { c ->
        c.createStatement().use { statement ->
          statement.executeQuery("SELECT uuid, COUNT(*) FROM promotions GROUP BY uuid").use { rows
            ->
            assertTrue(rows.next())
            assertEquals(second.toString(), rows.getString(1))
            assertEquals(1, rows.getInt(2))
            assertFalse(rows.next())
          }
        }
      }
    }
  }

  @Test
  fun concurrentProducersPreserveEachPlayersLastQueuedSnapshot() {
    val ids = (1L..4L).map { UUID(0, it) }
    ProfileDatabase(file).use { db ->
      val pool = Executors.newFixedThreadPool(ids.size)
      val release = CountDownLatch(1)
      try {
        val tasks = ids.map { id ->
          pool.submit(
              Callable<Unit> {
                release.await()
                for (i in 1..8) db.save(id, profile(id, i, "$id/$i"))
              }
          )
        }
        release.countDown()
        tasks.forEach { it.get(30, TimeUnit.SECONDS) }
      } finally {
        pool.shutdownNow()
      }
      db.flush()
      val profiles = db.loadAll()
      assertEquals(ids.toSet(), profiles.keys)
      for (id in ids) {
        val stored = profiles.getValue(id)
        assertEquals(8, stored.exp)
        assertEquals("$id/8", stored.promotions.records.single().note)
      }
    }
  }

  @Test
  fun successfulLaterWritesDoNotClearTheOriginalFailureSignal() {
    val failure = IllegalStateException("write refused")
    val reports = mutableListOf<Throwable>()
    val db = ProfileDatabase(file, reports::add)
    try {
      db.write { throw failure }
      db.save(second, profile(second, 91))
      assertSame(failure, assertFailsWith<IllegalStateException> { db.flush() }.cause)
      assertEquals(listOf<Throwable>(failure), reports)
      assertEquals(91, db.loadAll().getValue(second).exp)
    } finally {
      assertSame(failure, assertFailsWith<IllegalStateException> { db.close() }.cause)
    }
    ProfileDatabase(file).use { it.flush() }
  }

  @Test
  fun closedDatabaseRejectsQueuedOperationsWithoutReplacingSavedData() {
    val db = ProfileDatabase(file)
    db.use { it.save(first, profile(first, 1)) }
    assertFailsWith<RejectedExecutionException> { db.save(first, profile(first, 2)) }
    assertFailsWith<RejectedExecutionException> { db.migrate("items", listOf(create)) }
    ProfileDatabase(file).use { assertEquals(1, it.loadAll().getValue(first).exp) }
  }

  @Test
  fun preexistingProfilesPreventAFirstImportEvenForNewUsers() {
    File(folder, "$first.json").writeText("""{"uuid":"$first","exp":999}""")
    File(folder, "$second.json").writeText("""{"uuid":"$second"}""")
    ProfileDatabase(file).use { db ->
      db.save(first, profile(first, 2))
      val result = db.importLegacy(folder)
      assertTrue(result.imported)
      assertEquals(0, result.loaded)
      assertTrue(result.failedFiles.isEmpty())
      assertEquals(mapOf(first to 2), db.loadAll().mapValues { it.value.exp })
      assertFalse(db.importLegacy(folder).imported)
    }
  }

  @Test
  fun explicitNullsAndMalformedNamesAreReportedInOrderWithoutInventingUserIds() {
    val invalid =
        listOf(
            """"friends":null""",
            """"recommends":null""",
            """"promotions":{"records":null}""",
            """"promotions":{"records":[null]}""",
            """"lastLogin":null""",
            """"introduction":null""",
        )
    val ids = invalid.indices.map { UUID(0, it + 1L) }
    for ((id, field) in ids.zip(invalid).reversed()) {
      File(folder, "$id.json").writeText("""{"uuid":"$id",$field}""")
    }
    File(folder, "unknown.json").writeText("{}")
    File(folder, "ignored.txt").writeText("bad")
    File(folder, "folder.json").mkdir()
    val expected = ids.map { "$it.json" } + "unknown.json"
    ProfileDatabase(file).use { db ->
      val notices = mutableListOf<String>()
      val result = db.importLegacy(folder, notices::add)
      assertEquals(expected, notices)
      assertEquals(expected, result.failedFiles)
      assertEquals(ids.toSet(), db.failedUsers())
      assertTrue(db.loadAll().isEmpty())
    }
  }

  @Test
  fun abortingTheErrorCallbackRollsBackProfilesAndFailureRecordsForRetry() {
    File(folder, "$first.json").writeText("""{"uuid":"$first","exp":4}""")
    File(folder, "$second.json").writeText("null")
    File(folder, "unknown.json").writeText("null")
    ProfileDatabase(file).use { db ->
      val error =
          assertFailsWith<ExecutionException> {
            db.importLegacy(folder) { if (it == "unknown.json") error("stop") }
          }
      assertIs<IllegalStateException>(error.cause)
      assertNull(db.version("legacy_json_import"))
      assertTrue(db.loadAll().isEmpty())
      assertTrue(db.failedUsers().isEmpty())
      File(folder, "$second.json").writeText("""{"uuid":"$second","exp":5}""")
      assertEquals(2, db.importLegacy(folder).loaded)
      assertEquals(mapOf(first to 4, second to 5), db.loadAll().mapValues { it.value.exp })
    }
  }
}
