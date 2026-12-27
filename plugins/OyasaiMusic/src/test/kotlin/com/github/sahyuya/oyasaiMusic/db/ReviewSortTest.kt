package com.github.sahyuya.oyasaiMusic.db

import com.github.sahyuya.oyasaiMusic.model.SongStatus
import java.nio.file.Path
import java.sql.Types
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class ReviewSortTest {
  @TempDir lateinit var dir: Path

  private fun withDatabase(test: (DatabaseManager, SongRepository) -> Unit) {
    val db = DatabaseManager(dir.resolve("reviews.db").toFile())
    db.connect()
    try {
      test(db, SongRepository(db))
    } finally {
      db.close()
    }
  }

  private fun song(
      db: DatabaseManager,
      repo: SongRepository,
      created: Int,
      status: SongStatus,
      requested: Boolean,
      published: Boolean = true,
      limited: Boolean = false,
  ): Long {
    val id = repo.insertDraft(UUID(0, 1), "song$created", 120, "MUSIC_DISC_13", 0, "$created.bin")
    db.transaction { conn ->
      conn
          .prepareStatement(
              "UPDATE songs SET created_at=?, status=?, review_requested_at=?, published=?, limited_publication=? WHERE id=?"
          )
          .use { ps ->
            ps.setInt(1, created)
            ps.setInt(2, status.code)
            if (requested) ps.setInt(3, 1000 - created) else ps.setNull(3, Types.INTEGER)
            ps.setBoolean(4, published)
            ps.setBoolean(5, limited)
            ps.setLong(6, id)
            assertEquals(1, ps.executeUpdate())
          }
    }
    return id
  }

  @Test
  fun `new submission is pending and creation time still breaks the tie`() =
      withDatabase { db, repo ->
        val accepted = song(db, repo, 1, SongStatus.PERMANENT_OK, true)
        val submitted = song(db, repo, 2, SongStatus.DRAFT, false)
        val pending = song(db, repo, 3, SongStatus.DRAFT, true)
        val identity = requireNotNull(repo.findById(submitted)).recordIdentity
        assertTrue(repo.requestReview(submitted, identity))
        assertEquals(
            listOf(submitted, pending, accepted),
            repo.listForReview(ReviewSort.UNREVIEWED_OLDEST_FIRST, 40, 0).map { it.id },
        )
        assertEquals(
            listOf(accepted, pending, submitted),
            repo.listForReview(ReviewSort.REVIEWED_NEWEST_FIRST, 40, 0).map { it.id },
        )
      }

  @Test
  fun `all four sorts preserve the review list filter and group consistently`() =
      withDatabase { db, repo ->
        val approved = song(db, repo, 1, SongStatus.PERMANENT_OK, false)
        val temp = song(db, repo, 2, SongStatus.TEMP_OK, true)
        val rejected = song(db, repo, 3, SongStatus.REJECTED, true)
        val draft = song(db, repo, 4, SongStatus.DRAFT, true, false, true)
        val oldTemp = song(db, repo, 5, SongStatus.TEMP_OK, false)
        val accepted = song(db, repo, 6, SongStatus.PERMANENT_OK, true)
        val declined = song(db, repo, 7, SongStatus.REJECTED, false)
        song(db, repo, 8, SongStatus.DRAFT, false)
        song(db, repo, 9, SongStatus.TEMP_OK, true, false)
        val oldest = listOf(approved, temp, rejected, draft, oldTemp, accepted, declined)
        val expected =
            mapOf(
                ReviewSort.OLDEST to oldest,
                ReviewSort.NEWEST to oldest.reversed(),
                ReviewSort.UNREVIEWED_OLDEST_FIRST to
                    listOf(temp, draft, approved, rejected, oldTemp, accepted, declined),
                ReviewSort.REVIEWED_NEWEST_FIRST to
                    listOf(declined, accepted, oldTemp, rejected, approved, draft, temp),
            )
        for (sort in ReviewSort.entries) {
          assertEquals(
              expected.getValue(sort),
              repo.listForReview(sort, 40, 0).map { it.id },
              sort.name,
          )
        }
      }

  @Test
  fun `the fortieth and forty first entries stay on opposite pages for every sort`() =
      withDatabase { db, repo ->
        val pending = mutableListOf<Long>()
        val decisions = mutableListOf<Long>()
        val all =
            (1..80).map { time ->
              if (time % 2 == 0) song(db, repo, time, SongStatus.TEMP_OK, true).also(pending::add)
              else song(db, repo, time, SongStatus.REJECTED, true).also(decisions::add)
            }
        val expected =
            mapOf(
                ReviewSort.OLDEST to all,
                ReviewSort.NEWEST to all.reversed(),
                ReviewSort.UNREVIEWED_OLDEST_FIRST to pending + decisions,
                ReviewSort.REVIEWED_NEWEST_FIRST to decisions.reversed() + pending.reversed(),
            )
        for (sort in ReviewSort.entries) {
          for (offset in listOf(0, 40, 80)) {
            assertEquals(
                expected.getValue(sort).drop(offset).take(40),
                repo.listForReview(sort, 40, offset).map { it.id },
                "$sort / $offset",
            )
          }
        }
      }
}
