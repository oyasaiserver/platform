package io.oyasai.telemetry.db

import com.google.gson.Gson
import java.sql.Connection
import java.sql.Statement
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class PlayerProfileRow(
    val playerId: Long,
    val uuid: UUID,
    val latestMcid: String,
    val optOut: Boolean,
    val mainPlayerId: Long?,
    val nicknames: List<String>,
)

/**
 * Thread-safe dictionary & player cache. DB lookups happen strictly on worker threads; main thread
 * reads only cached snapshots.
 */
class DictionaryCache {
  private val gson = Gson()
  private val worldIds = ConcurrentHashMap<String, Int>()
  private val materialIds = ConcurrentHashMap<String, Int>()
  private val playerIds = ConcurrentHashMap<UUID, Long>()
  private val optOutCache = ConcurrentHashMap<UUID, Boolean>()

  fun worldCacheSize(): Int = worldIds.size

  fun materialCacheSize(): Int = materialIds.size

  fun playerCacheSize(): Int = playerIds.size

  fun isOptOutCached(uuid: UUID): Boolean = optOutCache[uuid] ?: false

  fun cachedPlayerId(uuid: UUID): Long? = playerIds[uuid]

  fun resolveWorldId(conn: Connection, serverId: String, worldName: String): Int {
    val cleanServer = serverId.take(24)
    val cleanWorld = worldName.take(64)
    val cacheKey = "$cleanServer|$cleanWorld"
    worldIds[cacheKey]?.let {
      return it
    }

    conn
        .prepareStatement("INSERT IGNORE INTO t_dict_worlds (server_id, world_name) VALUES (?, ?)")
        .use { stmt ->
          stmt.setString(1, cleanServer)
          stmt.setString(2, cleanWorld)
          stmt.executeUpdate()
        }
    val id =
        conn
            .prepareStatement(
                "SELECT world_id FROM t_dict_worlds WHERE server_id = ? AND world_name = ?"
            )
            .use { stmt ->
              stmt.setString(1, cleanServer)
              stmt.setString(2, cleanWorld)
              stmt.executeQuery().use { rs ->
                if (rs.next()) rs.getInt(1) else error("Failed to resolve world_id for $cacheKey")
              }
            }
    worldIds[cacheKey] = id
    return id
  }

  fun resolveMaterialId(conn: Connection, matKey: String): Int {
    val cleanKey = matKey.lowercase().take(64)
    materialIds[cleanKey]?.let {
      return it
    }

    conn.prepareStatement("INSERT IGNORE INTO t_dict_materials (mat_key) VALUES (?)").use { stmt ->
      stmt.setString(1, cleanKey)
      stmt.executeUpdate()
    }
    val id =
        conn.prepareStatement("SELECT mat_id FROM t_dict_materials WHERE mat_key = ?").use { stmt ->
          stmt.setString(1, cleanKey)
          stmt.executeQuery().use { rs ->
            if (rs.next()) rs.getInt(1) else error("Failed to resolve mat_id for $cleanKey")
          }
        }
    materialIds[cleanKey] = id
    return id
  }

  fun resolveOrCreatePlayer(
      conn: Connection,
      uuid: UUID,
      mcid: String?,
      isBedrock: Boolean = false,
      observedMs: Long = System.currentTimeMillis(),
      updateSeen: Boolean = false,
  ): Long {
    val existingId = playerIds[uuid]
    if (existingId != null && !updateSeen) {
      return existingId
    }

    val safeMcid = (mcid?.takeIf { it.isNotBlank() } ?: uuid.toString().substring(0, 8)).take(32)
    val uuidStr = uuid.toString()

    // Check current state to track MCID history changes accurately.
    var prevId: Long? = null
    var prevMcid: String? = null
    var prevOptOut = false
    conn
        .prepareStatement("SELECT player_id, latest_mcid, opt_out FROM t_players WHERE uuid = ?")
        .use { stmt ->
          stmt.setString(1, uuidStr)
          stmt.executeQuery().use { rs ->
            if (rs.next()) {
              prevId = rs.getLong(1)
              prevMcid = rs.getString(2)
              prevOptOut = rs.getInt(3) != 0
            }
          }
        }

    val pid =
        if (prevId != null) {
          if (updateSeen || (mcid != null && mcid.isNotBlank() && prevMcid != safeMcid)) {
            conn
                .prepareStatement(
                    "UPDATE t_players SET latest_mcid = ?, is_bedrock = IF(?, 1, is_bedrock), last_seen_ms = GREATEST(last_seen_ms, ?) WHERE player_id = ?"
                )
                .use { stmt ->
                  stmt.setString(1, safeMcid)
                  stmt.setBoolean(2, isBedrock)
                  stmt.setLong(3, observedMs)
                  stmt.setLong(4, prevId!!)
                  stmt.executeUpdate()
                }
            if (prevMcid != safeMcid) {
              recordMcidHistory(conn, prevId!!, safeMcid, observedMs)
            }
          }
          prevId!!
        } else {
          conn
              .prepareStatement(
                  """
                  INSERT INTO t_players (uuid, latest_mcid, is_bedrock, first_seen_ms, last_seen_ms)
                  VALUES (?, ?, ?, ?, ?)
                  ON DUPLICATE KEY UPDATE
                    latest_mcid = VALUES(latest_mcid),
                    last_seen_ms = GREATEST(last_seen_ms, VALUES(last_seen_ms))
                  """
                      .trimIndent(),
                  Statement.RETURN_GENERATED_KEYS,
              )
              .use { stmt ->
                stmt.setString(1, uuidStr)
                stmt.setString(2, safeMcid)
                stmt.setInt(3, if (isBedrock) 1 else 0)
                stmt.setLong(4, observedMs)
                stmt.setLong(5, observedMs)
                stmt.executeUpdate()
                stmt.generatedKeys.use { keys ->
                  if (keys.next()) keys.getLong(1) else lookupPlayerId(conn, uuidStr)
                }
              }
              .also { newId -> recordMcidHistory(conn, newId, safeMcid, observedMs) }
        }

    playerIds[uuid] = pid
    optOutCache[uuid] = prevOptOut
    return pid
  }

