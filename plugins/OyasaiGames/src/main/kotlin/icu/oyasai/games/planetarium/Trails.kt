package icu.oyasai.games.planetarium

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random
import net.kyori.adventure.text.Component
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin
import org.joml.Vector3f

/**
 * 長時間露光のように、星が天井を通った跡。明るい星は太くはっきり、暗い星は細く淡く残す。
 *
 * 跡は短い線をつないだもので、伸ばすのは各星の先頭の1本だけ。描き終えた線は天井に置いたまま動かさない。
 */
class Trails(plugin: Plugin, private val center: Location) {
  /**
   * 星の明るさに応じた線の引き方。
   *
   * [bend] はつなぎ目で曲がる角度の上限、[slack] は弧と直線との隙間の上限（ブロック）。暗い星は数が多いので、緩めて本数を減らす。
   */
  private class Pen(val color: Int, val width: Float, val bend: Float, val slack: Float) {
    /** 1本の長さ。天の極に近い星ほど小さく回るので、短くする。 */
    fun reach(s: Star): Float {
      val z = s.direction.z
      val r = RADIUS * sqrt(max(.0004f, 1 - z * z))
      return min(r * bend, 2 * sqrt(2 * r * slack))
    }

    companion object {
      /** この等級までは、同じ太さと濃さではっきり引く。 */
      private const val BRIGHT = 3.2
      private const val FAINTEST = 4.5

      fun of(s: Star): Pen {
        val light = (1.02 - s.magnitude * .14).coerceIn(.5, 1.0)
        val rgb = Projector.dim(Projector.tint(s.bv), light)
        if (s.magnitude <= BRIGHT) return Pen(rgb or (0xA8 shl 24), .075f, .157f, .055f)
        // 1 に近いほど暗い
        val faint = Show.clamp((s.magnitude - BRIGHT) / (FAINTEST - BRIGHT)).toFloat()
        val alpha = (0x98 - 0x30 * faint).toInt()
        return Pen(rgb or (alpha shl 24), .055f - .017f * faint, .21f, .17f)
      }
    }
  }

  /** 跡の1本。[from] から [to] まで。 */
  private class Segment(val from: Vector3f, var to: Vector3f, var entity: TextDisplay?) {
    /** 置いてから動かし始めるまでの tick 数。 */
    var waiting = Period.LEAD
  }

  /** 星1つ。[head] は伸ばしている途中の線で、[reach] まで伸びたら次の線へ移る。 */
  private class Trace(val star: Star, val pen: Pen, var reach: Float) {
    var head: Segment? = null
  }

  private val segments = ArrayList<Segment>()
  private var traces = emptyList<Trace>()

  /** [traces] の先頭から、描き始めた数。 */
  private var started = 0
  private val crowd = Crowd(plugin)

  /** 消し始めてからの tick 数。消していなければ -1。 */
  private var melting = -1

  val size
    get() = segments.count { it.entity != null }

  /**
   * 1 tick 進める。[rest] は星が次に送り直されるまでの tick 数で、[updated] なら今送り直した。
   *
   * [scene] は今から何 tick か後の空。
   */
  fun tick(rest: Int, updated: Boolean, scene: (Int) -> Show.Scene, audience: List<Player>) {
    val now = scene(0)
    val span = now.show.course.trails ?: return
    val melt = span.to - MELT * now.show.course.speed / 1200
    if (now.t >= melt) {
      if (segments.isNotEmpty()) melt()
    } else if (now.t >= span.from) {
      if (traces.isEmpty()) traces = traces()
      val before = started
      started = min(traces.size, started + START_PER_TICK)
      for ((i, trace) in traces.subList(0, started).withIndex()) {
        val head = trace.head
        if (head != null && head.waiting > 0) {
          if (--head.waiting == 0) stretch(trace, head, scene(rest), rest)
        } else if (updated || i >= before) extend(trace, now, scene(rest), rest)
      }
    }
    crowd.sync(audience, segments.map { it.entity })
  }

  private fun traces(): List<Trace> =
      Catalog.stars.map { s ->
        val pen = Pen.of(s)
        // 線を継ぎ足す時期が全部の星で重ならないようにする
        Trace(s, pen, pen.reach(s) * (.4f + .6f * Random.nextFloat()))
      }

