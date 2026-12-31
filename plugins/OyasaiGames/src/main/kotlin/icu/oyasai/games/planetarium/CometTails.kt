package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import org.joml.Vector2d
import org.joml.Vector3f

/**
 * 太陽を回る彗星と、性質の違うふたつの尾。青いイオンの尾は太陽の反対へまっすぐ伸び、金色のちりの尾は通ってきた側へ曲がって広がる。
 *
 * 形は見え方をまねた模式図で、実在の彗星の位置や軌道ではない。太陽の目印も演出用の板で、星表の太陽とは別のもの。
 */
internal object CometTails {
  private val sheet = Sheet(40.0)
  private val SUN = Vector2d(.0, -.32)

  private val x =
      Curve(
          .0 to .86,
          24.0 to .63,
          48.0 to .32,
          72.0 to .0,
          96.0 to -.32,
          120.0 to -.63,
          144.0 to -.86,
      )
  private val y =
      Curve(
          .0 to -.16,
          24.0 to -.09,
          48.0 to .02,
          72.0 to .06,
          96.0 to .02,
          120.0 to -.09,
          144.0 to -.16,
      )
  private val length =
      Curve(
          .0 to .05,
          24.0 to .24,
          48.0 to .84,
          72.0 to 1.80,
          96.0 to 1.24,
          120.0 to .42,
          144.0 to .04,
      )

  /** ある時刻の頭と尾の向き。同じ時刻の板で使い回す。 */
  private class Frame(val s: Double) {
    val head = Vector2d(x(s), y(s))
    val away: Vector2d = Vector2d(head).sub(SUN).normalize()
    val reach = length(s)

    /** 扇の開き。終わりへ向かって細くする。 */
    val fan = 1 - .6 * ramp(s, 104.0, 126.0)

    /** イオンの尾の、根元から [u]（0〜1）・横へ [v]（-1〜1）の点。 */
    fun ion(u: Double, v: Double): Vector2d {
      val side = ION_WIDTH * reach * u * v
      return Vector2d(
          head.x + reach * u * away.x + side * away.y,
          head.y + reach * u * away.y - side * away.x,
      )
    }

    /** ちりの尾の、根元から [u]（0〜1）・横へ [v]（-1〜1）の点。 */
    fun dust(u: Double, v: Double): Vector2d {
      val (out, back) = .75 * u to .40 * u * u
      // 中心線に直角な向きへ広げる
      val (dx, dy) = .75 * away.x + .80 * u * away.y to .75 * away.y - .80 * u * away.x
      val side = DUST_WIDTH * u * v * fan / hypot(dx, dy)
      return Vector2d(
          head.x + reach * (out * away.x + back * away.y + side * dy),
          head.y + reach * (out * away.y - back * away.x - side * dx),
      )
    }
  }

  @Volatile private var last: Frame? = null

  private fun frame(s: Double): Frame = last?.takeIf { it.s == s } ?: Frame(s).also { last = it }

  /** 頭の向き。 */
  fun head(s: Double) = sheet.at(frame(s).head)

  /** 青い尾の中心線の、根元から [u]（0〜1）の向き。 */
  fun ion(s: Double, u: Double) = sheet.at(frame(s).ion(u, .0))

  /** 金色の尾の中心線の、根元から [u]（0〜1）の向き。 */
  fun dust(s: Double, u: Double) = sheet.at(frame(s).dust(u, .0))

  /** 尾の横幅。長さと、根元からの割合に比例する。 */
  private const val ION_WIDTH = .018
  private const val DUST_WIDTH = .10

  private const val BLUE = 0x82D9FF
  private const val GOLD = 0xFFD28C

  private const val IONS = 14
  private const val DUSTS = 18
  private const val PIECES = 80
  private const val GRAINS = 512
  private const val COMA = 8

