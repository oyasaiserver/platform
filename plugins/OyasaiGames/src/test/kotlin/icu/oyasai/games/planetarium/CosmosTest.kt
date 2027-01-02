package icu.oyasai.games.planetarium

import java.nio.ByteBuffer
import java.time.ZonedDateTime
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Location
import org.joml.Vector3d

internal fun litParts(scene: Show.Scene) =
    scene.show.course.swarms.single().parts.count {
      val pose = it.pose(scene)
      pose != null && pose.argb ushr 24 >= Projector.MIN_ALPHA
    }

private fun performance(kind: Cosmos) =
    Show(
        TestCourses.library.all.single { it.cosmos == kind },
        ZonedDateTime.parse("2026-12-27T21:00+09:00"),
    )

private fun Show.at(second: Double) = Scene(second / 60)

/** 曲の1音。時刻は秒。 */
private class Note(val at: Double, val volume: Int, val pan: Int)

private fun scoreName(kind: Cosmos) = (performance(kind).course.music as Music.Score).name

private fun notes(kind: Cosmos): List<Note> {
  val data = ByteBuffer.wrap(checkNotNull(TestCourses.library.score(scoreName(kind))))
  data.position(20 + data.getInt(8))
  return buildList {
    while (data.hasRemaining()) {
      val at = data.getInt()
      data.position(data.position() + 3)
      add(Note(at / 1000.0, data.get().toInt(), data.get().toInt()))
    }
  }
}

class CosmosTest {
  /** 光を重ねて形を作る演目。 */
  private val layered =
      listOf(
          Cosmos.COMET,
          Cosmos.RINGS,
          Cosmos.SATURN,
          Cosmos.JUPITER,
          Cosmos.GUEST,
          Cosmos.CRETACEOUS,
      )

  @Test
  fun `ブラックホールの影の中に星は見えない`() {
    val show = performance(Cosmos.HOLE)
    val hole = Sky.horizontal(180.0, 52.0)
    for (s in 12..100 step 4) {
      val scene = show.at(s.toDouble())
      assertEquals(0.0, scene.milkyWay)
      for (star in Catalog.stars) {
        val p = Projector.position(scene, star) ?: continue
        val away = acos(p.normalize().dot(hole).toDouble().coerceIn(-1.0, 1.0))
        assertTrue(away > Gargantua.shadow(s.toDouble()), "$s 秒")
      }
    }
  }

  @Test
  fun `影は落ちるほど広がり最後に空を覆う`() {
    var before = 0.0
    for (s in 14..162 step 2) {
      val now = Gargantua.shadow(s.toDouble())
      assertTrue(now >= before, "$s 秒")
      before = now
    }
    assertTrue(Gargantua.shadow(162.5) > PI - .01)
  }

  @Test
  fun `同時に出る板は上限に収まり長い暗闇を挟まない`() {
    assertEquals(24, TestCourses.library.all.size)
    // 1演目ずつ通しで動かすので、同時に進める
    val problems = ConcurrentLinkedQueue<String>()
    Cosmos.entries.parallelStream().forEach { kind ->
      val show = performance(kind)
      val plan = show.course.swarms.single()
      assertTrue(plan.blended)
      val client = FakeClient()
      val center = Location(client.world, .0, .0, .0)
      val projector = Projector(client.plugin, center, TestCourses.library.all)
      val swarm = Swarm(client.plugin, center, plan)
      val audience = listOf(client.Viewer("a").player)
      projector.stage(show, 0)
      while (!projector.ready) projector.spawnSome(show.Scene(.0), 1000)
      var peak = 0
      var worst = 0
      for (tick in 1..show.course.ticks) {
        val memo = HashMap<Int, Show.Scene>()
        val frame = { ahead: Int ->
          memo.getOrPut(ahead) { show.Scene(show.course.timeAt(tick + ahead)) }
        }
        projector.advance(tick, scene = frame)
        swarm.tick(frame, audience)
        val shown = projector.visible + swarm.size
        // 2人の枠と名前（各5）、共鳴の外枠（4）、自分のカード（2）が重なっても収まる。
        if (shown + 16 > Screening.COSMOS_LIMIT && frame(0).hotspots.isNotEmpty())
            problems += "$kind 共鳴中 ${shown + 16}体 ($tick tick)"
        if (shown > peak) {
          peak = shown
          worst = tick / 20
        }
      }
      if (peak !in 3000..4800) problems += "$kind peak=$peak ($worst 秒)"
      var dark = 0
      for (s in 1 until (show.course.minutes * 60).toInt()) {
        val scene = show.at(s.toDouble())
        val empty = litParts(scene) + Projector.visibleStars(scene) == 0
        dark = if (empty) dark + 1 else 0
        if (dark > 5) problems += "$kind $s 秒 暗闇"
      }
    }
    assertEquals(emptyList(), problems.toList())
  }

  /** 形の計算が壊れた板は、どこにも映らないまま枚数だけを使う。 */
  @Test
  fun `天体の板は、どれも決まった位置と大きさを持つ`() {
    for (kind in layered) {
      val show = performance(kind)
      for (s in 0..(show.course.minutes * 60).toInt() step 3) {
        for (pose in litPoses(show, s.toDouble())) {
          assertTrue(pose.at.translation.isFinite && pose.at.scale.isFinite, "$kind $s 秒")
        }
      }
    }
  }

  private fun litPoses(show: Show, s: Double) =
      show.course.swarms.single().parts.mapNotNull { it.pose(show.at(s)) }