  /** 跡の先を星の次の位置へ伸ばす。長くなっていたら、その終わりから新しい線を始める。 */
  private fun extend(trace: Trace, now: Show.Scene, next: Show.Scene, rest: Int) {
    val head = trace.head
    val toward = position(next, trace.star)
    if (head != null) {
      // 1回に伸びる分の半分より近づいたら、そこで区切る
      val step = toward?.distance(head.to) ?: 0f
      if (head.from.distance(head.to) + step / 2 < trace.reach) {
        stretch(trace, head, next, rest)
        return
      }
      trace.reach = trace.pen.reach(trace.star)
    }
    val from = head?.to ?: position(now, trace.star)
    trace.head =
        if (from == null || toward == null) null
        else Segment(from, from, spawn(from, toward, trace.pen)).also(segments::add)
  }

  /** 星が沈んでいれば、そこで描き終える。 */
  private fun stretch(trace: Trace, head: Segment, next: Show.Scene, rest: Int) {
    val to = position(next, trace.star)
    if (to == null) trace.head = null
    if (to == null || to.distance(head.to) < STILL) return
    head.to = to
    head.entity?.let {
      it.interpolationDelay = 0
      it.interpolationDuration = rest + Projector.LAG
      it.setTransformation(Projector.barAt(head.from, to, trace.pen.width))
    }
  }

  private fun spawn(at: Vector3f, toward: Vector3f, pen: Pen): TextDisplay =
      center.world.spawn(center, TextDisplay::class.java) { e ->
        e.isPersistent = false
        e.isVisibleByDefault = false
        e.addScoreboardTag(Projector.TAG)
        e.brightness = Display.Brightness(15, 15)
        e.billboard = Display.Billboard.FIXED
        e.text(Component.text(" "))
        e.backgroundColor = Color.fromARGB(pen.color)
        // 長さ0のうちから、進む向きへ向けておく
        e.setTransformation(Projector.barAt(at, at, pen.width, toward))
      }

  /** 古いものから順に薄くし、消えたものを片付ける。 */
  private fun melt() {
    melting++
    for (s in batch(melting)) {
      val e = s.entity ?: continue
      e.interpolationDelay = 0
      e.interpolationDuration = MELT_ONE
      e.backgroundColor = Color.fromARGB(0)
    }
    for (s in batch(melting - MELT_ONE - 2)) {
      s.entity?.remove()
      s.entity = null
    }
    if (size == 0) clear()
  }

  /** 描くのをやめ、残っている線をその場で消す。暗くしている間、毎 tick 呼ぶ。[left] は見えなくなるまでの tick。 */
  fun leave(left: Int) {
    val turn = Stage.FADE_OUT - 1 - left
    if (left <= 0 || turn !in 0 until LEAVE_SPREAD) return
    val each = max(1, (segments.size + LEAVE_SPREAD - 1) / LEAVE_SPREAD)
    val from = min(segments.size, turn * each)
    for (s in segments.subList(from, min(segments.size, from + each))) {
      val e = s.entity ?: continue
      e.interpolationDelay = 0
      e.interpolationDuration = left
      e.backgroundColor = Color.fromARGB(0)
    }
  }

  private fun batch(turn: Int): List<Segment> {
    if (turn < 0) return emptyList()
    val each = max(1, (segments.size + MELT_SPREAD - 1) / MELT_SPREAD)
    return segments.subList(min(segments.size, turn * each), min(segments.size, (turn + 1) * each))
  }

  fun clear() {
    segments.forEach { it.entity?.remove() }
    segments.clear()
    traces = emptyList()
    started = 0
    crowd.clear()
    melting = -1
  }

  companion object {
    /** 星のすぐ後ろ。 */
    private const val RADIUS = Projector.STAR + .1f

    /** 消し始めから消え終わるまで（tick）と、1本が薄くなる長さ・始まりのばらつき。 */
    private const val MELT_ONE = 40
    private const val MELT_SPREAD = 24
    private const val MELT = MELT_ONE + MELT_SPREAD + 4

    /** 途中でやめるとき、全部の線を消し始めるまで（tick）。 */
    private const val LEAVE_SPREAD = 6

    /** 描き始めに全部の星の線を一度に置くと重いので、1 tick に始める数を決める。明るい星から始まる。 */
    private const val START_PER_TICK = 80

    /** これより短い動きは送らない。 */
    private const val STILL = .002f

    /** 跡を描く位置。床の下にあるか、星が見えていなければ null。 */
    private fun position(scene: Show.Scene, s: Star): Vector3f? =
        Projector.position(scene, s)?.mul(RADIUS / Projector.STAR)
  }
}
