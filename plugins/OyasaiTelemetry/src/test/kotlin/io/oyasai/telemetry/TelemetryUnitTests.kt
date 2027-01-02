package io.oyasai.telemetry

import io.oyasai.telemetry.db.DictionaryCache
import io.oyasai.telemetry.db.TelemetryDatabase
import io.oyasai.telemetry.model.ActivityBits
import io.oyasai.telemetry.util.GeoMath
import io.oyasai.telemetry.util.Hashing
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TelemetryUnitTests {
  @Test
  fun hashIpRequiresSalt() {
    assertNull(Hashing.hashIp("127.0.0.1", ""))
    assertNull(Hashing.hashIp("127.0.0.1", "   "))
    assertNull(Hashing.hashIp(null, "salt"))
    val h1 = Hashing.hashIp("127.0.0.1", "salt-a")
    val h2 = Hashing.hashIp("127.0.0.1", "salt-b")
    assertNotNull(h1)
    assertEquals(64, h1.length)
    assertNotEquals(h1, h2)
  }

  @Test
  fun skinHashIs16HexChars() {
    val h = Hashing.hashSkinUrl("https://textures.minecraft.net/texture/abc123")
    assertNotNull(h)
    assertEquals(16, h.length)
    assertNull(Hashing.hashSkinUrl(null))
  }

  @Test
  fun geoMathHelpers() {
    assertEquals(0, GeoMath.yawBin(0f))
    assertEquals(0, GeoMath.yawBin(360f))
    assertEquals(8, GeoMath.yawBin(180f))
    assertEquals(15, GeoMath.yawBin(-1f))
    assertEquals(0, GeoMath.regionCoord(0))
    assertEquals(0, GeoMath.regionCoord(255))
    assertEquals(1, GeoMath.regionCoord(256))
    assertEquals(-1, GeoMath.regionCoord(-1))
    assertEquals(-1, GeoMath.regionCoord(-256))
    assertEquals(-2, GeoMath.regionCoord(-257))
    assertTrue(GeoMath.angleDiffDeg(359f, 1f) < 2.1f)
    assertTrue(GeoMath.vectorAngleDeg(1.0, 0.0, 0.0, 1.0, 0.0, 0.0) < 0.01)
    assertTrue(GeoMath.vectorAngleDeg(1.0, 0.0, 0.0, 0.0, 1.0, 0.0) in 89.9..90.1)
  }

  @Test
  fun pickModeSelectsMostFrequent() {
    val a = UUID.fromString("00000000-0000-0000-0000-000000000001")
    val b = UUID.fromString("00000000-0000-0000-0000-000000000002")
    assertNull(GeoMath.pickMode(emptyMap()))
    assertEquals(b, GeoMath.pickMode(mapOf(a to 2, b to 5)))
  }

  @Test
  fun activityBitsAreDistinctPowersOfTwo() {
    val bits =
        listOf(
            ActivityBits.MOVE,
            ActivityBits.LOOK,
            ActivityBits.FLY,
            ActivityBits.BLOCK,
            ActivityBits.TOOL,
            ActivityBits.CHAT,
            ActivityBits.INTERACT_CMD,
            ActivityBits.MINIGAME,
            ActivityBits.BODY,
            ActivityBits.VEHICLE,
            ActivityBits.MINING,
            ActivityBits.CASINO,
        )
    assertEquals(bits.size, bits.toSet().size)
    assertEquals(4095, bits.reduce(Int::or))
  }

  @Test
  fun parseMariaDbUrlExtractsBaseDbAndParams() {
    val parsed =
        TelemetryDatabase.parseMariaDbUrl(
            "jdbc:mariadb://mariadb:3306/oyasai_telemetry?useUnicode=true&characterEncoding=utf8mb4"
        )
    assertNotNull(parsed)
    assertEquals("jdbc:mariadb://mariadb:3306", parsed.first)
    assertEquals("oyasai_telemetry", parsed.second)
    assertEquals("useUnicode=true&characterEncoding=utf8mb4", parsed.third)
    assertNull(TelemetryDatabase.parseMariaDbUrl("jdbc:sqlite:/tmp/test.db"))
  }

  @Test
  fun parseNicknamesHandlesJsonAndInvalid() {
    val cache = DictionaryCache()
    assertEquals(emptyList(), cache.parseNicknames(null))
    assertEquals(emptyList(), cache.parseNicknames("not-json"))
    assertEquals(listOf("たろう", "taro"), cache.parseNicknames("""["たろう","taro"]"""))
  }
}