  private fun lookupPlayerId(conn: Connection, uuidStr: String): Long =
      conn.prepareStatement("SELECT player_id FROM t_players WHERE uuid = ?").use { stmt ->
        stmt.setString(1, uuidStr)
        stmt.executeQuery().use { rs ->
          if (rs.next()) rs.getLong(1) else error("Failed to lookup player_id for $uuidStr")
        }
      }

  private fun recordMcidHistory(conn: Connection, playerId: Long, mcid: String, observedMs: Long) {
    conn
        .prepareStatement(
            "INSERT INTO t_mcid_history (player_id, mcid, observed_ms) VALUES (?, ?, ?)"
        )
        .use { stmt ->
          stmt.setLong(1, playerId)
          stmt.setString(2, mcid.take(32))
          stmt.setLong(3, observedMs)
          stmt.executeUpdate()
        }
  }

  fun findPlayerIdByMcid(conn: Connection, mcid: String): Long? =
      conn
          .prepareStatement(
              "SELECT player_id FROM t_players WHERE LOWER(latest_mcid) = LOWER(?) ORDER BY last_seen_ms DESC LIMIT 1"
          )
          .use { stmt ->
            stmt.setString(1, mcid.trim())
            stmt.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else null }
          }

  fun loadProfile(conn: Connection, uuid: UUID): PlayerProfileRow? =
      conn
          .prepareStatement(
              "SELECT player_id, latest_mcid, opt_out, main_player_id, nicknames_json FROM t_players WHERE uuid = ?"
          )
          .use { stmt ->
            stmt.setString(1, uuid.toString())
            stmt.executeQuery().use { rs ->
              if (!rs.next()) return null
              val rawMain = rs.getLong(4)
              val mainPid = if (rs.wasNull()) null else rawMain
              val nicks = parseNicknames(rs.getString(5))
              val optOut = rs.getInt(3) != 0
              val pid = rs.getLong(1)
              playerIds[uuid] = pid
              optOutCache[uuid] = optOut
              PlayerProfileRow(pid, uuid, rs.getString(2), optOut, mainPid, nicks)
            }
          }

  fun setOptOut(conn: Connection, uuid: UUID, optOut: Boolean) {
    conn.prepareStatement("UPDATE t_players SET opt_out = ? WHERE uuid = ?").use { stmt ->
      stmt.setInt(1, if (optOut) 1 else 0)
      stmt.setString(2, uuid.toString())
      stmt.executeUpdate()
    }
    optOutCache[uuid] = optOut
  }

  fun setMainPlayerId(conn: Connection, uuid: UUID, mainPlayerId: Long?) {
    conn.prepareStatement("UPDATE t_players SET main_player_id = ? WHERE uuid = ?").use { stmt ->
      if (mainPlayerId == null) stmt.setNull(1, java.sql.Types.INTEGER)
      else stmt.setLong(1, mainPlayerId)
      stmt.setString(2, uuid.toString())
      stmt.executeUpdate()
    }
  }

  fun setNicknames(conn: Connection, uuid: UUID, nicknames: List<String>) {
    val json = if (nicknames.isEmpty()) null else gson.toJson(nicknames)
    conn.prepareStatement("UPDATE t_players SET nicknames_json = ? WHERE uuid = ?").use { stmt ->
      if (json == null) stmt.setNull(1, java.sql.Types.VARCHAR) else stmt.setString(1, json)
      stmt.setString(2, uuid.toString())
      stmt.executeUpdate()
    }
  }

  fun parseNicknames(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
      val arr = gson.fromJson(raw, Array<String>::class.java) ?: return emptyList()
      arr.toList()
    } catch (_: Throwable) {
      emptyList()
    }
  }
}
