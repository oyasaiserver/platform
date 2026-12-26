package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.joml.Vector3f

class StarTest {
  private val main =
      Show(TestCourses.library.all.first { it.id == "main" }, ZonedDateTime.now(Show.JAPAN))

  private fun star(name: String) = Catalog.stars.first { it.name == name }

  @Test
  fun `全部の星に星座と説明がある`() {
    assertEquals(921, Catalog.stars.size)
    for (s in Catalog.stars) assertTrue(s.lines.size >= 2, s.title)
    assertEquals(
        listOf(
            "おおいぬ座α星　-1.4等星",
            "地球から約8.6光年",
            "白い星・表面は約7,500〜1万度",
            "太陽を除くと、全天でいちばん明るい恒星",
        ),
        star("シリウス").lines,
    )
    assertEquals("ケンタウルス座α¹星　0.0等星", star("リギル・ケンタウルス").lines[0])
  }

  @Test
  fun `距離は確かさに合わせて丸める`() {
    assertEquals("地球から約25光年", Catalog.distance(25.04, "="))
    assertEquals("地球から約500光年", Catalog.distance(497.9, "="))
    assertEquals("地球から約1,400光年", Catalog.distance(1411.9, "="))
    assertEquals("地球から約980光年（誤差が大きい）", Catalog.distance(977.0, "~"))
    assertEquals("地球から1,000光年より遠い", Catalog.distance(0.0, ">"))
    assertEquals("距離のデータなし", Catalog.distance(0.0, null))
  }

  /** 中心から離れた席でも、その席から見える向きの星を選ぶ。 */
  @Test
  fun `見ている方向の星を選ぶ`() {
    val scene = main.Scene(3.95)
    val sky = scene.rotation
    for (name in listOf("シリウス", "ベテルギウス", "カペラ", "北極星")) {
      for (eye in listOf(Vector3f(), Vector3f(8f, 0f, -3f), Vector3f(-15f, 1f, 6f))) {
        val look = sky.transform(Vector3f(star(name).direction)).mul(21.4f).sub(eye).normalize()
        assertEquals(name, assertNotNull(Projector.starAt(scene, eye, look)).name)
      }
    }
  }

  @Test
  fun `見えていない星は選ばない`() {
    val scene = main.Scene(3.95)
    val sky = scene.rotation
    val vega = sky.transform(Vector3f(star("ベガ").direction))
    assertTrue(vega.y < 0, "この時刻のベガは地平線の下")
    assertNull(Projector.starAt(scene, Vector3f(), vega))
    // 日没直後は、まだどの星も出ていない
    val dusk = main.Scene(0.0)
    val deneb = dusk.rotation.transform(Vector3f(star("デネブ").direction))
    assertTrue(deneb.y > 0)
    assertNull(Projector.starAt(dusk, Vector3f(), deneb))
  }

  @Test
  fun `天の川は夕焼けと朝焼けに重ならない`() {
    for (course in TestCourses.library.all) for (i in 0..1000) {
      val scene = Show(course, ZonedDateTime.now(Show.JAPAN)).Scene(course.minutes * i / 1000)
      if (scene.daylight > .01) assertEquals(0.0, scene.milkyWay, 1e-9, "${course.id} ${scene.t}")
    }
    assertEquals(1.0, main.Scene(4.0).milkyWay)
  }
}
