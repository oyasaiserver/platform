package icu.oyasai.games.planetarium

import icu.oyasai.games.planetarium.Glow.Part
import kotlin.math.min
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.joml.Quaternionf
import org.joml.Vector3f

/** みんなが描いた星座を、数個ずつ順番に浮かべる。 */
class Exhibit(
    private val plugin: Plugin,
    private val center: Location,
) {
  private class Shown(val drawing: Drawing, val glow: Glow)

  private val shown = ArrayList<Shown>()

  /** この上映で浮かべた回数。 */
  private val counts = HashMap<Drawing, Int>()
  private val chord = Chord()
  private var tick = 0
  private var next = FIRST

  val size
    get() = shown.sumOf { it.glow.size }

  val names
    get() = shown.map { it.drawing.name }

  /** 1 tick 進める。[rank] が小さいものを優先する。[busy] は、誰かが描いている最中の向き（赤道座標）で、その近くには出さない。 */
  fun tick(
      scene: (Int) -> Show.Scene,
      audience: List<Player>,
      drawings: Collection<Drawing>,
      busy: List<Vector3f>,
      rank: (Drawing) -> Int,
  ) {
    tick++
    chord.tick(audience, VOLUME)
    // 描き直したり消したりしたものは、出ていても消す
    for (s in shown) if (!s.glow.fading && s.drawing !in drawings) s.glow.release()
    shown.removeIf { s -> (!s.glow.tick(scene, audience)).also { if (it) s.glow.remove() } }
    if (tick < next || shown.size >= MOST) return
    next = tick + GAP
    val (now, later) = scene(0) to scene(LIFE)
    fun high(d: Drawing, at: Show.Scene) = at.rotation.transform(Vector3f(d.middle)).y > LOWEST
    val chosen =
        drawings
            .filter { d ->
              d.segments.isNotEmpty() &&
                  high(d, now) &&
                  high(d, later) &&
                  shown.none { it.drawing === d || near(it.drawing.middle, d.middle) } &&
                  busy.none { near(it, d.middle) }
            }
            .minWithOrNull(compareBy({ counts[it] ?: 0 }, rank, Drawing::at)) ?: return
    show(chosen, LIFE, .62)
  }

  /** できたばかりの星座を、和音と一緒に全員へ見せる。 */
  fun reveal(d: Drawing, scene: Show.Scene) {
    for (s in shown) if (s.drawing.author == d.author || near(s.drawing.middle, d.middle))
        s.glow.release()
    show(d, LONG, .95)
    val from = scene.rotation.transform(Vector3f(d.middle))
    chord.play(CHORD, from, 2, 5)
  }

  private fun show(d: Drawing, life: Int, alpha: Double) {
    counts.merge(d, 1, Int::plus)
    shown += Shown(d, Glow(plugin, center, life, FADE, parts(d, alpha)))
  }

  private fun near(a: Vector3f, b: Vector3f) = a.dot(b) > APART

  /** 線・線の端の小さな光・名前・作者。 */
  private fun parts(d: Drawing, alpha: Double): List<Part> {
    val lines =
        d.segments.map { (a, b) ->
          Part(null, LINE, alpha * .8) { scene, _ -> Glow.line(scene, a, b, RADIUS, .06f) }
        }
    val dots =
        d.corners.map { b ->
          Part(null, DOT, alpha * .8) { scene, _ -> dot(Projector.direction(scene, b), .3f) }
        }
    fun text(text: String, color: Int, scale: Float, below: Float, alpha: Double) =
        Part(Component.text(text), color, alpha) { scene, _ ->
          val at = scene.rotation.transform(Vector3f(d.middle)).mul(Projector.LABEL)
          val plain = Projector.textAt(at, 0f, 0f, scale)
          // 図形のいちばん下の角より下に書く
          val down = plain.leftRotation.transform(Vector3f(0f, -1f, 0f))
          val lowest =
              d.corners.maxOf {
                Projector.direction(scene, it).mul(Projector.LABEL).sub(at).dot(down)
              }
          // 広い星座では、図形から離れすぎない所で止める
          val y = -(lowest.coerceIn(0f, LOWEST_NAME) + below)
          if (Projector.isBelowFloor(at.y, 1f)) null else Projector.textAt(at, 0f, y, scale)
        }
    return lines +
        dots +
        text(d.name, NAME, 3.2f, 1.35f, min(1.0, alpha * 1.4)) +
        text("作　${d.owner}", OWNER, 1.9f, 1.95f, min(1.0, alpha * 1.1))
  }

  fun clear() {
    shown.forEach { it.glow.remove() }
    shown.clear()
    counts.clear()
    chord.clear()
    tick = 0
    next = FIRST
  }

  companion object {
    /** 同時に浮かべる数。 */
    const val MOST = 4

    /** 最初のひとつまでと、次を浮かべるまで（tick）。 */
    private const val FIRST = 200
    const val GAP = 80

    /** 浮かべておく長さ。できたばかりのものは長く見せる。 */
    private const val LIFE = 300
    private const val LONG = 460
    private const val FADE = 40

    /** 高さ20度の sin。沈みかけのものは選ばない。 */
    private const val LOWEST = .34f

    /** これ（cos 38°）より近いものは、同時に出さない。 */
    private const val APART = .79f
    private const val VOLUME = 1.4f

    /** 名前を、星座の中ほどからどこまで下げるか（ブロック）。 */
    private const val LOWEST_NAME = 8f

    /** ド・ミ・ソ・上のド。 */
    private val CHORD =
        listOf(1.0, Pointing.SCALE[2], Pointing.SCALE[3], 2.0).map {
          (Pointing.ROOT * it).toFloat()
        }
    const val RADIUS = Projector.LINE - .12f
    const val LINE = 0xF2D79A
    const val DOT = 0xFFF0C8
    private const val NAME = 0xFFE7B0
    private const val OWNER = 0xC9D4E6

    /** 星の後ろに置く、ひし形の光。[p] はゲーム内の向き。 */
    fun dot(p: Vector3f, size: Float) =
        if (Projector.isBelowFloor(p.y * RADIUS, 0f)) null
        else
            Projector.plateAt(
                Vector3f(p).mul(RADIUS - .02f),
                Quaternionf(Sky.facing(p, Sky.level(p))).rotateZ(QUARTER),
                size,
                size,
            )

    private const val QUARTER = (Math.PI / 4).toFloat()
  }
}
