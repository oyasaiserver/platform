package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.pow
import kotlin.random.Random
import org.joml.Quaternionf
import org.joml.Vector3f

/** 天の川の外にある銀河。位置・明るさ・縦横比は実際の表のもので、小さいものは見えるように大きく描く。傾きの向きは表にないので乱数で決める。 */
object Galaxies {
  /** 表の1行。[length] は長径（度）、[ratio] は短径の割合。 */
  class Galaxy(
      val direction: Vector3f,
      val magnitude: Double,
      val length: Double,
      val ratio: Double,
  )

  val all: List<Galaxy> by lazy {
    Catalog.rows("galaxies.csv").map { r ->
      val (ra, dec, magnitude, length, ratio) = r.map(String::toDouble)
      Galaxy(Sky.equatorial(ra, dec), magnitude, length / 60, ratio)
    }
  }

  /** 明るい順に灯すときの、[galaxy] 1つの濃さ。[level] が1で全部そろう。 */
  fun light(galaxy: Galaxy, level: Double) =
      Show.clamp(
          (level * (FAINTEST + 1.5 - BRIGHTEST) + BRIGHTEST - max(galaxy.magnitude, BRIGHTEST)) /
              1.5
      )

  /** 銀河ごとに組にした板。 */
  fun parts(): List<List<Swarm.Part>> {
    val random = Random(31)
    return all.map { g ->
      val tilt = random.nextDouble(PI)
      val shown = shown(g)
      val ratio = g.ratio.coerceIn(.22, .9)
      val color = if (random.nextDouble() < .35) 0xFFE6C4 else 0xC4D6FF
      val bright = Show.clamp(1.15 - (g.magnitude - 7) * .1).coerceAtLeast(.55)
      // 外側の淡い広がりから、中心の明るい芯まで。大きく見えるものほど重ねる
      val rings = if (shown > 1.4) 6 else if (g.magnitude < 10.5) 3 else 2
      (0 until rings).map { k ->
        val size = 1.0 - .7 * k / (rings - 1)
        val alpha =
            bright * (if (rings > 3) .2 + .34 * k / (rings - 1) else .34 + .5 * k / (rings - 1))
        val length = Math.toRadians(shown * size) * RADIUS
        // 少しずつ回して重ね、角を目立たなくする
        val cut = Cut.ellipse(length, length * ratio, k * PI / 2 / rings)
        val facing = Sky.facing(g.direction, POLE).rotateZ(tilt.toFloat())
        val at = Vector3f(g.direction).mul(RADIUS - .02f * k)
        Swarm.Part { scene -> pose(scene, g, cut, at, facing, color, alpha) }
      }
    }
  }

  /** 描く長径（度）。実物は多くが0.2度に満たないので、明るさに応じて広げる。 */
  fun shown(g: Galaxy) =
      (g.length * 1.8).coerceIn(.8 + .25 * (FAINTEST - g.magnitude).coerceIn(0.0, 4.0).pow(.8), 7.0)

  private fun pose(
      scene: Show.Scene,
      g: Galaxy,
      cut: Cut,
      at: Vector3f,
      facing: Quaternionf,
      color: Int,
      alpha: Double,
  ): Swarm.Pose? {
    if (scene.galaxies <= 0) return null
    val p = scene.rotation.transform(Vector3f(at))
    if (Projector.isBelowFloor(p.y, 1f)) return null
    val light = light(g, scene.galaxies) * Show.clamp((scene.limitingMagnitude - 3) / 2)
    return Swarm.Pose(
        cut.at(p, Quaternionf(scene.rotation).mul(facing)),
        Swarm.argb(color, alpha * light),
    )
  }

  /** 天の川の手前、星と線の奥。 */
  private const val RADIUS = 21.9f
  private const val BRIGHTEST = 3.0
  private const val FAINTEST = 12.0
  private val POLE = Vector3f(0f, 0f, 1f)
}
