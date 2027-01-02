package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.joml.Quaternionf
import org.joml.Vector2d
import org.joml.Vector3f

/** 専用の群れで天球を作り替える演目。時刻はすべて上映開始からの秒（speed を掛ける前）。 */
enum class Cosmos(val key: String) {
  HOLE("gargantua"),
  HISTORY("universe_history"),
  PILLARS("pillars_of_creation"),
  WEB("cosmic_web"),
  SUPERNOVA("supernova_pulsar"),
  BINARY("binary_sun"),
  COMET("comet_tails"),
  RINGS("ring_occultation"),
  SATURN("saturn_shadow"),
  JUPITER("jupiter_moons"),
  FLIGHT("relativistic_flight"),
  TRAPPIST("trappist_harmony");

  fun plan() =
      Swarm.Plan(
          0.0,
          when (this) {
            HOLE -> Gargantua.parts()
            HISTORY -> History.parts()
            PILLARS -> Pillars.parts()
            WEB -> CosmicWeb.parts()
            SUPERNOVA -> Supernova.parts()
            BINARY -> Binary.parts()
            COMET -> CometTails.parts()
            RINGS -> RingOccultation.parts()
            SATURN -> Saturn.parts()
            JUPITER -> Jupiter.parts()
            FLIGHT -> RelativisticFlight.parts()
            TRAPPIST -> TrappistHarmony.parts()
          },
          blended = true,
          swift = if (this == SUPERNOVA) Supernova.SWIFT else 0,
      )

  /** 星表の星の濃さ。 */
  fun stars(s: Double) =
      when (this) {
        HOLE -> 1 - ramp(s, 146.0, 157.0)
        HISTORY -> ramp(s, 41.0, 46.0) * (1 - ramp(s, 53.0, 59.0))
        PILLARS -> 1 - ramp(s, 24.0, 34.0) + ramp(s, 150.5, 157.0)
        WEB -> 1 - ramp(s, 12.0, 20.0) + ramp(s, 153.0, 159.0)
        SUPERNOVA ->
            1 - ramp(s, Supernova.FLASH, Supernova.FLASH + .4) +
                .5 * ramp(s, 44.0, 56.0) +
                .5 * ramp(s, 150.0, 160.0)
        BINARY -> (.35 + .65 * ramp(s, 34.0, 60.0)) * (1 - ramp(s, 161.0, 167.0))
        COMET -> 1 - .55 * ramp(s, 24.0, 60.0) + .55 * ramp(s, 108.0, 138.0)
        RINGS -> 1.0
        SATURN -> Saturn.stars(s)
        JUPITER -> Jupiter.stars(s)
        FLIGHT -> RelativisticFlight.stars(s)
        TRAPPIST -> TrappistHarmony.stars(s)
      }

  /** 星の名前の濃さ。爆発のあとの星雲や、星を隠す環に文字が重ならないように消しておく。 */
  fun names(s: Double) =
      when (this) {
        SUPERNOVA -> 1 - ramp(s, Supernova.FLASH - 2, Supernova.FLASH)
        RINGS -> 1 - ramp(s, 42.0, 48.0) + ramp(s, 150.0, 154.0)
        else -> 1.0
      }

  /** 天の川の明るさ。不透明な大判の板なので、形が崩れる前に消す。 */
  fun sky(s: Double) =
      when (this) {
        HOLE -> 1 - ramp(s, 3.0, 9.0)
        HISTORY -> ramp(s, 42.0, 47.0) * (1 - ramp(s, 52.0, 56.0))
        PILLARS -> 1 - ramp(s, 15.0, 23.0) + ramp(s, 152.0, 159.0)
        WEB -> 1 - ramp(s, 9.0, 15.0) + ramp(s, 154.0, 161.0)
        SUPERNOVA -> 1 - ramp(s, 9.0, 18.0) + ramp(s, 154.0, 167.0)
        BINARY,
        COMET,
        RINGS,
        SATURN,
        JUPITER,
        FLIGHT,
        TRAPPIST -> .0
      }

  /** 向き [p] にある星表の星 [star] が、手前の光にどれだけ紛れずに残るか。 */
  fun veil(star: Star, p: Vector3f, s: Double) =
      when (this) {
        HOLE -> Gargantua.veil(p, s)
        // 爆発した星は、もう戻らない
        SUPERNOVA -> if (star === Supernova.star) 1 - ramp(s, 6.0, 9.0) else 1.0
        BINARY -> Binary.veil(p, s)
        RINGS -> RingOccultation.veil(p, s)
        SATURN -> Saturn.veil(p, s)
        JUPITER -> Jupiter.veil(p, s)
        FLIGHT -> RelativisticFlight.veil(p, s)
        TRAPPIST -> TrappistHarmony.veil(p, s)
        else -> 1.0
      }

  /** 星の見える向きを、進み方や重さで変える演目か。 */
  val bends
    get() = this == HOLE || this == FLIGHT

  /** 向き [p] から来るはずの星の光が、実際に見える向き。 */
  fun bend(p: Vector3f, s: Double) =
      when (this) {
        HOLE -> Gargantua.lens(p, s)
        FLIGHT -> RelativisticFlight.lens(p, s)
        else -> p
      }
}

