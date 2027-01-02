package io.oyasai.telemetry.db

import com.google.gson.Gson
import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.model.TelemetryRecord
import io.oyasai.telemetry.util.GeoMath
import java.sql.Connection
import java.sql.Date
import java.sql.Statement
import java.sql.Types
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Logger

/**
 * Bounded async queue + JDBC batch writer. Never blocks the server main thread; silently drops on
 * overflow or DB failure.
 */
class TelemetryWriter(
    private val config: TelemetryConfig,
    private val database: TelemetryDatabase,
    val cache: DictionaryCache,
    private val logger: Logger,
) : AutoCloseable {
  private val gson = Gson()
  private val queue = ArrayBlockingQueue<TelemetryRecord>(config.queueCapacity)
  private val activeSessionIds = ConcurrentHashMap<UUID, Long>()
  private val running = AtomicBoolean(false)
  private var scheduler: ScheduledExecutorService? = null

  val droppedCount = AtomicLong(0L)
  val writtenCount = AtomicLong(0L)
  val failedBatchCount = AtomicLong(0L)
  private val lastWarnMs = AtomicLong(0L)

  fun queueSize(): Int = queue.size

  fun start() {
    if (!database.isAvailable) return
    if (!running.compareAndSet(false, true)) return
    val exec = Executors.newSingleThreadScheduledExecutor { task ->
      Thread(task, "OyasaiTelemetry-Writer").apply { isDaemon = true }
    }
    scheduler = exec
    val interval = config.flushIntervalSeconds
    exec.scheduleWithFixedDelay(
        { flushOnce() },
        interval,
        interval,
        TimeUnit.SECONDS,
    )
  }

  /** Non-blocking enqueue safe for main thread. Returns false if dropped. */
  fun offer(record: TelemetryRecord): Boolean {
    if (!database.isAvailable) return false
    val ok = queue.offer(record)
    if (!ok) {
      val dropped = droppedCount.incrementAndGet()
      warnThrottled(
          "OyasaiTelemetry queue full; silently dropped records (total dropped=$dropped)."
      )
    }
    return ok
  }

  fun triggerFlushAsync() {
    val exec = scheduler ?: return
    if (!exec.isShutdown) {
      exec.execute { flushOnce() }
    }
  }

  private fun flushOnce() {
    if (!database.isAvailable || queue.isEmpty()) return
    val batch = ArrayList<TelemetryRecord>(config.batchSize)
    queue.drainTo(batch, config.batchSize)
    while (batch.isNotEmpty()) {
      try {
        database.useConnection { conn ->
          val prevAuto = conn.autoCommit
          conn.autoCommit = false
          try {
            writeBatch(conn, batch)
            conn.commit()
            writtenCount.addAndGet(batch.size.toLong())
          } catch (ex: Throwable) {
            try {
              conn.rollback()
            } catch (_: Throwable) {}
            throw ex
          } finally {
            conn.autoCommit = prevAuto
          }
        }
      } catch (ex: Throwable) {
        failedBatchCount.incrementAndGet()
        droppedCount.addAndGet(batch.size.toLong())
        warnThrottled("OyasaiTelemetry batch write failed (dropped ${batch.size}): ${ex.message}")
        return
      }
      batch.clear()
      if (!queue.isEmpty()) {
        queue.drainTo(batch, config.batchSize)
      }
    }
  }

  private fun writeBatch(conn: Connection, records: List<TelemetryRecord>) {
    val joins = ArrayList<TelemetryRecord.PlayerJoin>()
    val ends = ArrayList<TelemetryRecord.SessionEnd>()
    val presences = ArrayList<TelemetryRecord.PresenceSample>()
    val events = ArrayList<TelemetryRecord.EventRecord>()
    val chats = ArrayList<TelemetryRecord.PublicChatRecord>()
    val blocks = ArrayList<TelemetryRecord.BlockRegionDelta>()
    val milestones = ArrayList<TelemetryRecord.MilestoneRecord>()

    for (rec in records) {
      when (rec) {
        is TelemetryRecord.PlayerJoin -> joins.add(rec)
        is TelemetryRecord.SessionEnd -> ends.add(rec)
        is TelemetryRecord.PresenceSample -> presences.add(rec)
        is TelemetryRecord.EventRecord -> events.add(rec)
        is TelemetryRecord.PublicChatRecord -> chats.add(rec)
        is TelemetryRecord.BlockRegionDelta -> blocks.add(rec)
        is TelemetryRecord.MilestoneRecord -> milestones.add(rec)
      }
    }

    if (joins.isNotEmpty()) writeJoins(conn, joins)
    if (ends.isNotEmpty()) writeSessionEnds(conn, ends)
    if (presences.isNotEmpty()) writePresences(conn, presences)
    if (events.isNotEmpty()) writeEvents(conn, events)
    if (chats.isNotEmpty()) writeChats(conn, chats)
    if (blocks.isNotEmpty()) writeBlocks(conn, blocks)
    if (milestones.isNotEmpty()) writeMilestones(conn, milestones)
  }

  private fun writeJoins(conn: Connection, joins: List<TelemetryRecord.PlayerJoin>) {
    val sql =
        """
        INSERT INTO t_sessions
          (server_id, player_id, mcid_at_join, client_brand, client_locale, protocol_ver, skin_hash, ip_hash, joined_ms)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """
            .trimIndent()
    conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
      for (j in joins) {
        val pid =
            cache.resolveOrCreatePlayer(
                conn = conn,
                uuid = j.uuid,
                mcid = j.mcid,
                isBedrock = j.isBedrock,
                observedMs = j.joinedMs,
                updateSeen = true,
            )
        stmt.setString(1, j.serverId.take(24))
        stmt.setLong(2, pid)
        stmt.setString(3, j.mcid.take(32))
        setNullableString(stmt, 4, j.clientBrand?.take(64))
        setNullableString(stmt, 5, j.clientLocale?.take(16))
        if (j.protocolVer == null) stmt.setNull(6, Types.INTEGER) else stmt.setInt(6, j.protocolVer)
        setNullableString(stmt, 7, j.skinHash?.take(16))
        setNullableString(stmt, 8, j.ipHash?.take(64))
        stmt.setLong(9, j.joinedMs)
        stmt.executeUpdate()
        stmt.generatedKeys.use { keys ->
          if (keys.next()) {
            val sessionId = keys.getLong(1)
            activeSessionIds[j.sessionKey] = sessionId
            j.onSessionIdAssigned(sessionId)
          }
        }
      }
    }
  }

  private fun writeSessionEnds(conn: Connection, ends: List<TelemetryRecord.SessionEnd>) {
    val sql =
        """
        UPDATE t_sessions
        SET left_ms = ?, disconnect_rsn = ?, avg_ping_ms = ?, max_ping_ms = ?
        WHERE session_id = ?
        """
            .trimIndent()
    conn.prepareStatement(sql).use { stmt ->
      for (e in ends) {
        val sessionId = e.sessionId ?: activeSessionIds.remove(e.sessionKey) ?: continue
        activeSessionIds.remove(e.sessionKey)
        stmt.setLong(1, e.leftMs)
        setNullableString(stmt, 2, e.disconnectReason?.take(32))
        if (e.avgPingMs == null) stmt.setNull(3, Types.INTEGER)
        else stmt.setInt(3, GeoMath.clampUnsignedSmallInt(e.avgPingMs))
        if (e.maxPingMs == null) stmt.setNull(4, Types.INTEGER)
        else stmt.setInt(4, e.maxPingMs.coerceAtLeast(0))
        stmt.setLong(5, sessionId)
        stmt.addBatch()
      }
      stmt.executeBatch()
    }
    conn
        .prepareStatement(
            "UPDATE t_players SET last_seen_ms = GREATEST(last_seen_ms, ?) WHERE uuid = ?"
        )
        .use { stmt ->
          for (e in ends) {
            stmt.setLong(1, e.leftMs)
            stmt.setString(2, e.uuid.toString())
            stmt.addBatch()
          }
          stmt.executeBatch()
        }
  }

  private fun writePresences(conn: Connection, presences: List<TelemetryRecord.PresenceSample>) {
    val sql =
        """
        INSERT INTO t_presence_samples
          (ts_min, player_id, world_id, x, y, z, yaw_bin, activity_bits, move_m, held_mat_id, look_target_pid)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON DUPLICATE KEY UPDATE
          activity_bits = activity_bits | VALUES(activity_bits),
          move_m = LEAST(65535, move_m + VALUES(move_m)),
          look_target_pid = COALESCE(VALUES(look_target_pid), look_target_pid)
        """
            .trimIndent()
    conn.prepareStatement(sql).use { stmt ->
      for (p in presences) {
        val pid = cache.resolveOrCreatePlayer(conn, p.uuid, null, observedMs = p.tsMin * 60_000L)
        val wid = cache.resolveWorldId(conn, p.serverId, p.worldName)
        val heldId = p.heldMaterial?.let { cache.resolveMaterialId(conn, it) }
        val lookPid = p.lookTargetUuid?.let { cache.resolveOrCreatePlayer(conn, it, null) }
        stmt.setLong(1, p.tsMin)
        stmt.setLong(2, pid)
        stmt.setInt(3, wid)
        stmt.setInt(4, GeoMath.clampMediumInt(p.x))
        stmt.setInt(5, GeoMath.clampSmallInt(p.y))
        stmt.setInt(6, GeoMath.clampMediumInt(p.z))
        stmt.setInt(7, p.yawBin and 0x0F)
        stmt.setInt(8, GeoMath.clampUnsignedSmallInt(p.activityBits))
        stmt.setInt(9, GeoMath.clampUnsignedSmallInt(p.moveMeters))
        if (heldId == null) stmt.setNull(10, Types.SMALLINT) else stmt.setInt(10, heldId)
        if (lookPid == null) stmt.setNull(11, Types.INTEGER) else stmt.setLong(11, lookPid)
        stmt.addBatch()
      }
      stmt.executeBatch()
    }
  }

  private fun writeEvents(conn: Connection, events: List<TelemetryRecord.EventRecord>) {
    val sql =
        """
        INSERT INTO t_events
          (ts_ms, world_id, x, y, z, actor_pid, target_pid, domain, action, entity_key, num_val, payload_json, is_debug)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """
            .trimIndent()
    conn.prepareStatement(sql).use { stmt ->
      for (ev in events) {
        val wid = ev.worldName?.let { cache.resolveWorldId(conn, ev.serverId, it) }
        val actorPid =
            ev.actorUuid?.let {
              cache.resolveOrCreatePlayer(conn, it, ev.actorMcid, observedMs = ev.tsMs)
            } ?: 0L
        val targetPid =
            ev.targetUuid?.let {
              cache.resolveOrCreatePlayer(conn, it, ev.targetMcid, observedMs = ev.tsMs)
            }
        stmt.setLong(1, ev.tsMs)
        if (wid == null) stmt.setNull(2, Types.SMALLINT) else stmt.setInt(2, wid)
        if (ev.x == null) stmt.setNull(3, Types.INTEGER)
        else stmt.setInt(3, GeoMath.clampMediumInt(ev.x))
        if (ev.y == null) stmt.setNull(4, Types.SMALLINT)
        else stmt.setInt(4, GeoMath.clampSmallInt(ev.y))
        if (ev.z == null) stmt.setNull(5, Types.INTEGER)
        else stmt.setInt(5, GeoMath.clampMediumInt(ev.z))
        stmt.setLong(6, actorPid)
        if (targetPid == null) stmt.setNull(7, Types.INTEGER) else stmt.setLong(7, targetPid)
        stmt.setString(8, ev.domain.take(24))
        stmt.setString(9, ev.action.take(32))
        setNullableString(stmt, 10, ev.entityKey?.take(64))
        if (ev.numVal == null || !ev.numVal.isFinite()) stmt.setNull(11, Types.DOUBLE)
        else stmt.setDouble(11, ev.numVal)
        setNullableString(stmt, 12, ev.payloadJson)
        stmt.setInt(13, if (ev.isDebug) 1 else 0)
        stmt.addBatch()
      }
      stmt.executeBatch()
    }
  }

  private fun writeChats(conn: Connection, chats: List<TelemetryRecord.PublicChatRecord>) {
    val sql =
        """
        INSERT INTO t_public_chat
          (ts_ms, world_id, x, z, channel, source, player_id, discord_id, orig_lang, raw_text, final_text, login_elapsed_ms, online_cnt, nearby_pids)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """
            .trimIndent()
    conn.prepareStatement(sql).use { stmt ->
      for (c in chats) {
        val wid = c.worldName?.let { cache.resolveWorldId(conn, c.serverId, it) }
        val pid =
            c.playerUuid?.let {
              cache.resolveOrCreatePlayer(conn, it, c.playerMcid, observedMs = c.tsMs)
            }
        val nearbyPidsJson =
            if (c.nearbyUuids.isEmpty()) null
            else
                gson.toJson(
                    c.nearbyUuids.map {
                      cache.resolveOrCreatePlayer(conn, it, null, observedMs = c.tsMs)
                    }
                )
        stmt.setLong(1, c.tsMs)
        if (wid == null) stmt.setNull(2, Types.SMALLINT) else stmt.setInt(2, wid)
        if (c.x == null) stmt.setNull(3, Types.INTEGER)
        else stmt.setInt(3, GeoMath.clampMediumInt(c.x))
        if (c.z == null) stmt.setNull(4, Types.INTEGER)
        else stmt.setInt(4, GeoMath.clampMediumInt(c.z))
        stmt.setString(5, c.channel.take(24))
        stmt.setString(6, c.source.take(16))
        if (pid == null) stmt.setNull(7, Types.INTEGER) else stmt.setLong(7, pid)
        setNullableString(stmt, 8, c.discordId?.take(32))
        setNullableString(stmt, 9, c.origLang?.take(12))
        setNullableString(stmt, 10, c.rawText)
        stmt.setString(11, c.finalText)
        if (c.loginElapsedMs == null) stmt.setNull(12, Types.INTEGER)
        else stmt.setInt(12, c.loginElapsedMs.coerceAtLeast(0))
        if (c.onlineCount == null) stmt.setNull(13, Types.SMALLINT)
        else stmt.setInt(13, GeoMath.clampUnsignedSmallInt(c.onlineCount))
        setNullableString(stmt, 14, nearbyPidsJson)
        stmt.addBatch()
      }
      stmt.executeBatch()
    }
  }

  private fun writeBlocks(conn: Connection, blocks: List<TelemetryRecord.BlockRegionDelta>) {
    val sql =
        """
        INSERT INTO t_block_region_daily
          (day_jst, player_id, world_id, region_x, region_z, mat_id, placed_cnt, broken_cnt)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        ON DUPLICATE KEY UPDATE
          placed_cnt = placed_cnt + VALUES(placed_cnt),
          broken_cnt = broken_cnt + VALUES(broken_cnt)
        """
            .trimIndent()
    conn.prepareStatement(sql).use { stmt ->
      for (b in blocks) {
        val pid = cache.resolveOrCreatePlayer(conn, b.uuid, null)
        val wid = cache.resolveWorldId(conn, b.serverId, b.worldName)
        val matId = cache.resolveMaterialId(conn, b.materialKey)
        stmt.setDate(1, Date.valueOf(b.dayJst))
        stmt.setLong(2, pid)
        stmt.setInt(3, wid)
        stmt.setInt(4, GeoMath.clampSmallInt(b.regionX))
        stmt.setInt(5, GeoMath.clampSmallInt(b.regionZ))
        stmt.setInt(6, matId)
        stmt.setInt(7, b.placedCnt.coerceAtLeast(0))
        stmt.setInt(8, b.brokenCnt.coerceAtLeast(0))
        stmt.addBatch()
      }
      stmt.executeBatch()
    }
  }

  private fun writeMilestones(conn: Connection, milestones: List<TelemetryRecord.MilestoneRecord>) {
    val sql =
        """
        INSERT INTO t_server_milestones (day_jst, category, title, summary, actor_pid)
        VALUES (?, ?, ?, ?, ?)
        """
            .trimIndent()
    conn.prepareStatement(sql).use { stmt ->
      for (m in milestones) {
        val actorPid = m.actorUuid?.let { cache.resolveOrCreatePlayer(conn, it, null) }
        stmt.setDate(1, Date.valueOf(m.dayJst))
        stmt.setString(2, m.category.take(24))
        stmt.setString(3, m.title.take(128))
        setNullableString(stmt, 4, m.summary)
        if (actorPid == null) stmt.setNull(5, Types.INTEGER) else stmt.setLong(5, actorPid)
        stmt.addBatch()
      }
      stmt.executeBatch()
    }
  }

  private fun setNullableString(stmt: java.sql.PreparedStatement, index: Int, value: String?) {
    if (value == null) stmt.setNull(index, Types.VARCHAR) else stmt.setString(index, value)
  }

  private fun warnThrottled(message: String) {
    val now = System.currentTimeMillis()
    val prev = lastWarnMs.get()
    if (now - prev >= 60_000L && lastWarnMs.compareAndSet(prev, now)) {
      logger.warning(message)
    }
  }

  override fun close() {
    running.set(false)
    val exec = scheduler
    scheduler = null
    if (exec != null) {
      exec.execute { flushOnce() }
      exec.shutdown()
      try {
        exec.awaitTermination(config.shutdownDrainSeconds, TimeUnit.SECONDS)
      } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
      }
    }
  }
}
