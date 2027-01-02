package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.bukkit.Location
import org.joml.Vector3f

class HotspotTest {
  private val client = FakeClient()
  private val center = Location(client.world, .0, .0, .0)
  private val a = Screening.Viewer(client.Viewer("Aoi").player)
  private val b = client.Viewer("Ren")
  private val audience = listOf(a.player, b.player)
  private val pointing = Pointing(client.plugin, center)
  private val show =
      Show(
          TestCourses.library.all.single { it.cosmos == Cosmos.COMET },
          ZonedDateTime.parse("2026-12-25T21:00+09:00"),
      )
  private var tick = 60 * 20

  private fun scene(ahead: Int = 0) = show.Scene(show.course.timeAt(tick + ahead))

  private fun head() = scene().hotspots.first { it.id == "comet.head" }

  private fun select(viewer: Screening.Viewer, target: CelestialTarget) {
    val now = scene()
    viewer.select(target, now, pointing, audience) {
      StarCard(client.plugin, center, viewer.player, it, now)
    }
  }

  private fun run(ticks: Int) {
    repeat(ticks) {
      tick++
      if (a.card?.tick(10, false, ::scene) == false) a.close()
      pointing.tick(::scene, audience)
      client.shown.forEach { it.receive(tick) }
    }
  }

  @Test
  fun `端の席から実際の板を狙えて、範囲外では星表の星を選べる`() {
    val now = scene()
    val eye = Vector3f(9f, 1f, -4f)
    for (spot in now.hotspots) {
      val look = Vector3f(spot.at).sub(eye).normalize()
      assertSame(spot, now.targetAt(eye, look))
      assertFalse(spot === now.targetAt(eye, Vector3f(spot.at).normalize()))
    }
    val star =
        Catalog.stars.first { s ->
          val p = Projector.position(now, s) ?: return@first false
          now.targetAt(eye, p.sub(eye).normalize()) === s
        }
    val look = Projector.position(now, star)!!.sub(eye).normalize()
    assertSame(Projector.starAt(now, eye, look), now.targetAt(eye, look))
    val overlap =
        (20..110)
            .map { show.Scene(it / 60.0) }
            .first { frame ->
              Projector.starAt(
                  frame,
                  eye,
                  Vector3f(frame.hotspots.first().at).sub(eye).normalize(),
              ) != null
            }
    assertIs<Hotspot>(
        overlap.targetAt(eye, Vector3f(overlap.hotspots.first().at).sub(eye).normalize())
    )
  }

  @Test
  fun `8秒のカードは本人だけに浮かび動く彗星を追って消える`() {
    select(a, head())
    assertEquals(2, client.alive)
    assertTrue(b.visible.isEmpty())
    val text = client.shown.last()
    assertTrue(text.text.startsWith("彗星の核とコマ"))
    run(4)
    assertTrue(text.light(tick) in 0.2f..0.6f)
    run(60)
    assertEquals(1f, text.light(tick))
    val seen = scene(-Projector.LAG).hotspots.first().at
    assertTrue(client.shown.first().edge(tick, 0f).angle(seen) < .01f)
    run(95)
    assertNotNull(a.card)
    assertTrue(text.light(tick) < .2f)
    run(1)
    assertNull(a.card)
    assertEquals(0, client.alive)
  }

  @Test
  fun `別の場所はカードの差し替え、同じ場所の再選択は全員への枠と共鳴`() {
    select(a, scene().hotspots.last())
    select(a, head())
    assertEquals(2, client.alive)
    assertTrue(b.pitches.isEmpty())
    run(10)
    select(a, head())
    run(20)
    assertEquals(5, b.visible.size)
    assertTrue(client.shown.any { it.text == "· Aoi" })
    assertEquals(1, b.pitches.size)
    val other = Screening.Viewer(b.player)
    select(other, head())
    run(5)
    select(other, head())
    run(28)
    assertEquals(14, pointing.size)
    assertTrue(client.shown.takeLast(4).all { it.visible(tick) })
    assertEquals(2, client.shown.count { it.text.startsWith("· ") })
    assertEquals(Pointing.HARMONY, b.pitches.drop(2))
    val seen = scene(-Projector.LAG).hotspots.first().at
    val middle = client.shown.takeLast(4).fold(Vector3f()) { p, e -> p.add(e.edge(tick, 0f)) }
    assertTrue(middle.angle(seen) < .01f)
    other.close()
    run(180)
    assertEquals(0, client.alive)
  }

  @Test
  fun `尾が消えたらカードも枠も残らない`() {
    tick = 121 * 20
    select(a, scene().hotspots.last())
    run(4)
    select(a, scene().hotspots.last())
    run(12)
    assertEquals(7, client.alive)
    run(5)
    assertEquals(0, client.alive)
    assertEquals(1, scene().hotspots.size)
  }

  @Test
  fun `同じIDで別人の5秒以内だけ共鳴し、恒星とも混ざらない`() {
    fun match(delay: Int): Resonance.Match? {
      val r = Resonance()
      r.point(a.player.uniqueId, head(), 0)
      return r.point(b.id, scene(delay).hotspots.first(), delay)
    }
    assertNotNull(match(100))
    assertNull(match(101))
    val r = Resonance()
    r.point(b.id, head(), 0)
    assertNull(r.point(b.id, head(), 25))
    assertNull(r.point(a.player.uniqueId, scene().hotspots.last(), 30))
    assertNull(r.point(a.player.uniqueId, Catalog.sun, 55))
  }

  @Test
  fun `表示数の残りが少ないときは古い印から片付けて新しい名前を残す`() {
    val viewers = List(20) { client.Viewer("P$it").player }
    for (player in viewers) pointing.point(player, head(), scene(), viewers)
    val peak = 4744
    pointing.tick(::scene, viewers, Screening.COSMOS_LIMIT - peak - 2)
    assertTrue(peak + 2 + pointing.size <= 4800)
    assertEquals(pointing.size, client.alive)
    assertFalse(client.shown.last { it.text == "· P19" }.removed)
    assertTrue(client.shown.first { it.text == "· P0" }.removed)
  }
}