  // 頭と尾が端の席からも離れて見えないよう、奥行きの差は小さくする
  private const val CORE = 26.6
  private const val ION = 27.0
  private const val GRAIN = 27.2
  private const val DUST = 27.4

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_986)
    val head =
        List(COMA) { i -> Swarm.Part { coma(it.t * 60, i) } } +
            List(LAYERS) { i -> Swarm.Part { core(it.t * 60, i) } }
    val sun = List(LAYERS) { i -> Swarm.Part { sun(it.t * 60, i) } }
    // 1本の筋は同じ tick に送り、継ぎ目がずれないようにする
    val ions =
        List(IONS) { j ->
          val (v, phase) = 2.0 * j / (IONS - 1) - 1 to rng.nextDouble(2 * PI)
          List(PIECES) { k -> Swarm.Part { ion(it.t * 60, v, phase, k) } }
        }
    val dusts =
        List(DUSTS) { j ->
          val (v, grain) = 2.0 * j / (DUSTS - 1) - 1 to rng.nextDouble()
          List(PIECES) { k -> Swarm.Part { dust(it.t * 60, v, grain, k) } }
        }
    val grains =
        List(GRAINS) {
          val (phase, rate) = rng.nextDouble() to rng.nextDouble(.010, .022)
          val (v, keep, size) =
              Triple(rng.nextDouble(-1.0, 1.0), rng.nextDouble(), rng.nextDouble())
          listOf(Swarm.Part { grain(it.t * 60, phase, rate, v, keep, size) })
        }
    return listOf(head, sun) + ions + dusts + grains
  }

  private fun present(s: Double, start: Double, end: Double) =
      ramp(s, start, end) * (1 - ramp(s, 134.0, 141.0))

  private fun core(s: Double, layer: Int): Swarm.Pose? {
    val at = head(s).mul(CORE.toFloat())
    return sparkle(at, layer, .85, 0xDFFBF4, present(s, 1.0, 4.0) * aboveFloor(at), 3.6)
  }

  /** 頭を包む青緑のにじみ。 */
  private fun coma(s: Double, i: Int): Swarm.Pose? {
    val at = head(s).mul((CORE + .1 + .01 * i).toFloat())
    val light = present(s, 2.0, 12.0) * aboveFloor(at)
    if (light <= .01) return null
    val size = (1.4 + 2.6 * ramp(s, 3.0, 22.0)) * (.35 + .65 * i / (COMA - 1))
    return glow(at, LEVEL_X, size, size, i * PI / COMA, 0x5FE3C6, .08 * light)
  }

  private fun sun(s: Double, layer: Int): Swarm.Pose? {
    val at = sheet.at(SUN).mul(CORE.toFloat())
    return sparkle(at, layer, 1.0, 0xFFB038, present(s, 8.0, 14.0) * aboveFloor(at), 3.0)
  }

  /** 尾の [k] 番目の区切りの両端。隣と重ねて、細い両端が切れ目に見えないようにする。 */
  private inline fun piece(k: Int, radius: Double, at: (Double) -> Vector2d) =
      Pair(
          sheet.at(at(((k - .7) / PIECES).coerceAtLeast(.0)), radius),
          sheet.at(at(((k + 1.7) / PIECES).coerceAtMost(1.0)), radius),
      )

  private fun ion(s: Double, v: Double, phase: Double, k: Int): Swarm.Pose? {
    val on = ramp(s, 6.0, 16.0) * (1 - ramp(s, 120.0, 136.0))
    if (on <= 0) return null
    val f = frame(s)
    val u = (k + .5) / PIECES
    // 糸はゆるく波打ち、明るい所が先へ流れる
    val (a, b) = piece(k, ION) { f.ion(it, .82 * v + .18 * sin(9 * it - .5 * s + phase)) }
    val flow = .78 + .22 * sin(16 * u - 1.1 * s + phase)
    val light = .55 * on * (1 - u).pow(.7) * flow * (1 - .45 * v * v) * floor(a, b)
    return if (light <= .008) null
    else ray(a, b, .11, mixColor(BLUE, 0xFFFFFF, .45 * (1 - u).pow(6)), light, 4.0)
  }

  private fun dust(s: Double, v: Double, grain: Double, k: Int): Swarm.Pose? {
    val u = (k + .5) / PIECES
    // 根元から先へ開く
    val on = ramp(s, 22 + 7 * u, 29 + 7 * u) * (1 - ramp(s, 112.0, 130.0))
    if (on <= 0) return null
    val f = frame(s)
    val (a, b) = piece(k, DUST) { f.dust(it, v) }
    val light = .36 * on * (1 - u).pow(.8) * (1 - .6 * v * v) * (.75 + .25 * grain) * floor(a, b)
    return if (light <= .008) null
    else ray(a, b, .10 + .28 * u, mixColor(GOLD, 0xFFFFFF, .35 * (1 - u).pow(5)), light, 2.6)
  }

  /** 扇の中を先へ流れるちり。先へ行くほど残る粒が減る。 */
  private fun grain(
      s: Double,
      phase: Double,
      rate: Double,
      v: Double,
      keep: Double,
      size: Double,
  ): Swarm.Pose? {
    val u = (phase + rate * s) % 1
    // 先端から根元へ戻る間は、送る間隔より長く消しておく
    if (u !in .02..(.98)) return null
    val at = sheet.at(frame(s).dust(u, v), GRAIN)
    val light =
        .85 *
            ramp(s, 22 + 7 * u, 29 + 7 * u) *
            (1 - ramp(s, 112.0, 130.0)) *
            ramp(u, .02, .10) *
            (1 - ramp(u, .80, .98)) *
            ramp(keep, .7 * u - .15, .7 * u + .15) *
            (.4 + .6 * size) *
            aboveFloor(at)
    return if (light <= .01) null
    else dot(at, .07 + .07 * size, mixColor(GOLD, 0xFFFFFF, .4 * size), light)
  }

  private fun floor(a: Vector3f, b: Vector3f) = aboveFloor(Vector3f(a).add(b).div(2f))
}
