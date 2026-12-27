package com.github.sahyuya.oyasaiMusic.db

import com.github.sahyuya.oyasaiMusic.model.Playlist
import com.github.sahyuya.oyasaiMusic.model.Song
import com.github.sahyuya.oyasaiMusic.util.UuidUtil
import java.sql.ResultSet
import java.sql.Statement
import java.util.UUID

/**
 * playlists / playlist_songs テーブルへのアクセスを担当するリポジトリ（GUIフェーズで追加）。
 * UI/UX設計書「④緑色ブロック(お気に入り＆プレイリスト)」、テーブル定義は [DatabaseManager] のコメント参照（元のデータ設計書には favorites テーブルのみが
 * 定義されており、複数プレイリストを表現するテーブルが無かったため追加）。
 *
 * 「お気に入り」自体はこのテーブルを使わず [SocialRepository] の favorites テーブルで管理する
 * （既存設計を尊重）。GUI側では「お気に入り」を特別な擬似プレイリストとして プレイリスト一覧の先頭に固定表示する。
 */
class PlaylistRepository(private val db: DatabaseManager) {

  companion object {
    const val MAX_PLAYLISTS = 5 * 40 - 2
  }

  fun create(ownerUuid: UUID, name: String): Long? = db.transaction { conn ->
    conn
        .prepareStatement(
            "INSERT INTO playlists (owner_uuid, name, created_at) SELECT ?, ?, ? " +
                "WHERE (SELECT COUNT(*) FROM playlists WHERE owner_uuid = ?) < ?",
            Statement.RETURN_GENERATED_KEYS,
        )
        .use { ps ->
          ps.setBytes(1, UuidUtil.toBytes(ownerUuid))
          ps.setString(2, name)
          ps.setLong(3, System.currentTimeMillis() / 1000)
          ps.setBytes(4, UuidUtil.toBytes(ownerUuid))
          ps.setInt(5, MAX_PLAYLISTS)
          if (ps.executeUpdate() == 0) return@transaction null
          ps.generatedKeys.use { keys ->
            if (keys.next()) keys.getLong(1) else error("プレイリストIDの採番に失敗しました")
          }
        }
  }

  fun rename(id: Long, newName: String) = db.transaction { conn ->
    conn.prepareStatement("UPDATE playlists SET name = ? WHERE id = ?").use { ps ->
      ps.setString(1, newName)
      ps.setLong(2, id)
      ps.executeUpdate()
    }
  }

  fun delete(id: Long) = db.transaction { conn ->
    conn.prepareStatement("DELETE FROM playlists WHERE id = ?").use { ps ->
      ps.setLong(1, id)
      ps.executeUpdate()
    }
  }

  fun listByOwner(ownerUuid: UUID): List<Playlist> = db.transaction { conn ->
    conn
        .prepareStatement(
            "SELECT p.*, (SELECT COUNT(*) FROM playlist_songs ps WHERE ps.playlist_id = p.id) AS song_count " +
                "FROM playlists p WHERE p.owner_uuid = ? ORDER BY p.created_at ASC, p.id ASC"
        )
        .use { ps ->
          ps.setBytes(1, UuidUtil.toBytes(ownerUuid))
          ps.executeQuery().use { rs ->
            val list = mutableListOf<Playlist>()
            while (rs.next()) list += rs.toPlaylist()
            list
          }
        }
  }

  enum class AddSongResult {
    ADDED,
    ALREADY_ADDED,
    STALE_TARGET,
  }

