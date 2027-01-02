package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.joml.Vector3d
import org.joml.Vector3f

/** 1054年の客星と、白亜紀の夜空の、見せ場ごとの色と並び。 */
class LostSkiesTest {
  private val now = ZonedDateTime.parse("2026-12-27T21:00+09:00")

  private fun show(kind: Cosmos) = Show(TestCourses.library.all.single { it.cosmos == kind }, now)

  private fun Show.at(s: Double) = Scene(s / 60)

  private fun Show.poses(s: Double) = course.swarms.single().parts.mapNotNull { it.pose(at(s)) }

  private fun Swarm.Pose.channel(shift: Int) = argb shr shift and 255

  private val Swarm.Pose.toward: Vector3d
    get() = Vector3d(middle()).normalize()

  private val Swarm.Pose.solid
    get() = argb ushr 24 == 255

  private fun degrees(a: Vector3d, b: Vector3d) = Math.toDegrees(a.angle(b))

  @Test
  fun `客星は、輝き出してから最後まで空の上にある`() {
    val show = show(Cosmos.GUEST)
    for (s in 17..165) {
      val at = show.at(s.toDouble()).rotation.transform(Vector3f(GuestStar.place))
      assertTrue(Math.toDegrees(Math.asin(at.y.toDouble())) in 12.0..82.0, "$s 秒 $at")
    }
  }

  @Test
  fun `客星は、昼の青空の中で太陽から離れて光り続ける`() {
    val show = show(Cosmos.GUEST)
    for (s in GuestStar.NOON.toInt()..GuestStar.EVENING.toInt() step 3) {
      val f = GuestStar.Frame(s.toDouble(), show.at(s.toDouble()))
      assertTrue(degrees(f.star, f.sun) > 30, "$s 秒")
      val poses = show.poses(s.toDouble())
      // 空を敷き詰めた板は、どれも青い
      val sky = poses.filter { it.solid && it.toward.y > .5 }
      assertTrue(sky.size > 300, "$s 秒 ${sky.size}")
      assertTrue(sky.all { it.channel(0) > it.channel(16) && it.channel(0) > 120 }, "$s 秒")
      val core = poses.count {
        degrees(it.toward, f.star) < .5 && it.channel(16) > 200 && it.channel(0) > 240
      }
      assertTrue(core > 8, "$s 秒 $core")
      assertEquals(0, Projector.visibleStars(show.at(s.toDouble())), "$s 秒")
    }
  }

  @Test
  fun `かに星雲は、客星のあった所を中心に膨らむ`() {
    val show = show(Cosmos.GUEST)
    var before = .0
    for (s in listOf(122.0, 126.0, 130.0, 136.0, 142.0, 148.0)) {
      assertTrue(GuestStar.spread(s) > before, "$s 秒")
      before = GuestStar.spread(s)
    }
    val star = GuestStar.Frame(145.0, show.at(145.0)).star
    // 赤い糸の真ん中が、星の向きからずれない
    val red = show.poses(145.0).filter { it.channel(16) > 2 * it.channel(0) && it.channel(16) > 90 }
    assertTrue(red.size > 400, "${red.size}")
    val middle = red.fold(Vector3d()) { sum, p -> sum.add(p.toward) }
    assertTrue(degrees(middle, star) < 4, "${degrees(middle, star)}")
  }

  @Test
  fun `太古の夜空に、今の星は出ない`() {
    val show = show(Cosmos.CRETACEOUS)
    for (s in 12..131) {
      assertEquals(0, Projector.visibleStars(show.at(s.toDouble())), "$s 秒")
      assertEquals(.0, show.at(s.toDouble()).milkyWay, "$s 秒")
    }
  }

  @Test
  fun `閃光は全天を白く包み、塵の闇を経て、オリオン座の夜空へ戻る`() {
    val show = show(Cosmos.CRETACEOUS)
    val white = show.poses(117.5)
    assertTrue(white.size > 700, "${white.size}")
    assertTrue(white.all { p -> listOf(0, 8, 16).all { p.channel(it) > 245 } })
    // 塵の間も、淡い光が空を満たしている
    for (s in 120..130) {
      val dust = show.poses(s.toDouble()).filter { it.solid }
      assertTrue(dust.size > 350 && dust.all { it.channel(16) > 8 }, "$s 秒")
    }
    val last = show.at(150.0)
    for (name in listOf("ベテルギウス", "リゲル", "ベラトリックス", "アルニラム")) {
      val star = Catalog.named[name] ?: continue
      val at = checkNotNull(Projector.position(last, star)) { name }
      assertTrue(at.y > 8, "$name $at")
    }
    assertTrue(last.milkyWay > .5)
  }

  @Test
  fun `閃光は曲の一打と重なる`() {
    assertTrue(abs(CretaceousSky.FLASH - 115.5) < .2)
  }
}
