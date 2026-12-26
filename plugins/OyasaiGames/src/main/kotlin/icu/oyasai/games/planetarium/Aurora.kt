package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan
import kotlin.random.Random
import org.joml.Vector3f

/**
 * オーロラ。磁力線に沿って立つ細い光の柱を並べ、数枚のカーテンにする。
 *
 * 地上から見上げる立体のまま計算する。長さは下端の高さ（約100km）を1とする。遠くのカーテンは低い空の弧に、頭上のものは真上へ集まる光の筋（コロナ）に見える。
 */
object Aurora {
  /** 時刻 [at] の姿。[light] は明るさ（0〜1）、[rise] は0で北の低い空、1で頭上。 */
  class Key(val at: Double, val light: Double, val rise: Double)

  /** カーテン1枚。[far]・[near] は、低い空にあるときと頭上に来たときの、北への距離。[from] より明るくなると灯る。 */
  private class Curtain(val far: Double, val near: Double, val from: Double, val phase: Double)

  /** 柱の中の1枚。高さの割合 [low] から [high] まで。[width] は隣の柱との間隔の何倍か。 */
  private class Layer(
      val low: Double,
      val high: Double,
      val color: Int,
      val alpha: Double,
      val width: Double,
  )

  private val CURTAINS =
      listOf(
          Curtain(6.5, .75, .0, 0.0),
          Curtain(8.5, -.12, .3, 2.1),
          Curtain(12.0, -.95, .55, 4.4),
      )

  // 両端の細い形を何枚も重ね、下のふちは鮮やかな緑、上へ行くほど淡い青緑から赤紫へ溶かす
  private val LAYERS =
      listOf(
          Layer(-.02, .30, 0x35E892, .21, 4.4),
          Layer(-.12, .62, 0x3FE0A0, .15, 5.2),
          Layer(.05, 1.0, 0x4AA8B4, .11, 4.4),
          Layer(.30, 1.45, 0x9048B8, .13, 3.8),
      )

  /** 静かな弧の1段。高さ [height] を中心に、[thick] の厚みでにじませる（柱の高さと同じ単位）。 */
  private class Band(val height: Double, val thick: Double, val color: Int, val alpha: Double)

  // 下のふちは締まって明るく、上へ淡く広がる
  private val BANDS =
      listOf(
          Band(.05, .22, 0x35E892, .20),
          Band(.16, .42, 0x35E892, .17),
          Band(.36, .75, 0x3FDCA0, .12),
          Band(.75, 1.2, 0x468FA0, .07),
      )

  /** 弧1段の板の数と、1枚が隣の何枚分に重なるか。 */
  private const val PIECES = 60
  private const val OVERLAP = 7.0

  /** カーテン1枚の柱の数。 */
  private const val RAYS = 230

  /** カーテンの見える幅の半分（度）。 */
  private const val SPREAD = 80.0

  /** 磁力線の傾き。上へ行くほど南へ寄る（北極圏の伏角は約78度）。 */
  private const val TILT = .21
  /** 天井の外まで離して置く。奥行きを比べずに描くものは、クライアントが遠い順に描くので、長い板でも必ず星の名前より後ろになる。 */
  private const val RADIUS = 30f

  /** 柱の長さは、幅の何倍以上か。 */
  private const val SLIM = 6.0

  /** 真上に来た柱の場合。 */
  private const val ROUND = 2.2
  private const val FAINTEST = .02

  fun parts(seed: Int = 7): List<Swarm.Part> {
    val random = Random(seed)
    val arcs =
        CURTAINS.take(2).withIndex().flatMap { (c, curtain) ->
          BANDS.withIndex().flatMap { (k, band) ->
            (0 until PIECES).map { i ->
              val u = (i + random.nextDouble()) / PIECES * 2 - 1
              val radius = RADIUS + .2f - .2f * c - .03f * k - .01f * (i % 3)
              Swarm.Part { arc(it, curtain, u, band, radius) }
            }
          }
        }
    return arcs +
        CURTAINS.withIndex().flatMap { (c, curtain) ->
          (0 until RAYS).flatMap { i ->
            val u = (i + .5 + random.nextDouble(-.35, .35)) / RAYS * 2 - 1
            val tall = random.nextDouble(.7, 1.45)
            val beat = random.nextDouble(2 * PI)
            LAYERS.withIndex().map { (k, layer) ->
              // 隣どうしと重なりがちらつかないよう、奥行きをずらす
              val radius = RADIUS - .22f * c - .06f * k - .02f * (i % 3)
              // 下のふちが鋸の歯にならないよう、下端をばらけさせてにじませる
              val low = layer.low + random.nextDouble(-.12, .10)
              val high = layer.high * random.nextDouble(.82, 1.18)
              Swarm.Part { pose(it, curtain, u, tall, beat, layer, low, high, radius) }
            }
          }
        }
  }

