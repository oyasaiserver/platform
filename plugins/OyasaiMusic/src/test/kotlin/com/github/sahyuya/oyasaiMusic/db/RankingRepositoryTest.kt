package com.github.sahyuya.oyasaiMusic.db

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

class RankingRepositoryTest {
  @TempDir lateinit var directory: Path

  private val tables =
      mapOf(
          RankingMetric.VIEWS to ("view_history" to "timestamp"),
          RankingMetric.LIKES to ("song_likes" to "created_at"),
          RankingMetric.FAVORITES to ("favorites" to "created_at"),
      )

  @Test
  fun `fresh and upgraded databases keep the same rankings across restarts`() {
    val db = DatabaseManager(directory.resolve("music.db").toFile())
    val repository = RankingRepository(db)
    fun results() =
        tables.keys.associateWith { metric ->
          listOf(6L to 7L, 0L to 7L, null to null, 6L to null, null to 7L).map { (start, end) ->
            repository.topSongsInRange(metric, start, end)
          }
        }

    db.connect()
    try {
      checkIndexes(db)
      db.transaction { connection ->
        connection.createStatement().use { st ->
          // Recreate the schema before the ranking indexes, including existing history.
          for ((table, _) in tables.values) st.execute("DROP INDEX idx_${table}_song_time")
          for (id in 1..7) {
            st.execute(
                """INSERT INTO songs(id,author_uuid,title,created_at,bpm,record_material,file_name,
                      published,limited_publication,record_identity)
                   VALUES($id,zeroblob(16),'song $id',0,120,'MUSIC_DISC_13','$id.bin',
                      ${if(id==5) 0 else 1},${if(id==6) 1 else 0},'record $id')"""
            )
          }
          for ((table, time) in tables.values) {
            val history =
                listOf(
                    listOf(-1, 0, 5, 6, 7),
                    listOf(6, 6, 6),
                    listOf(5),
                    listOf(7),
                    List(8) { 6 },
                    List(9) { 6 },
                    List(10) { 6 },
                )
            history.forEachIndexed { index, times ->
              for (at in times) st.execute(
                  "INSERT INTO $table(user_uuid,song_id,$time) VALUES(randomblob(16),${index+1},$at)"
              )
            }
          }
          st.execute("DELETE FROM songs WHERE id=7")
        }
      }

      val before = results()
      for ((metric, ranges) in before) {
        val (day, week, total) = ranges
        assertEquals(originalTotal(db, tables.getValue(metric).first), total)
        assertEquals(listOf(2L to 3L, 1L to 1L), day.map { checkNotNull(it.song.id) to it.score })
        assertEquals(
            mapOf(1L to 3L, 2L to 3L, 3L to 1L),
            week.associate { checkNotNull(it.song.id) to it.score },
        )
        assertEquals(
            mapOf(1L to 5L, 2L to 3L, 3L to 1L, 4L to 1L),
            total.associate { checkNotNull(it.song.id) to it.score },
        )
      }
      repeat(2) {
        db.close()
        db.connect()
        checkIndexes(db)
        assertEquals(before, results())
      }
    } finally {
      db.close()
    }
  }

  // Original query, run against the original indexes before reopening the database.
  private fun originalTotal(db: DatabaseManager, table: String) = db.transaction { connection ->
    connection.createStatement().use { st ->
      st.executeQuery(
              """SELECT s.*, COUNT(t.song_id) AS score
             FROM $table t JOIN songs s ON s.id = t.song_id
             WHERE s.published = 1 AND s.limited_publication = 0
             GROUP BY s.id ORDER BY score DESC LIMIT 7"""
          )
          .use { rows ->
            buildList { while (rows.next()) add(SongRanking(rows.toSong(), rows.getLong("score"))) }
          }
    }
  }

  private fun checkIndexes(db: DatabaseManager) {
    db.transaction { connection ->
      connection.createStatement().use { st ->
        for ((table, time) in tables.values) {
          st.executeQuery("PRAGMA index_info(idx_${table}_song_time)").use { rows ->
            assertEquals(
                listOf("song_id", time),
                buildList { while (rows.next()) add(rows.getString("name")) },
            )
          }
        }
      }
    }
  }
}
