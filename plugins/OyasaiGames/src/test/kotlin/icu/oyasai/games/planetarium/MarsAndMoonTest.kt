package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.bukkit.Location
import org.joml.Vector3d
import org.joml.Vector3f

class MarsAndMoonTest {
  private val show =
      Show(
          TestCourses.library.all.single { it.cosmos == Cosmos.MARS },
          ZonedDateTime.parse("2026-12-27T21:00+09:00"),
      )
  private val parts = show.course.swarms.single().parts

  /** 向き [way] から [within] 度の中にある板。 */
  private fun near(s: Double, way: Vector3d, within: Double) =
      parts
          .mapNotNull { it.pose(show.Scene(s / 60)) }
          .filter { Math.toDegrees(Vector3d(it.middle()).angle(way)) < within }

  private fun average(poses: List<Swarm.Pose>, shift: Int) =
      poses.map { (it.argb shr shift and 255).toDouble() }.average()

  @Test
  fun `夕日のまわりだけが青く、離れた空は赤茶色のまま`() {
    val sun = near(42.0, Vector3d(Sky.horizontal(268.0, 8.0)), 5.0)
    val away = near(42.0, Vector3d(Sky.horizontal(160.0, 25.0)), 12.0)
    assertTrue(average(sun, 0) > average(sun, 16))
    assertTrue(average(away, 16) > 1.3 * average(away, 0))
  }

  @Test
  fun `空と丘は、板が出そろってから明るくなる`() {
    val client = FakeClient()
    val swarm =
        Swarm(client.plugin, Location(client.world, .0, .0, .0), show.course.swarms.single())
    val audience = listOf(client.Viewer("a").player)
    val dawn = show.course.tickAt(MarsAndMoon.DAWN / 60)
    for (tick in 1..dawn) {
      swarm.tick({ ahead -> show.Scene(show.course.timeAt(tick + ahead)) }, audience)
      client.shown.forEach { it.receive(tick) }
    }
    val laid = parts.mapNotNull { it.pose(show.Scene(MarsAndMoon.DAWN / 60)) }
    assertTrue(laid.size > 1500, "${laid.size}")
    assertEquals(laid.size, client.shown.count { it.visible(dawn) })
    // それまでは、どの板も空の暗さのまま
    val bright = laid.maxOf { pose -> listOf(16, 8, 0).maxOf { pose.argb shr it and 255 } }
    assertTrue(bright < 16, "$bright")
  }

  @Test
  fun `フォボスは西から昇って東へ進む`() {
    val way =
        (30..58 step 4).map { assertNotNull(MarsAndMoon.phobos(it.toDouble()), "$it 秒").center }
    assertTrue(way.zipWithNext().all { (a, b) -> b.x > a.x })
    assertTrue(way.first().x < -10 && way.last().x > 10)
    assertTrue(way.maxOf { it.y } > 15)
  }

  @Test
  fun `火星の空が消えてから月の星空が出る`() {
    assertEquals(0, litParts(show.Scene(65.5 / 60)))
    assertNull(MarsAndMoon.phobos(65.0))
    assertEquals(0.0, show.Scene(50.0 / 60).milkyWay)
    assertTrue(show.Scene(80.0 / 60).milkyWay > .9)
  }

  @Test
  fun `地球は動かず、三日月から満ちて欠け、最後は赤い輪になる`() {
    val home = assertNotNull(MarsAndMoon.earth(80.0))
    for (s in 80..150 step 10) assertEquals(home.center, MarsAndMoon.earth(s.toDouble())?.center)
    // 手前の板だけを数え、奥のコロナは除く
    fun face(s: Double) = near(s, home.center, 12.0).filter { it.middle().length() < 20.9 }
    fun lit(s: Double) = face(s).count { (it.argb and 255) > 60 }
    assertTrue(lit(78.0) < lit(92.0) && lit(92.0) < lit(106.0))
    assertTrue(lit(124.0) < lit(106.0) / 2)
    // 皆既の間、地球の面は真っ黒になる
    assertEquals(0, lit(145.0))
    val ring = near(145.0, home.center, 16.0).filter { (it.argb shr 16 and 255) > 180 }
    assertTrue(ring.size > 200, "${ring.size}")
    for (pose in ring) {
      val away = pose.middle().sub(Vector3f(home.center)).length() / home.size
      assertTrue(away in .9..1.1, "$away")
    }
  }

  @Test
  fun `地球の裏の星は見えない`() {
    val ahead = Vector3f(assertNotNull(MarsAndMoon.earth(100.0)).ahead)
    assertEquals(0.0, MarsAndMoon.veil(ahead, 100.0))
    assertEquals(1.0, MarsAndMoon.veil(Sky.horizontal(100.0, 30.0), 100.0))
    assertEquals(1.0, MarsAndMoon.veil(ahead, 50.0))
  }
}