  private fun pose(
      scene: Show.Scene,
      curtain: Curtain,
      u: Double,
      tall: Double,
      beat: Double,
      layer: Layer,
      low: Double,
      high: Double,
      radius: Float,
  ): Swarm.Pose? {
    val aurora = scene.aurora ?: return null
    val lit = Show.clamp((aurora.light - curtain.from) / .35)
    if (lit <= 0) return null
    val s = scene.seconds
    val p = u * PI
    val f = curtain.phase
    val (x, z) = foot(aurora, curtain, u, s)

    // 明るさは、カーテンの上を走る波と、柱ごとの細かいゆらぎ。低い空の弧は静かで、昇るほど激しくなる
    val wild = .3 + .7 * Show.clamp(aurora.rise * 2)
    val waves =
        .5 +
            .28 * sin(3.7 * p - 1.15 * s + f) +
            .22 * sin(7.9 * p + 1.7 * s + 3 * f) +
            .12 * sin(17.0 * p - 2.6 * s)
    val run = .7 + (waves - .7) * wild
    val flicker = .82 + .18 * sin(1.9 * s + beat)
    val ends = Show.clamp((1 - u * u) * 3.2)
    // 低い空では弧のほうが主役で、柱は昇るにつれて立ってくる
    val grown = Show.clamp(aurora.rise * 2.6)
    val light = lit * aurora.light.pow(.6) * ends * (.22 + .78 * Show.clamp(run)) * flicker * grown
    // 薄すぎる柱は、弧の前に影のように見えるだけなので出さない
    if (layer.alpha * light < FAINTEST) return null
    val height = 1.9 * tall * (.65 + .5 * Show.clamp(run))

    fun at(share: Double): Vector3f {
      val h = share * height
      return Vector3f(x.toFloat(), (1 + h).toFloat(), (-z + TILT * h).toFloat()).normalize()
    }
    val foot = at(low)
    // 真上に近い柱は縦に縮んで、1枚ずつの先端が歯のように並ぶ。太く淡くして、隣と溶け合わせる
    val overhead = Show.clamp((foot.y - .80) / .17)
    val (a, b) = foot to at(high)
    if (Projector.isBelowFloor(maxOf(a.y, b.y) * radius, 0f)) return null
    val gap = Math.toRadians(2 * SPREAD / RAYS)
    a.mul(radius)
    b.mul(radius)
    // 真上では短く見えるので、幅も合わせて細くする
    val slim = SLIM - (SLIM - ROUND) * overhead
    val width = min(radius * gap * layer.width * (1 + overhead), a.distance(b) / slim).toFloat()
    return Swarm.Pose(
        Cut.needleAt(a, b, width),
        Swarm.argb(layer.color, layer.alpha * light * (1 - .62 * overhead)),
    )
  }

  /** カーテンの足元。東への距離と北への距離。大きなうねりに、細かいひだを重ねる。[folded] を切るとひだを付けない。 */
  private fun foot(
      aurora: Key,
      curtain: Curtain,
      u: Double,
      s: Double,
      folded: Boolean = true,
  ): Pair<Double, Double> {
    val p = u * PI
    val f = curtain.phase
    val north = sinh(asinh(curtain.far) + (asinh(curtain.near) - asinh(curtain.far)) * aurora.rise)
    val scale = hypot(north, 1.0)
    val wave =
        .20 * sin(1.7 * p + .21 * s + f) +
            .10 * sin(4.3 * p - .37 * s + 2 * f) +
            (if (folded) .035 * sin(10.7 * p + .8 * s) else .0)
    val fold =
        if (folded) .09 * sin(3.1 * p + .29 * s + f) + .035 * sin(8.3 * p - .55 * s + f) else .0
    return scale * (tan(Math.toRadians(u * SPREAD)) + fold) to north + scale * wave
  }

  /** 低い空の、静かな弧。柱が立つにつれて消える。横長の板をひだなしで等間隔に重ね、なめらかな帯にする。 */
  private fun arc(
      scene: Show.Scene,
      curtain: Curtain,
      u: Double,
      band: Band,
      radius: Float,
  ): Swarm.Pose? {
    val aurora = scene.aurora ?: return null
    val quiet = Show.clamp(1 - aurora.rise / .55)
    val lit = Show.clamp((aurora.light - curtain.from) / .35)
    if (quiet <= 0 || lit <= 0) return null
    val s = scene.seconds
    fun at(u: Double): Vector3f {
      val (x, z) = foot(aurora, curtain, u.coerceIn(-.99, .99), s, folded = false)
      return Vector3f(x.toFloat(), (1 + band.height).toFloat(), (-z).toFloat())
    }
    val half = OVERLAP / PIECES
    val middle = at(u)
    val (a, b) = at(u - half).normalize(radius) to at(u + half).normalize(radius)
    val ends = Show.clamp((1 - u * u) * 2)
    val glow = .8 + .2 * sin(2.6 * u * PI - .7 * s + curtain.phase)
    // ひし形は面積が半分なので、厚みを倍に取る
    val width = min(2 * band.thick / middle.length() * radius, a.distance(b) / 2.5)
    return Swarm.Pose(
        Cut.needleAt(a, b, width.toFloat()),
        Swarm.argb(band.color, band.alpha * quiet * lit * ends * glow * aurora.light.pow(.4)),
    )
  }
}