  fun addSong(playlistId: Long, owner: UUID, songId: Long, identity: String): AddSongResult =
      db.transaction { conn ->
        val valid =
            conn
                .prepareStatement(
                    "SELECT 1 FROM playlists p JOIN songs s ON s.id = ? AND s.record_identity = ? " +
                        "WHERE p.id = ? AND p.owner_uuid = ?"
                )
                .use { ps ->
                  ps.setLong(1, songId)
                  ps.setString(2, identity)
                  ps.setLong(3, playlistId)
                  ps.setBytes(4, UuidUtil.toBytes(owner))
                  ps.executeQuery().use { it.next() }
                }
        if (!valid) return@transaction AddSongResult.STALE_TARGET
        val nextPosition =
            conn
                .prepareStatement(
                    "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_songs WHERE playlist_id = ?"
                )
                .use { ps ->
                  ps.setLong(1, playlistId)
                  ps.executeQuery().use { rs ->
                    rs.next()
                    rs.getInt(1)
                  }
                }
        conn
            .prepareStatement(
                "INSERT INTO playlist_songs (playlist_id, song_id, position, added_at) VALUES (?, ?, ?, ?) " +
                    "ON CONFLICT(playlist_id, song_id) DO NOTHING"
            )
            .use { ps ->
              ps.setLong(1, playlistId)
              ps.setLong(2, songId)
              ps.setInt(3, nextPosition)
              ps.setLong(4, System.currentTimeMillis() / 1000)
              if (ps.executeUpdate() > 0) AddSongResult.ADDED else AddSongResult.ALREADY_ADDED
            }
      }

  fun removeSong(playlistId: Long, songId: Long) = db.transaction { conn ->
    conn.prepareStatement("DELETE FROM playlist_songs WHERE playlist_id = ? AND song_id = ?").use {
        ps ->
      ps.setLong(1, playlistId)
      ps.setLong(2, songId)
      ps.executeUpdate()
    }
  }

  /** 画面に表示された曲の保存位置だけを使う。空き枠への移動先は最後の表示曲の位置。 */
  fun reorderVisibleSongs(
      playlistId: Long,
      visible: List<Song>,
      moving: Song,
      target: Song?,
  ): Boolean = db.transaction { conn ->
    fun indexOf(song: Song) = visible.indexOfFirst {
      it.id == song.id && it.recordIdentity == song.recordIdentity
    }
    val from = indexOf(moving)
    val to = if (target == null) visible.lastIndex else indexOf(target)
    if (from < 0 || to < 0 || from == to) return@transaction false

    // 削除や ID の再利用、別の並び替えがあれば、古い画面からは一切書き込まない。
    val ids = visible.mapTo(mutableSetOf()) { it.id }
    val positions = mutableListOf<Int>()
    conn
        .prepareStatement(
            "SELECT ps.song_id, ps.position, s.record_identity FROM playlist_songs ps " +
                "JOIN songs s ON s.id = ps.song_id WHERE ps.playlist_id = ? ORDER BY ps.position"
        )
        .use { ps ->
          ps.setLong(1, playlistId)
          ps.executeQuery().use { rs ->
            while (rs.next()) {
              val id = rs.getLong("song_id")
              if (id !in ids) continue
              val expected = visible[positions.size]
              if (id != expected.id || rs.getString("record_identity") != expected.recordIdentity)
                  return@transaction false
              positions += rs.getInt("position")
            }
          }
        }
    if (positions.size != visible.size) return@transaction false

    val ordered = visible.toMutableList()
    ordered.add(to, ordered.removeAt(from))
    conn
        .prepareStatement(
            "UPDATE playlist_songs SET position = ? WHERE playlist_id = ? AND song_id = ?"
        )
        .use { ps ->
          ps.setLong(2, playlistId)
          for (index in minOf(from, to)..maxOf(from, to)) {
            ps.setInt(1, positions[index])
            ps.setLong(3, requireNotNull(ordered[index].id))
            ps.executeUpdate()
          }
        }
    true
  }

  fun listSongs(playlistId: Long): List<Song> = db.transaction { conn ->
    conn
        .prepareStatement(
            "SELECT s.* FROM playlist_songs ps JOIN songs s ON s.id = ps.song_id " +
                "WHERE ps.playlist_id = ? ORDER BY ps.position ASC"
        )
        .use { ps ->
          ps.setLong(1, playlistId)
          ps.executeQuery().use { rs ->
            val list = mutableListOf<Song>()
            while (rs.next()) list += rs.toSong()
            list
          }
        }
  }

  private fun ResultSet.toPlaylist(): Playlist =
      Playlist(
          id = getLong("id"),
          ownerUuid = UuidUtil.fromBytes(getBytes("owner_uuid")),
          name = getString("name"),
          createdAt = getLong("created_at"),
          songCount = getLong("song_count"),
      )
}