  /** 薄すぎる光は、色の暗い板に置き換わって奥の光を遮る。灰色の角が残るので、薄くなる前に消す。 */
  @Test
  fun `天体は、奥を遮る薄い板を出さない`() {
    for (kind in layered) {
      val show = performance(kind)
      val parts = show.course.swarms.single().parts
      for (tick in 0..show.course.ticks step 15) {
        val scene = show.Scene(show.course.timeAt(tick))
        val thin = parts.count { p -> p.pose(scene)?.let { it.argb ushr 24 <= 28 } == true }
        assertEquals(0, thin, "$kind $tick")
      }
    }
  }

  @Test
  fun `曲は演目と同じ名前か、決めた既存の曲を使う`() {
    val shared =
        mapOf(
            Cosmos.COMET to "aurora",
            Cosmos.RINGS to "trails_and_time",
            Cosmos.SATURN to "cosmic_web",
            Cosmos.JUPITER to "binary_sun",
            Cosmos.GUEST to "binary_sun",
            Cosmos.CRETACEOUS to "cosmic_web",
        )
    for (kind in Cosmos.entries) assertEquals(shared[kind] ?: kind.key, scoreName(kind))
  }

  @Test
  fun `曲は左右に広がり決めた時刻から無音になる`() {
    val silent =
        mapOf(
            Cosmos.HOLE to 162.5,
            Cosmos.HISTORY to 171.0,
            Cosmos.PILLARS to 160.0,
            Cosmos.WEB to 165.0,
            Cosmos.SUPERNOVA to 165.0,
            Cosmos.BINARY to 165.0,
            Cosmos.COMET to 144.0,
            Cosmos.RINGS to 162.0,
            Cosmos.SATURN to 165.0,
            Cosmos.JUPITER to 165.0,
            Cosmos.GUEST to 165.0,
            Cosmos.CRETACEOUS to 165.0,
        )
    for (kind in Cosmos.entries) {
      val notes = notes(kind)
      assertTrue(notes.minOf { it.pan } <= -40 && notes.maxOf { it.pan } >= 40)
      assertTrue(notes.maxOf { it.at } < silent.getValue(kind), "$kind")
      assertTrue(notes.all { it.volume <= 100 })
    }
  }

  @Test
  fun `最後の閃光は曲の音と同じ時刻に光る`() {
    val show = performance(Cosmos.HISTORY)
    val notes = notes(Cosmos.HISTORY)
    for (s in History.flashes) {
      assertTrue(notes.any { abs(it.at - s) < .05 && it.volume >= 20 }, "$s 秒")
      assertTrue(litParts(show.at(s)) in 1..80)
    }
    assertEquals(0, litParts(show.at(173.0)))
    assertEquals(0, Projector.visibleStars(show.at(173.0)))
  }

  @Test
  fun `ふたつの銀河はすれ違ってから引き返してひとつになる`() {
    val merger = Merger(200, 40)
    val gaps = (-40..140).map { merger.gap(it / 10.0) }
    val closest = gaps.take(60).withIndex().minBy { it.value }.index
    assertTrue(abs(closest - 40) <= 5)
    assertTrue(gaps.drop(closest).max() > 1.25 * gaps[closest])
    assertTrue(gaps.last() < .1)
    // 潮汐の尾: もとの円盤よりずっと遠くまで届く星がある
    assertTrue((0 until 200).count { merger.star(it, 5.0).length() > 2.5 } >= 5)
  }

  @Test
  fun `柱へ近づくほど大きく見えやがて頭の高さを越える`() {
    var before = Double.MAX_VALUE
    for (s in 16..70 step 2) {
      val far = Pillars.eye(s.toDouble()).distance(Vector3d(0.0, 2.0, 0.0))
      assertTrue(far < before, "$s 秒")
      before = far
    }
    assertTrue(Pillars.eye(20.0).length() > 5000)
    // 手前を回りこむあいだ、柱へ近づきすぎない
    for (s in 70..160) {
      val eye = Pillars.eye(s.toDouble())
      assertTrue(eye.y in -1.0..5.5 && eye.z < -2.5, "$s 秒 $eye")
    }
  }

  @Test
  fun `星が崩れる一瞬は無音で爆発と同時に鳴る`() {
    val notes = notes(Cosmos.SUPERNOVA)
    assertTrue(notes.none { it.at in Supernova.COLLAPSE..<Supernova.FLASH })
    assertTrue(notes.count { abs(it.at - Supernova.FLASH) < .3 && it.volume >= 40 } >= 4)
  }

  @Test
  fun `光の束が正面を横切るたびに曲が一打鳴る`() {
    val notes = notes(Cosmos.SUPERNOVA)
    val beats = generateSequence(Supernova.PULSE) { it + Supernova.PERIOD }.takeWhile { it < 150 }
    for (s in beats) {
      assertEquals(1.0, Supernova.beat(s), 1e-6)
      assertTrue(Supernova.beat(s + Supernova.PERIOD / 2) < .01)
      assertTrue(notes.count { abs(it.at - s) < .06 && it.volume >= 20 } >= 3, "$s 秒")
    }
  }

  @Test
  fun `ジェットの噴き上がりは曲の山場と重なる`() {
    val notes = notes(Cosmos.BINARY)
    assertTrue(notes.count { abs(it.at - Binary.NOVA) < .3 && it.volume >= 40 } >= 4)
  }
}
