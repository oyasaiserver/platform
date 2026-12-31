package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.joml.Vector3f

/** 環に隠れたシリウスが、環のすき間と内側で戻るか。時刻は秒。 */
class RingOccultationTest {
  private val show =
      Show(
          TestCourses.library.all.single { it.cosmos == Cosmos.RINGS },
          ZonedDateTime.parse("2026-12-27T21:00+09:00"),
      )
  private val parts = show.course.swarms.single().parts
  private val sirius = Catalog.named.getValue("シリウス")

  private fun scene(s: Double) = show.Scene(s / 60.0)

  private fun toward(s: Double) = Projector.direction(scene(s), sirius.body)

  private fun lit(s: Double) =
      parts.mapNotNull { it.pose(scene(s)) }.filter { it.argb ushr 24 >= Projector.MIN_ALPHA }

  @Test
  fun `シリウスは、外帯・すき間・内帯・環の内側を通り、反対側では逆の順に見え隠れする`() {
    val seen =
        listOf(54, 64, 73, 81, 103, 128, 135, 144, 153).map {
          Projector.position(scene(it.toDouble()), sirius) != null
        }
    assertEquals(listOf(true, false, true, false, true, false, true, false, true), seen)
    assertEquals(.921, assertNotNull(RingOccultation.radius(toward(64.0), 64.0)), .005)
    assertEquals(.757, assertNotNull(RingOccultation.radius(toward(73.0), 73.0)), .005)
  }

  @Test
  fun `隠れた星は選べず、戻れば選べる`() {
    fun pick(s: Double) = Projector.starAt(scene(s), Vector3f(), toward(s))
    for (s in listOf(54.0, 73.0, 103.0, 135.0)) assertEquals(sirius, pick(s), "$s 秒")
    for (s in listOf(64.0, 81.0, 128.0, 144.0)) assertNotEquals(sirius, pick(s), "$s 秒")
  }

  @Test
  fun `環のすき間と空の反対側の星は隠さない`() {
    val s = 80.0
    var hidden = 0
    var gap = 0
    for (star in Catalog.stars) {
      val p = Projector.direction(scene(s), star.body)
      val veil = RingOccultation.veil(p, s)
      val r = RingOccultation.radius(p, s)
      if (r == null || r > 1.02 || r in .72..(.80)) assertEquals(1.0, veil, 1e-9, "$r")
      if (r != null && r in .72..(.80)) gap++
      if (r != null && (r in .58..(.68) || r in .84..(.98))) {
        assertEquals(.0, veil, 1e-9, "$r")
        hidden++
      }
    }
    assertTrue(hidden > 5 && gap > 0, "$hidden $gap")
    // 面の裏側は、同じ直線の上にあっても隠さない
    val back = toward(64.0).negate()
    assertNull(RingOccultation.radius(back, 64.0))
    assertEquals(1.0, RingOccultation.veil(back, 64.0))
    // 環が現れる前と消えた後は、どこも隠さない
    for (t in listOf(1.0, 161.0)) {
      assertTrue(
          Catalog.stars.all {
            RingOccultation.veil(Projector.direction(scene(t), it.body), t) == 1.0
          }
      )
    }
  }

  /** 環を描く板の角と中央が、帯の範囲に収まるか。すき間にはみ出すと、戻った星に光がかぶる。 */
  @Test
  fun `光の板は、環のすき間にも外にもはみ出さない`() {
    for (s in listOf(30.0, 73.0, 103.0, 135.0)) {
      var ring = 0
      for (pose in lit(s)) {
        val reach = RingOccultation.radius(pose.middle(), s) ?: error("裏側に板がある")
        if (reach < .4) continue // 惑星本体
        ring++
        for ((x, y) in listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)) {
          val corner = Vector3f(Projector.PLATE_CENTER).add(x / 16f, y / 8f, 0f)
          pose.at.rightRotation.transform(corner).mul(pose.at.scale)
          pose.at.leftRotation.transform(corner).add(pose.at.translation)
          val r = assertNotNull(RingOccultation.radius(corner, s))
          assertTrue(r in .555..(.705) || r in .815..1.005, "$s 秒 $r")
        }
      }
      assertTrue(ring > 2900, "$s 秒 $ring")
    }
  }

  @Test
  fun `環は手前の弧から現れ、星空だけに戻る`() {
    assertEquals(0, lit(1.0).size)
    // 手前（下側）の弧が先に点く
    val early = lit(5.0)
    assertTrue(early.size > 300, "${early.size}")
    assertTrue(lit(20.0).size > 3000)
    assertEquals(0, lit(161.0).size)
    assertNotNull(Projector.position(scene(161.0), sirius))
  }

  @Test
  fun `星の名前は、隠れる前に消えて最後に戻る`() {
    assertEquals(1.0, scene(41.0).starNames)
    for (s in 48..150 step 6) assertEquals(.0, scene(s.toDouble()).starNames, "$s 秒")
    assertEquals(1.0, scene(155.0).starNames)
  }
}
