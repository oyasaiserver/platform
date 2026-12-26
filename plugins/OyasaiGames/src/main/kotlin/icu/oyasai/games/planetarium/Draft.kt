package icu.oyasai.games.planetarium

import kotlin.math.cos
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.joml.Vector3f

/** 描いている途中の星座。直前に選んだ星から、次に選んだ星へ線を足していく。操作は星を選ぶことだけ。 */
class Draft {
  enum class Step(val message: String) {
    STARTED("ここから結ぶ"),
    DRAWN(""),
    /** 引いたばかりの線を戻った。 */
    UNDONE("1本戻しました"),
    /** もう線のある所をたどった。枝分かれに使う。 */
    MOVED("ここから枝分かれ"),
    /** 同じ星をもう一度選んだ。次は離れた所から描ける。 */
    LIFTED("始点を外しました　次の星から描き始めます"),
    TOO_FAR("遠すぎて結べません"),
    FULL("線は${Drawing.MOST_LINES}本まで　しゃがみ+左クリックで完成"),
  }

  private val drawn = ArrayList<Pair<Star, Star>>()

  val lines: List<Pair<Star, Star>>
    get() = drawn

  /** 次の線の始まり。 */
  var cursor: Star? = null
    private set

  fun connect(star: Star): Step {
    val from = cursor
    return when {
      from == null -> Step.STARTED.also { cursor = star }
      from === star -> Step.LIFTED.also { cursor = null }
      drawn.lastOrNull()?.let { (a, b) -> a === star && b === from } == true -> {
        drawn.removeLast()
        cursor = star
        Step.UNDONE
      }
      drawn.any { (a, b) -> a === from && b === star || a === star && b === from } ->
          Step.MOVED.also { cursor = star }
      drawn.size >= Drawing.MOST_LINES -> Step.FULL
      from.direction.dot(star.direction) < FARTHEST -> Step.TOO_FAR
      else -> {
        drawn += from to star
        cursor = star
        Step.DRAWN
      }
    }
  }

  fun finish(player: Player, name: String, now: Long) =
      Drawing(player.uniqueId, player.name, name, drawn.map { (a, b) -> a.id to b.id }, now)

  /** 描いている所の、中ほどの向き。 */
  val middle: Vector3f?
    get() {
      val at = drawn.flatMap { listOf(it.first, it.second) } + listOfNotNull(cursor)
      if (at.isEmpty()) return null
      return at.fold(Vector3f()) { sum, s -> sum.add(s.direction) }.normalize()
    }

  private companion object {
    /** 線1本の長さの上限（45度）。長い線は客席に近づき、ほかの星座にも重なる。 */
    val FARTHEST = cos(Math.toRadians(45.0)).toFloat()
  }
}

/** [Draft] を、描いている本人にだけ見せる。 */
class Sketch(private val plugin: Plugin, private val center: Location, private val owner: Player) {
  private val lines = HashMap<Pair<Star, Star>, Glow>()
  private var ring: Pair<Star, Glow>? = null
  private val leaving = ArrayList<Glow>()

  val size
    get() = lines.values.sumOf { it.size } + (ring?.second?.size ?: 0) + leaving.sumOf { it.size }

  fun tick(draft: Draft, scene: (Int) -> Show.Scene) {
    val gone = lines.keys - draft.lines.toSet()
    for (key in gone) lines.remove(key)?.let { leave(it) }
    for (key in draft.lines) if (key !in lines) lines[key] = glow(line(key))
    if (ring?.first !== draft.cursor) {
      ring?.second?.let { leave(it) }
      ring = draft.cursor?.let { it to glow(ring(it)) }
    }
    val audience = listOf(owner)
    for (g in lines.values) g.tick(scene, audience)
    ring?.second?.tick(scene, audience)
    leaving.removeIf { g -> (!g.tick(scene, audience)).also { if (it) g.remove() } }
  }

  /** 描き終わったので、その場で薄れて消える。消え終わったら false。 */
  fun leave(scene: (Int) -> Show.Scene): Boolean {
    (lines.values + listOfNotNull(ring?.second)).forEach(::leave)
    lines.clear()
    ring = null
    val audience = listOf(owner)
    leaving.removeIf { g -> (!g.tick(scene, audience)).also { if (it) g.remove() } }
    return leaving.isNotEmpty()
  }

  private fun leave(g: Glow) {
    g.release()
    leaving += g
  }

  private fun glow(parts: List<Glow.Part>) = Glow(plugin, center, FOREVER, FADE, parts)

  private fun line(ends: Pair<Star, Star>): List<Glow.Part> {
    val (a, b) = ends
    return listOf(
        Glow.Part(null, Exhibit.LINE, .75) { scene, _ ->
          Glow.line(scene, a.body, b.body, Exhibit.RADIUS, .07f)
        }
    ) +
        listOf(a, b).map {
          Glow.Part(null, Exhibit.DOT, .8) { scene, _ ->
            Exhibit.dot(Projector.direction(scene, it.body), .34f)
          }
        }
  }

  /** 次の線の始まりを囲む枠。 */
  private fun ring(star: Star) =
      List(4) { turn ->
        Glow.Part(null, Exhibit.DOT, .8) { scene, breath ->
          Projector.position(scene, star)?.let { Glow.side(it, turn, .7 * (1 + .1 * breath)) }
        }
      }

  fun clear() {
    (lines.values + listOfNotNull(ring?.second) + leaving).forEach(Glow::remove)
    lines.clear()
    leaving.clear()
    ring = null
  }

  private companion object {
    const val FOREVER = 1_000_000
    const val FADE = 6
  }
}
