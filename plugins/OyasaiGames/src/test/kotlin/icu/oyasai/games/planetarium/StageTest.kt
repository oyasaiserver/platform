package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.bukkit.Location
import org.joml.Vector3f

/** 上映の始まりと終わりに、空が回らず、その場で明るさだけが変わるか。 */
class StageTest {
  private val client = FakeClient()
  private val center = Location(client.world, .0, .0, .0)
  private val audience = listOf(client.Viewer("a").player)

  private fun show(id: String) =
      Show(
          TestCourses.library.all.first { it.id == id },
          ZonedDateTime.parse("2026-12-25T21:00+09:00"),
      )

  /** [Screening] と同じ順に、空・光跡・星団などを進める。 */
  private inner class Dome {
    val stage = Stage()
    val projector = Projector(client.plugin, center, TestCourses.library.all)
    private var trails = Trails(client.plugin, center)
    private var swarms: List<Swarm>? = null
    private var now = 0
    private var before = emptyMap<FakeClient.Shown, Vector3f>()

    /** 見えているものが1 tick に動いた角度（度）の最大。 */
    var turned = 0.0

    /** 見えているものの明るさの合計。 */
    var light = 0f

    init {
      while (!projector.ready) projector.spawnSome(stage.scene(), 1000)
    }

    fun change(show: Show?) {
      if (!stage.leaving) projector.leave(stage.elapsed)
      stage.change(show)
    }

    fun tick() {
      now++
      if (stage.tick()) {
        trails.clear()
        swarms?.forEach(Swarm::clear)
        swarms = null
        projector.stage(stage.show, 0)
      }
      val scenes = HashMap<Int, Show.Scene>()
      val memo = { ahead: Int -> scenes.getOrPut(ahead) { stage.scene(ahead) } }
      val updated = projector.advance(stage.elapsed, stage.steady, memo)
      stage.show?.course?.let { course ->
        val swarms =
            swarms ?: course.swarms.map { Swarm(client.plugin, center, it) }.also { swarms = it }
        if (stage.leaving) {
          swarms.forEach { it.leave(stage.fading, memo, audience) }
          trails.leave(stage.fading)
        } else {
          swarms.forEach { it.tick(memo, audience) }
          trails.tick(projector.rest, updated, memo, audience)
        }
      }
      client.shown.removeIf { it.removed }
      client.shown.forEach { it.receive(now) }
      val visible = client.shown.filter { it.light(now) > .02f }
      light = visible.sumOf { it.light(now).toDouble() }.toFloat()
      val at = visible.associateWith { it.edge(now, 0f).normalize() }
      turned = 0.0
      for ((s, p) in at) before[s]?.let {
        turned = max(turned, Math.toDegrees(p.angle(it).toDouble()))
      }
      before = at
    }

    fun run(ticks: Int) = repeat(ticks) { tick() }
  }

  /** [id] を [seconds] 秒まで上映して止め、待機へ戻るまでを調べる。 */
  private fun leave(id: String, seconds: Int) {
    client.shown.clear()
    val dome = Dome()
    dome.run(Stage.DUSK_IN + 5)
    val dusk = dome.light
    assertTrue(dusk > 10, "$dusk")
    val show = show(id)
    dome.change(show)
    val lights = ArrayList<Float>()
    // 待機の空は動かずに消え、真っ暗な間に始まりの空へ替わる
    while (dome.stage.show !== show) {
      dome.tick()
      assertEquals(0.0, dome.turned, ROUNDING, "$id 開く前")
      lights += dome.light
    }
    assertEquals(lights.sortedDescending(), lights)
    assertEquals(0f, lights.last())
    assertEquals(0, dome.stage.elapsed)
    // 始まりの空は、上映の動きより速く動かない
    repeat(60) {
      dome.tick()
      assertTrue(dome.turned < NATURAL, "$id 始まり ${dome.turned}")
    }
    dome.run(max(0, seconds * 20 - dome.stage.elapsed))
    val end = dome.stage.elapsed
    val shining = dome.light
    dome.change(null)
    lights.clear()
    var ticks = 0
    while (dome.stage.leaving) {
      dome.tick()
      ticks++
      // 先の姿へ動いていた途中のものが、止まる所へ向き直るまで
      val limit = if (ticks <= 4) NATURAL else STILL
      assertTrue(dome.turned < limit, "$id 止めて${ticks}tick ${dome.turned}")
      lights += dome.light
    }
    assertTrue(lights[Stage.FADE_OUT / 2] in shining * .2f..shining * .8f, "$id $shining $lights")
    assertEquals(0f, lights.last(), "$id")
    assertNull(dome.stage.show)
    assertTrue(end >= seconds * 20)
    repeat(Stage.DUSK_IN + 60) {
      dome.tick()
      assertEquals(0.0, dome.turned, ROUNDING, "$id たそがれ")
    }
    assertEquals(dusk, dome.light, dusk * .01f, "$id")
  }

  @Test
  fun `どの上映を途中で止めても、空は回らずその場で暗くなり、たそがれへ戻る`() {
    for (id in CourseLibrary.BUNDLED) leave(id, 33)
  }

  @Test
  fun `速く動いている最中や、最後まで見た終わりでも、空は回らない`() {
    leave("spring_autumn", 75) // 半年ぶん回している途中
    leave("star_cluster", 80) // 星団の中心
    leave("trails_and_time", 60) // 光跡がいちばん多いころ
    leave("trails_and_time", 100) // 年を早めている途中
    leave("lost_and_light", 137)
    leave("main", 191) // 夜明け
  }

  @Test
  fun `暗くしている途中で別の上映を選ぶと、待機を挟まずに替わる`() {
    val (first, second) = show("summer") to show("aurora")
    val stage = Stage()
    stage.change(first)
    repeat(Stage.FADE_OUT + Stage.DARK) { stage.tick() }
    assertSame(first, stage.show)
    repeat(50) { stage.tick() }
    stage.change(null)
    repeat(10) { stage.tick() }
    assertEquals(50, stage.elapsed, "暗くしている間は進まない")
    stage.change(second)
    repeat(Stage.FADE_OUT + Stage.DARK - 11) { assertFalse(stage.tick()) }
    assertTrue(stage.tick())
    assertSame(second, stage.show)
    // 明るくなる途中で止めても、そこから暗くなる
    repeat(6) { stage.tick() }
    val light = stage.scene().light
    stage.change(null)
    assertEquals(light, stage.scene().light)
    assertTrue(light in .2..(.3))
  }

  private companion object {
    /** いちばん速い場面の、1 tick に動く角度の上限（度）。飛行中は、すぐ脇を通る星がこれより速い。 */
    const val NATURAL = 6.0

    /** 補間の終わりの、見て分からない動き。 */
    const val STILL = .1

    /** 角度を求めるときの丸め。 */
    const val ROUNDING = .05
  }
}
