package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.joml.Vector3f

class HotspotCourseTest {
  private val expected =
      mapOf(
          Cosmos.HOLE to "hole.horizon hole.ring hole.disk",
          Cosmos.HISTORY to "history.andromeda history.milkomeda",
          Cosmos.PILLARS to "pillars.column pillars.jet",
          Cosmos.WEB to "web.virgo web.node",
          Cosmos.SUPERNOVA to "nova.giant nova.pulsar nova.beam",
          Cosmos.BINARY to "binary.giant binary.stream binary.disk",
          Cosmos.COMET to "comet.head comet.ion comet.dust",
          Cosmos.RINGS to "rings.planet rings.gap",
      )

  @Test
  fun `全コースで足元や何も映っていない場所を指さず両端の席からも選べる`() {
    val problems = mutableListOf<String>()
    val seen = mutableMapOf<String, Int>()
    val seats = listOf(Vector3f(), Vector3f(-8f, 1f, 4f), Vector3f(8f, 1f, -4f))
    for (course in TestCourses.library.all) {
      val show = Show(course, ZonedDateTime.parse("2026-12-25T21:00+09:00"))
      val ids = mutableSetOf<String>()
      var previous = emptyList<Hotspot>()
      for (tick in 0..course.ticks) {
        val scene = show.Scene(course.timeAt(tick))
        val spots = scene.hotspots
        assertEquals(spots.size, spots.distinctBy { it.id }.size)
        for (spot in spots) {
          assertTrue(spot.at.isFinite && spot.at.y > 0, "${course.id} $tick ${spot.id}")
          assertTrue(spot.step in Pointing.SCALE.indices)
          ids += spot.id
          seen[spot.id] = (seen[spot.id] ?: 0) + 1
          for (eye in seats) {
            val look = Vector3f(spot.at).sub(eye).normalize()
            assertEquals(spot.id, scene.targetAt(eye, look)?.id, "${course.id} $tick")
          }
        }
        // 板の更新周期ごとと、出現・消滅の境目に、実際の描画用の板と照合する。
        if (spots.map { it.id } != previous.map { it.id }) {
          if (previous.isNotEmpty()) checkFrame(show.Scene(course.timeAt(tick - 1)), problems)
          if (spots.isNotEmpty()) checkFrame(scene, problems)
        } else if (spots.isNotEmpty() && tick % Swarm.STEP == 0) checkFrame(scene, problems)
        previous = spots
      }
      expected[course.cosmos]?.let { assertTrue(ids.containsAll(it.split(" ")), course.id) }
    }
    for (id in expected.values.flatMap { it.split(" ") }) assertTrue((seen[id] ?: 0) >= 160, id)
    assertTrue(problems.isEmpty(), problems.take(25).joinToString())
  }

  private fun checkFrame(scene: Show.Scene, problems: MutableList<String>) {
    val s = scene.t * 60
    val lit =
        scene.show.course.swarms.single().parts.mapNotNull { part ->
          val pose = part.pose(scene) ?: return@mapNotNull null
          if (Swarm.fade(pose.argb, scene.light) ushr 24 < Projector.MIN_ALPHA) null
          else pose.middle()
        }
    for (spot in scene.hotspots) {
      val at = spot.at
      val matches =
          when (spot.id) {
            // 暗い影の中心には板がない。影の半径の所に光子リングが見えているか。
            "hole.horizon" ->
                lit.count {
                  abs(at.angle(it) - Gargantua.shadow(s)) < .025 && it.y > 0
                } >= 12
            // すき間は内と外の環に挟まれ、星の光を通す。
            "rings.gap" -> {
              val r = checkNotNull(RingOccultation.radius(Vector3f(at).normalize(), s))
              val nearby = lit.filter { at.angle(it) < .047 }
              val radii = nearby.mapNotNull { RingOccultation.radius(Vector3f(it).normalize(), s) }
              RingOccultation.passing(r) == 1.0 && radii.any { it < r } && radii.any { it > r }
            }
            else ->
                lit.any {
                  Math.toDegrees(at.angle(it).toDouble()) < min(2.5, spot.radiusDeg) &&
                      abs(at.length() - it.length()) < 2.0
                }
          }
      if (!matches) problems += "${spot.id} $s"
    }
  }
}
