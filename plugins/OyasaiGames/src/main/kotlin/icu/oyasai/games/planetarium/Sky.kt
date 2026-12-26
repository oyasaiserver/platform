package icu.oyasai.games.planetarium

import java.time.Instant
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import org.joml.Matrix3f
import org.joml.Quaternionf
import org.joml.Vector3f

/** 天球の計算。赤道座標は X=赤経0h、Y=赤経6h、Z=天の北極。ゲーム内は X=東、Y=上、Z=南。角度は度。 */
object Sky {
  /** 赤経・赤緯から赤道座標の単位ベクトル。 */
  fun equatorial(ra: Double, dec: Double): Vector3f {
    val r = Math.toRadians(ra)
    val d = Math.toRadians(dec)
    return Vector3f((cos(d) * cos(r)).toFloat(), (cos(d) * sin(r)).toFloat(), sin(d).toFloat())
  }

  /** 時刻 [at]・東経 [longitude] 度の恒星時（時）。 */
  fun sidereal(at: Instant, longitude: Double): Double {
    val days = at.toEpochMilli() / 86_400_000.0 - 10_957.5 // 2000年1月1日 12:00 UTC から
    return (18.697374558 + 24.06570982441908 * days + longitude / 15).mod(24.0)
  }

  /** 恒星時（時）と緯度から、赤道座標→ゲーム内の向きへの回転。 */
  fun rotation(siderealHours: Double, latitude: Double): Quaternionf {
    val h = Math.toRadians(siderealHours * 15)
    val p = Math.toRadians(latitude)
    val sh = sin(h).toFloat()
    val ch = cos(h).toFloat()
    val sp = sin(p).toFloat()
    val cp = cos(p).toFloat()
    // 列: 赤経0h・赤経6h・天の北極。それぞれ（東, 上, 南）
    val m =
        Matrix3f(
            Vector3f(-sh, ch * cp, ch * sp),
            Vector3f(ch, sh * cp, sh * sp),
            Vector3f(0f, sp, -cp),
        )
    return Quaternionf().setFromNormalized(m)
  }

  /** 方位（北=0、東=90）と高度からゲーム内の単位ベクトル。 */
  fun horizontal(azimuth: Double, altitude: Double): Vector3f {
    val a = Math.toRadians(azimuth)
    val h = Math.toRadians(altitude)
    return Vector3f(
        (sin(a) * cos(h)).toFloat(),
        sin(h).toFloat(),
        (-cos(a) * cos(h)).toFloat(),
    )
  }

  /** 表（+Z）を中心へ向け、+X を [along] に沿わせる向き。 */
  fun facing(direction: Vector3f, along: Vector3f): Quaternionf {
    val z = Vector3f(direction).negate().normalize()
    val x = Vector3f(along).sub(Vector3f(z).mul(along.dot(z)))
    if (x.lengthSquared() < 1e-8f) {
      x.set(if (kotlin.math.abs(z.x) < .9f) Vector3f(1f, 0f, 0f) else Vector3f(0f, 1f, 0f)).cross(z)
    }
    x.normalize()
    return Quaternionf().setFromNormalized(Matrix3f(x, Vector3f(z).cross(x), z))
  }

  /** 銀経・銀緯から赤道座標（J2000）。 */
  fun galactic(longitude: Double, latitude: Double): Vector3f {
    val l = Math.toRadians(longitude)
    val b = Math.toRadians(latitude)
    val poleRa = Math.toRadians(192.859)
    val poleDec = Math.toRadians(27.128)
    val node = Math.toRadians(122.932)
    val sinDec = sin(poleDec) * sin(b) + cos(poleDec) * cos(b) * cos(node - l)
    val y = cos(b) * sin(node - l)
    val x = cos(poleDec) * sin(b) - sin(poleDec) * cos(b) * cos(node - l)
    return equatorial(Math.toDegrees(poleRa + atan2(y, x)), Math.toDegrees(asin(sinDec)))
  }
}
