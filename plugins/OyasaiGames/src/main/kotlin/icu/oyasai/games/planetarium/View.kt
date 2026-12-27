package icu.oyasai.games.planetarium

import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import org.joml.Vector3f

/** 宇宙に浮かぶ点。[direction] は地球から見た向き（赤道座標、長さ1）、[drift] は1年に動く角度（ラジアン）。 */
class Body(val direction: Vector3f, val lightYears: Double, val drift: Vector3f = Vector3f()) {
  companion object {
    /** 遠すぎて、どこへ行っても向きの変わらない点。 */
    fun fixed(direction: Vector3f) = Body(direction, 1e7)

    /** [east]・[north] は固有運動（千分の1秒角／年）。 */
    fun of(ra: Double, dec: Double, lightYears: Double, east: Double, north: Double): Body {
      val r = Math.toRadians(ra)
      val d = Math.toRadians(dec)
      val unit = Math.toRadians(1 / 3.6e6)
      val drift =
          Vector3f(-sin(r).toFloat(), cos(r).toFloat(), 0f)
              .mul((east * unit).toFloat())
              .add(
                  Vector3f(
                          (-sin(d) * cos(r)).toFloat(),
                          (-sin(d) * sin(r)).toFloat(),
                          cos(d).toFloat(),
                      )
                      .mul((north * unit).toFloat())
              )
      return Body(Sky.equatorial(ra, dec), lightYears, drift)
    }
  }
}

/**
 * 星を見る場所（太陽から、光年）と、西暦2000年からの年数。
 *
 * 星は今の動きのまま、空に接する向きへまっすぐ進むものとする。どれだけたっても90度より先へは動かない。
 */
class View(val from: Vector3f, val years: Double) {
  /** 今の地球から見た、そのままの空。 */
  val plain = from.lengthSquared() == 0f && years == 0.0

  /** 太陽からの距離（光年）。 */
  val distance = from.length().toDouble()

  private fun relative(b: Body): Vector3f =
      Vector3f(b.drift)
          .mul(years.toFloat())
          .add(b.direction)
          .normalize(b.lightYears.toFloat())
          .sub(from)

  /** 見える向き（赤道座標、長さ1）。 */
  fun direction(b: Body): Vector3f {
    if (plain) return b.direction
    val to = relative(b)
    return if (to.lengthSquared() < 1e-12f) b.direction else to.normalize()
  }

  /** 地球で [magnitude] 等の星が、ここからは何等に見えるか。 */
  fun magnitude(star: Star): Double {
    if (from.lengthSquared() == 0f) return star.magnitude
    val away = max(1e-3, relative(star.body).length().toDouble())
    // 太陽は地球のすぐそばなので、10パーセクでの明るさから求める
    return if (star === Catalog.sun) SUN + 5 * log10(away / TEN_PARSECS)
    else star.magnitude + 5 * log10(away / star.body.lightYears)
  }

  companion object {
    val HOME = View(Vector3f(), 0.0)
    private const val SUN = 4.83
    private const val TEN_PARSECS = 32.616
  }
}