/** 折れ点（秒, 値）を通る、行き過ぎない滑らかな値。 */
internal class Curve(private vararg val keys: Pair<Double, Double>) {
  private val list = keys.asList()

  operator fun invoke(s: Double) = interpolate(list, s, { it.first }) { it.second }
}

internal fun ramp(s: Double, start: Double, end: Double): Double {
  val u = Show.clamp((s - start) / (end - start))
  return u * u * (3 - 2 * u)
}

/** [at] を中心に、幅 [width] で現れて消える山。 */
internal fun bell(s: Double, at: Double, width: Double) =
    exp(-(s - at) * (s - at) / (width * width))

internal fun mixColor(a: Int, b: Int, f: Double): Int {
  val u = Show.clamp(f)
  fun component(k: Int): Int {
    val x = (a shr k) and 255
    return (x + (((b shr k) and 255) - x) * u).roundToInt() shl k
  }
  return component(16) or component(8) or component(0)
}

/** 値と色の組を並べた色の帯。 */
internal class Palette(private vararg val stops: Pair<Double, Int>) {
  operator fun invoke(v: Double): Int {
    val i = stops.indexOfFirst { v < it.first }
    if (i == 0) return stops[0].second
    if (i < 0) return stops.last().second
    val (a, b) = stops[i - 1] to stops[i]
    return mixColor(a.second, b.second, (v - a.first) / (b.first - a.first))
  }
}

/** 南の高さ [height]（度）で空に接する平面。x は東、y は上へ向かい、中心から見た向きに置き直す。 */
internal class Sheet(height: Double) {
  private val h = Math.toRadians(height)
  private val ahead = Sky.horizontal(180.0, height)
  private val up = Vector3f(0f, cos(h).toFloat(), -sin(h).toFloat())

  /** 平面の点 [q] の、中心から [radius] の位置。 */
  fun at(q: Vector2d, radius: Double = 1.0): Vector3f =
      Vector3f(up)
          .mul(q.y.toFloat())
          .add(q.x.toFloat(), 0f, 0f)
          .add(ahead)
          .normalize(radius.toFloat())
}

/** 両端の細い光。太いひし形に見えないよう、幅は長さの [slim] 分の1までにする。 */
internal fun ray(
    a: Vector3f,
    b: Vector3f,
    width: Double,
    color: Int,
    light: Double,
    slim: Double = 5.0,
) =
    Swarm.Pose(
        Cut.needleAt(a, b, min(width, a.distance(b) / slim).toFloat()),
        Swarm.argb(color, light),
    )

/** にじんだ楕円の1枚。長径を [along] に沿わせる。[turn] を散らして重ねると角が消える。 */
internal fun glow(
    at: Vector3f,
    along: Vector3f,
    length: Double,
    width: Double,
    turn: Double,
    color: Int,
    light: Double,
) =
    Swarm.Pose(
        Cut.ellipse(length, width, turn).at(at, Sky.facing(at, along)),
        Swarm.argb(color, light),
    )

internal val LEVEL_X = Vector3f(-1f, 0f, 0f)

/** 小さな点。四角い角が目立たない大きさで使う。 */
internal fun dot(at: Vector3f, side: Double, color: Int, light: Double, turn: Double = .0) =
    glow(at, LEVEL_X, side * sqrt(2.0), side * sqrt(2.0), turn, color, light)

/**
 * 明るい星1つを作る [LAYERS] 枚の [layer] 枚目。白い芯、回しながら重ねた淡いにじみ、縦横の細い光条。
 *
 * [size] は芯の直径、[flare] は光条の長さ（芯の何倍か）。
 */
internal fun sparkle(
    at: Vector3f,
    layer: Int,
    size: Double,
    color: Int,
    light: Double,
    flare: Double = 9.0,
): Swarm.Pose? {
  if (light <= .01) return null
  // 奥から順に、淡いにじみ・光条・芯を重ねる
  val p = Vector3f(at).mul(1 + .0009f * (LAYERS - layer))
  return when (layer) {
    0,
    1,
    2 -> glow(p, LEVEL_X, size * 6.4, size * 6.4, layer * PI / 6, color, light * .05)
    3,
    4 -> glow(p, LEVEL_X, size * 3.0, size * 3.0, .4 + layer * PI / 4, color, light * .14)
    5,
    6 -> {
      val turn = if (layer == 5) 0f else (PI / 2).toFloat()
      val facing: Quaternionf = Sky.facing(p, LEVEL_X).rotateZ(turn)
      Swarm.Pose(
          Cut.needle(size * flare, max(.035, size * .22)).at(p, facing),
          Swarm.argb(mixColor(color, 0xFFFFFF, .45), light * .62),
      )
    }
    else ->
        glow(
            p,
            LEVEL_X,
            size * 1.25,
            size * 1.25,
            layer * PI / 4,
            mixColor(color, 0xFFFFFF, .8),
            light * if (layer == 7) .95 else .7,
        )
  }
}

/** [sparkle] の枚数。 */
internal const val LAYERS = 9

/** 床より下と、地平線のすぐ上でなじませる濃さ。透ける板は床も突き抜けて見えるため。 */
internal fun aboveFloor(p: Vector3f) = ramp(p.y.toDouble(), -2.2, 1.6)
