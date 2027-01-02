package io.oyasai.telemetry

import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.db.DictionaryCache
import io.oyasai.telemetry.db.TelemetryDatabase
import io.oyasai.telemetry.db.TelemetryWriter
import io.oyasai.telemetry.model.ActivityBits
import io.oyasai.telemetry.model.TelemetryRecord
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

@EnabledIfEnvironmentVariable(named = "OYASAI_TELEMETRY_TEST_DB_URL", matches = ".+")
class MariaDbIntegrationTest {
  @Test
  fun endToEndWritesAllTablesAndUpsertsCorrectly() {
    val url = System.getenv("OYASAI_TELEMETRY_TEST_DB_URL")
    val user = System.getenv("OYASAI_TELEMETRY_TEST_DB_USER") ?: "root"
    val pass = System.getenv("OYASAI_TELEMETRY_TEST_DB_PASSWORD") ?: ""
    val logger = Logger.getLogger("MariaDbIntegrationTest")

    val cfg =
        TelemetryConfig.fromEnv { key ->
              when (key) {
                "OYASAI_TELEMETRY_SERVER_ID" -> "main"
                "OYASAI_TELEMETRY_DB_URL" -> url
                "OYASAI_TELEMETRY_DB_USER" -> user
                "OYASAI_TELEMETRY_DB_PASSWORD" -> pass
                else -> null
              }
            }
            .copy(flushIntervalSeconds = 1L, shutdownDrainSeconds = 10L)

    TelemetryDatabase(cfg, logger).use { db ->
      assertTrue(db.connect(), "Expected MariaDB connection & DDL migration to succeed")
      val cache = DictionaryCache()
      val alice = UUID.randomUUID()
      val bob = UUID.randomUUID()
      val bedrock = UUID.fromString("00000000-0000-0000-0009-01f123456789")
      val sessionKey = UUID.randomUUID()
      val bedrockSessionKey = UUID.randomUUID()
      val assigned = CountDownLatch(1)
      var sessionId: Long? = null
      val now = System.currentTimeMillis()
      val tsMin = now / 60_000L
      val today = LocalDate.now()

      TelemetryWriter(cfg, db, cache, logger).use { writer ->
        writer.start()
        assertTrue(
            writer.offer(
                TelemetryRecord.PlayerJoin(
                    sessionKey = sessionKey,
                    serverId = "main",
                    uuid = alice,
                    mcid = "AliceTest",
                    isBedrock = false,
                    clientBrand = "fabric",
                    clientLocale = "ja_jp",
                    protocolVer = 770,
                    skinHash = "0123456789abcdef",
                    ipHash = "a".repeat(64),
                    joinedMs = now - 5_000L,
                    onSessionIdAssigned = {
                      sessionId = it
                      assigned.countDown()
                    },
                )
            )
        )
        assertTrue(
            writer.offer(
                TelemetryRecord.PlayerJoin(
                    sessionKey = bedrockSessionKey,
                    serverId = "main",
                    uuid = bedrock,
                    mcid = ".BedrockTest",
                    isBedrock = bedrock.mostSignificantBits == 0L,
                    clientBrand = "geyser",
                    clientLocale = "ja_jp",
                    protocolVer = 777,
                    skinHash = null,
                    ipHash = "b".repeat(64),
                    joinedMs = now - 2_000L,
                    onSessionIdAssigned = {},
                )
            )
        )
        assertTrue(
            writer.offer(
                TelemetryRecord.PresenceSample(
                    tsMin = tsMin,
                    serverId = "main",
                    uuid = alice,
                    worldName = "lifeworld",
                    x = 12,
                    y = 64,
                    z = -34,
                    yawBin = 4,
                    activityBits = ActivityBits.MOVE or ActivityBits.CHAT,
                    moveMeters = 10,
                    heldMaterial = "diamond_pickaxe",
                    lookTargetUuid = bob,
                )
            )
        )
        // Second sample in same minute tests ON DUPLICATE KEY UPDATE merge.
        assertTrue(
            writer.offer(
                TelemetryRecord.PresenceSample(
                    tsMin = tsMin,
                    serverId = "main",
                    uuid = alice,
                    worldName = "lifeworld",
                    x = 15,
                    y = 64,
                    z = -30,
                    yawBin = 5,
                    activityBits = ActivityBits.BLOCK,
                    moveMeters = 5,
                    heldMaterial = "stone",
                    lookTargetUuid = null,
                )
            )
        )
        assertTrue(
            writer.offer(
                TelemetryRecord.EventRecord(
                    tsMs = now,
                    serverId = "main",
                    worldName = "lifeworld",
                    x = 12,
                    y = 64,
                    z = -34,
                    actorUuid = alice,
                    actorMcid = "AliceTest",
                    targetUuid = bob,
                    targetMcid = "BobTest",
                    domain = "guide",
                    action = "annai_checkpoint",
                    entityKey = "village",
                    numVal = 1.0,
                    payloadJson = """{"step":1}""",
                )
            )
        )
        assertTrue(
            writer.offer(
                TelemetryRecord.PublicChatRecord(
                    tsMs = now,
                    serverId = "main",
                    worldName = "lifeworld",
                    x = 12,
                    z = -34,
                    channel = "global",
                    source = "mc",
                    playerUuid = alice,
                    playerMcid = "AliceTest",
                    discordId = null,
                    origLang = "ja_jp",
                    rawText = "konnichiwa",
                    finalText = "こんにちは",
                    loginElapsedMs = 3200,
                    onlineCount = 12,
                    nearbyUuids = listOf(bob),
                )
            )
        )
        assertTrue(
            writer.offer(
                TelemetryRecord.BlockRegionDelta(
                    dayJst = today,
                    serverId = "main",
                    uuid = alice,
                    worldName = "lifeworld",
                    regionX = 0,
                    regionZ = -1,
                    materialKey = "stone",
                    placedCnt = 7,
                    brokenCnt = 3,
                )
            )
        )
        assertTrue(
            writer.offer(
                TelemetryRecord.BlockRegionDelta(
                    dayJst = today,
                    serverId = "main",
                    uuid = alice,
                    worldName = "lifeworld",
                    regionX = 0,
                    regionZ = -1,
                    materialKey = "stone",
                    placedCnt = 5,
                    brokenCnt = 2,
                )
            )
        )
        assertTrue(
            writer.offer(
                TelemetryRecord.MilestoneRecord(
                    dayJst = today,
                    category = "event",
                    title = "Integration test milestone",
                    summary = "Verified against real MariaDB",
                    actorUuid = alice,
                )
            )
        )
        assertTrue(assigned.await(15, TimeUnit.SECONDS), "Session ID should be assigned")
        assertTrue(
            writer.offer(
                TelemetryRecord.SessionEnd(
                    sessionKey = sessionKey,
                    sessionId = sessionId,
                    uuid = alice,
                    leftMs = now,
                    disconnectReason = "disconnected",
                    avgPingMs = 25,
                    maxPingMs = 80,
                )
            )
        )
        writer.triggerFlushAsync()
      }

      db.useConnection { conn ->
        fun queryLong(sql: String): Long =
            conn.createStatement().use { s ->
              s.executeQuery(sql).use { rs ->
                assertTrue(rs.next(), "Expected row for: $sql")
                rs.getLong(1)
              }
            }

        assertNotNull(sessionId)
        assertEquals(3L, queryLong("SELECT COUNT(*) FROM t_players"))
        assertEquals(
            1L,
            queryLong(
                "SELECT COUNT(*) FROM t_players WHERE is_bedrock = 1 AND latest_mcid = '.BedrockTest'"
            ),
        )
        assertEquals(
            1L,
            queryLong(
                "SELECT COUNT(*) FROM t_sessions WHERE left_ms IS NOT NULL AND avg_ping_ms = 25 AND max_ping_ms = 80"
            ),
        )
        assertEquals(
            (ActivityBits.MOVE or ActivityBits.CHAT or ActivityBits.BLOCK).toLong(),
            queryLong("SELECT activity_bits FROM t_presence_samples WHERE ts_min = $tsMin"),
        )
        assertEquals(15L, queryLong("SELECT move_m FROM t_presence_samples WHERE ts_min = $tsMin"))
        assertEquals(
            1L,
            queryLong(
                "SELECT COUNT(*) FROM t_events WHERE domain='guide' AND target_pid IS NOT NULL"
            ),
        )
        assertEquals(
            1L,
            queryLong(
                "SELECT COUNT(*) FROM t_public_chat WHERE channel='global' AND nearby_pids IS NOT NULL"
            ),
        )
        assertEquals(
            12L,
            queryLong("SELECT placed_cnt FROM t_block_region_daily WHERE placed_cnt > 0"),
        )
        assertEquals(
            5L,
            queryLong("SELECT broken_cnt FROM t_block_region_daily WHERE broken_cnt > 0"),
        )
        assertEquals(1L, queryLong("SELECT COUNT(*) FROM t_server_milestones"))
        // Verify /analytics DB helpers
        cache.setOptOut(conn, alice, true)
        cache.setNicknames(conn, alice, listOf("ありす", "alice"))
        val profile = cache.loadProfile(conn, alice)
        assertNotNull(profile)
        assertTrue(profile.optOut)
        assertEquals(listOf("ありす", "alice"), profile.nicknames)
      }
    }
  }
}
