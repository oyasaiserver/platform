package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 木星へ近づき、大赤斑と4つの月の影を見てから、夜の側のオーロラとイオの噴煙へ向かう。
 *
 * 空間の単位は木星の半径。太陽は方位角0にある。月の軌道は、はじめは本物の比率で、近づくにつれて木星のそばへ縮め、大きさも誇張する。
 */
internal object Jupiter {
  private val sun: Vector3d = Sight.from(1.0, .0, 3.0)

  // ---- 宇宙船の道のり

  private val distance =
      Curve(
          .0 to 5.3,
          13.0 to 5.0,
          29.0 to .50,
          40.0 to .36,
          56.0 to .40,
          70.0 to .86,
          84.0 to .90,
          102.0 to .96,
          118.0 to 1.00,
          132.0 to .98,
          150.0 to .92,
          168.0 to 1.10,
      )
  private val latitude =
      Curve(
          .0 to 2.0,
          28.0 to -4.0,
          44.0 to -9.0,
          58.0 to -6.0,
          72.0 to 4.0,
          100.0 to 5.0,
          118.0 to 3.0,
          134.0 to 3.0,
          150.0 to 20.0,
          168.0 to 30.0,
      )
  private val longitude =
      Curve(
          .0 to -12.0,
          58.0 to -16.0,
          74.0 to -30.0,
          98.0 to -36.0,
          120.0 to -152.0,
          134.0 to -165.0,
          168.0 to -172.0,
      )
  private val altitude =
      Curve(
          .0 to 46.0,
          28.0 to 52.0,
          60.0 to 54.0,
          74.0 to 48.0,
          104.0 to 48.0,
          122.0 to 53.0,
          168.0 to 56.0,
      )
  private val azimuth =
      Curve(.0 to 176.0, 104.0 to 180.0, 124.0 to 172.0, 146.0 to 160.0, 168.0 to 156.0)
  private val roll =
      Curve(.0 to -14.0, 40.0 to -10.0, 74.0 to -7.0, 104.0 to -4.0, 124.0 to 9.0, 168.0 to 14.0)

  private val sights = Memo { s ->
    Sight.toward(
        Sight.from(exp(distance(s)), longitude(s), latitude(s)),
        Sky.horizontal(azimuth(s), altitude(s)),
        Math.toRadians(roll(s)),
    )
  }

  fun sight(s: Double) = sights(s)

  private fun lit(s: Double) = ramp(s, 12.0, 17.5) * (1 - ramp(s, 152.0, 160.0))

  private const val GONE = .02

  private fun shown(s: Double) = sights(s).takeIf { lit(s) > GONE }

  fun stars(s: Double) =
      1 - .4 * ramp(s, 16.0, 28.0) + .15 * ramp(s, 104.0, 118.0) + .25 * ramp(s, 154.0, 163.0)

  /** 星を送り直す間にも本体は広がるので、少し先まで見て隠す。 */
  fun veil(p: Vector3f, s: Double): Double {
    val d = Vector3d(p)
    return (0..2).minOf { ahead ->
      val now = s + ahead * 1.2
      fun covers(f: Sight) = d.angle(f.ahead) < f.disc * 1.02
      when {
        spark(now) != null && d.angle(sights(now).ahead) < .05 -> .0
        shown(now)?.let(::covers) == true -> .0
        Moon.entries.any { m -> moon(m, now)?.let(::covers) == true } -> .0
        ioLight(now) > GONE && covers(io(now)) -> .0
        else -> 1.0
      }
    }
  }

  // ---- 雲

  private val BELTS =
      Palette(
          -90.0 to 0x6E675F,
          -68.0 to 0x857A6E,
          -54.0 to 0xA8937D,
          -46.0 to 0x94796A,
          -40.0 to 0xD9C5AB,
          -35.0 to 0xB98E6E,
          -31.0 to 0xE9DAC2,
          -25.0 to 0xF1E6D2,
          -20.0 to 0x9C5A3D,
          -16.5 to 0xB87850,
          -13.0 to 0xD2A47C,
          -10.0 to 0x9A5436,
          -6.5 to 0xE9D5B4,
          -3.0 to 0xF8EEDA,
          .0 to 0xEFDCB8,
          4.0 to 0xFAF0DE,
          7.0 to 0xD8BE9C,
          9.0 to 0x8C4A30,
          14.0 to 0xA9603E,
          18.0 to 0x95553A,
          21.0 to 0xE8D6BA,
          26.0 to 0xF0E4CE,
          30.0 to 0xBC8C68,
          34.0 to 0xE2CDB0,
          40.0 to 0xB99677,
          47.0 to 0xCFB99D,
          56.0 to 0x9C8976,
          68.0 to 0x7F776E,
          90.0 to 0x69665F,
      )

  /** 地表がどれだけ東へ回ったか（ラジアン）。 */
  private val spin =
      Curve(.0 to -140.0, 28.0 to -66.0, 60.0 to 16.0, 76.0 to 74.0, 100.0 to 190.0, 168.0 to 420.0)

  private fun turned(s: Double) = Math.toRadians(spin(s))

  /** 大赤斑の緯度と、東西・南北の半径（度）。 */
  private const val SPOT = -21.5
  private const val SPOT_WIDE = 15.5
  private const val SPOT_HIGH = 9.2

  /** 大赤斑が正面に来る時刻。 */
  const val SPOT_TIME = 47.0
  private val spotAt by lazy { Math.toRadians(longitude(SPOT_TIME)) - turned(SPOT_TIME) }

  private fun wrap(a: Double) = a - 2 * PI * Math.round(a / (2 * PI))

  /** 大赤斑の中での位置。東西・南北とも、縁が1。 */
  private fun inSpot(lat: Double, lon: Double): Pair<Double, Double> =
      Math.toDegrees(wrap(lon - spotAt)) * cos(Math.toRadians(SPOT)) / SPOT_WIDE to
          (lat - SPOT) / SPOT_HIGH

  /** 地表の色。緯度（度）と、地表に固定した経度（ラジアン）で決まる。 */
  private fun cloud(lat: Double, lon: Double, grain: Double): Int {
    val (x, y) = inSpot(lat, lon)
    val q = hypot(x, y)
    // 帯の境目は波打ち、大赤斑のまわりでは押しのけられる
    val push = 7 * exp(-q * q / 2.2) * (if (y > 0) 1 else -1) * ramp(q, .7, 1.1)
    val wake = ramp(-x, .9, 1.6) * (1 - ramp(-x, 4.5, 6.5)) * bell(lat, -15.0, 6.0)
    val wave =
        1.3 * sin(5 * lon + .21 * lat) +
            .9 * sin(11 * lon - .33 * lat + 1) +
            .7 * sin(23 * lon + .5 * lat + 2) +
            wake * (2.6 * sin(17 * lon + .9 * lat) + 1.8 * sin(31 * lon - lat))
    val calm = .35 + .65 * (1 - bell(lat, .0, 5.0))
    var color = BELTS(lat - push + wave * calm + 2.6 * (grain - .5))
    // 赤道帯へ垂れる青灰色の筋
    val plume = ramp(sin(12 * lon + .9 * (lat - 7) + .8 * sin(3 * lon)), .45, .95)
    color = mixColor(color, 0x7C8796, .62 * plume * bell(lat, 5.8, 2.1))
    // 南の、真珠のように並ぶ白い雲
    val pearl = ramp(cos(9 * lon + .5 * sin(2 * lon)), .80, .97)
    color = mixColor(color, 0xFFF8EA, .8 * pearl * bell(lat, -36.5, 2.0))
    // 大赤斑を囲む、明るいくぼみ
    color = mixColor(color, 0xF7EBD6, .9 * ramp(1.55 - q, .0, .3))
    color = mixColor(color, 0xB4492C, ramp(1.06 - q, .0, .16))
    return color
  }

  private fun shine(n: Vector3d, facing: Double): Double {
    val toward = n.dot(sun)
    return ramp(toward, -.10, .42).pow(.8) *
        (.42 + .62 * max(.0, toward).pow(.6)) *
        (.34 + .66 * max(.0, facing).pow(.40))
  }

  private fun paint(s: Double, n: Vector3d, facing: Double, grain: Double): Int? {
    if (lit(s) <= GONE) return null
    val lat = Math.toDegrees(asin(n.z.coerceIn(-1.0, 1.0)))
    val color = cloud(lat, atan2(n.y, n.x) - turned(s), grain)
    val dark = .045 * (1 - ramp(n.dot(sun), -.3, .1))
    // 逆光の縁で、大気がにじむ細い光
    val rim =
        .2 *
            (1 - ramp(max(.0, facing), .04, .26)) *
            ramp(n.dot(sun), -.28, .15) *
            ramp(s, 106.0, 120.0)
    return tone(
        mixColor(color, 0x5A6C94, 8 * dark),
        (1.1 * shine(n, facing) * (.96 + .08 * grain) + dark + rim) * lit(s),
    )
  }

  /** 雲の細い筋。地表と一緒に流れ、縁に来たら反対の縁へ戻る。 */
  private fun wisp(rng: Random, i: Int, count: Int): Swarm.Part {
    val lat = Math.toDegrees(asin(rng.nextDouble(-.93, .95)))
    val home = 2 * EDGE * (i + rng.nextDouble()) / count
    val length = Math.toRadians(rng.nextDouble(4.0, 15.0))
    val width = Math.toRadians(rng.nextDouble(.35, 1.15))
    val tilt = rng.nextDouble(-.05, .05)
    val (grain, lift) = rng.nextDouble() to rng.nextDouble(.3)
    val alpha = rng.nextDouble(.26, .55)
    val z = sin(Math.toRadians(lat))
    val flat = cos(Math.toRadians(lat))
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val f = shown(s) ?: return@Part null
      val front = atan2(f.eye.y, f.eye.x)
      // 帯ごとに風の速さが違う
      val drift = turned(s) + .0016 * s * sin(lat * .35)
      val off = (home + drift - front).mod(2 * EDGE) - EDGE
      if (abs(off) > EDGE - .10) return@Part null
      val lon = front + off
      val n = Vector3d(flat * cos(lon), flat * sin(lon), z)
      val facing = f.facing(n)
      if (facing < .20) return@Part null
      val light = 1.1 * shine(n, facing) * lit(s)
      if (light < .05) return@Part null
      val ground = lon - turned(s)
      if (inSpot(lat, ground).let { (x, y) -> hypot(x, y) } < 1.28) return@Part null
      val half = length / 2 / max(.35, flat)
      fun at(u: Double) =
          Vector3d(flat * cos(lon + u), flat * sin(lon + u), z + tilt * u).normalize()
      val (a, b) = f.look(at(-half)) to f.look(at(half))
      val d = f.look(n)
      val along = Vector3d(b).sub(a)
      val long = along.length()
      along.div(long)
      val up = f.look(Vector3d(n).add(.0, .0, .02).normalize()).sub(d).div(.02)
      val thick = width * up.sub(Vector3d(along).mul(up.dot(along))).length() * flat
      val color = cloud(lat, ground, 2.6 * grain - .8)
      stroke(
          d,
          along,
          long,
          thick,
          BODY - .75 - lift,
          tone(
              mixColor(color, if (grain < .5) 0x8A5236 else 0xFFFAF0, .22 * abs(2 * grain - 1)),
              light,
          ),
          alpha,
      )
    }
  }

  /** 見えている側の、左右の端まで（ラジアン）。 */
  private const val EDGE = 1.25

  /** 大赤斑の渦。だ円に沿って、反時計回りに流れる。 */
  private fun whirl(rng: Random, bed: Boolean): Swarm.Part {
    val q = if (bed) 1.02 * sqrt(rng.nextDouble()) else sqrt(rng.nextDouble(.01, 1.75))
    val phase = rng.nextDouble(2 * PI)
    val reach =
        (if (bed) rng.nextDouble(.8, 1.2) else rng.nextDouble(.4, 1.0)) * min(1.0, .5 / q + .35)
    val width = if (bed) rng.nextDouble(.11, .19) else rng.nextDouble(.02, .055)
    val (grain, lift) = rng.nextDouble() to rng.nextDouble(.15)
    val alpha = if (bed) rng.nextDouble(.38, .55) else rng.nextDouble(.3, .6)
    val color =
        Palette(
            .0 to 0xA53A25,
            .35 to 0xB2432A,
            .62 to 0xC75F3C,
            .84 to 0xB04A2E,
            .97 to 0xD58A62,
            1.07 to 0xF2DFC4,
            1.32 to 0xFBF2E0,
        )(q + .12 * (grain - .5))
    val tint = mixColor(color, if (grain < .5) 0x7A2A1C else 0xFFD9B4, .32 * abs(2 * grain - 1))
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val f = shown(s) ?: return@Part null
      val around = phase + .10 * s * (1.25 - .4 * q)
      // 緯度が上がる向きが北、経度が増える向きが東
      fun at(a: Double, k: Double = q): Vector3d {
        val lat = Math.toRadians(SPOT + SPOT_HIGH * k * sin(a))
        val lon =
            spotAt + turned(s) + Math.toRadians(SPOT_WIDE * k * cos(a)) / cos(Math.toRadians(SPOT))
        return Vector3d(cos(lat) * cos(lon), cos(lat) * sin(lon), sin(lat))
      }
      val n = at(around)
      val facing = f.facing(n)
      if (facing < .12) return@Part null
      val light = 1.1 * shine(n, facing) * lit(s)
      if (light < .05) return@Part null
      val d = f.look(n)
      val along = f.look(at(around + reach / 2)).sub(f.look(at(around - reach / 2)))
      val long = along.length()
      if (long < 1e-7) return@Part null
      along.div(long)
      val out = f.look(at(around, q + width / 2)).sub(f.look(at(around, q - width / 2)))
      val thick = out.sub(Vector3d(along).mul(out.dot(along))).length()
      stroke(
          d,
          along,
          long,
          thick,
          BODY - (if (bed) 1.08 else 1.25) - lift,
          tone(tint, light),
          alpha,
      )
    }
  }

  // ---- 4つの月

  /** [orbit] は近くで見るときの軌道の半径、[real] は本物の比率の半径。[noon] は太陽の正面を通る時刻、[speed] は1秒に進む角度（度）。 */
  enum class Moon(
      val orbit: Double,
      val real: Double,
      val size: Double,
      val noon: Double,
      val speed: Double,
      val color: Int,
  ) {
    IO(1.38, 5.9, .066, 88.0, 5.6, 0xF2D65A),
    EUROPA(1.66, 9.4, .056, 93.0, 3.9, 0xF0E9DC),
    GANYMEDE(1.90, 15.0, .088, 85.5, 2.9, 0xA99A88),
    CALLISTO(3.5, 24.0, .080, 212.0, 1.35, 0x77695C),
  }

  private fun place(m: Moon, s: Double): Vector3d {
    val near = ramp(s, 14.0, 40.0)
    val far = m.real.pow(1 - near) * m.orbit.pow(near)
    return Sight.from(far, m.speed * (s - m.noon), .0)
  }

  private fun moonLight(s: Double) = ramp(s, 54.0, 62.0) * (1 - ramp(s, 106.0, 116.0))

  private val moons =
      Moon.entries.associateWith { m ->
        Memo { s ->
          if (moonLight(s) < GONE) null
          else sights(s).other(place(m, s), m.size).takeIf { it.distance > 1.6 }
        }
      }

  fun moon(m: Moon, s: Double) = moons.getValue(m)(s)

  /** 月の、客席の中央からの遠さ。木星の手前を通るときは近く、裏へ回るときは遠くへ、なだらかに移す。 */
  private fun depth(m: Moon, s: Double): Double {
    val eye = sights(s).eye
    val side = place(m, s).dot(Vector3d(eye).normalize())
    return BODY + 2.6 - 5.2 * ramp(side, -.6, .6)
  }

  private fun moonPaint(m: Moon, s: Double, n: Vector3d, facing: Double, grain: Double): Int? {
    val at = place(m, s)
    // 木星の影に入ると暗くなる
    val behind = at.dot(sun)
    val off = Vector3d(at).sub(Vector3d(sun).mul(behind)).length()
    val eclipse = if (behind > 0) 1.0 else ramp(off, .94, 1.08)
    val lat = Math.toDegrees(asin(n.z.coerceIn(-1.0, 1.0)))
    val lon = atan2(n.y, n.x) - Math.toRadians(m.speed * (s - m.noon))
    val rough =
        sin(3 * lon + 2 * sin(lat * .07)) + sin(5 * lon - lat * .11 + 1) + sin(lat * .13 + lon)
    val color =
        when (m) {
          Moon.IO ->
              mixColor(
                  mixColor(m.color, 0xC4622A, .6 * ramp(rough, .9, 2.0)),
                  0x8A5A30,
                  .6 * ramp(abs(lat), 48.0, 75.0),
              )
          Moon.EUROPA ->
              mixColor(m.color, 0x9C6B4A, .38 * ramp(abs(sin(4 * lon + lat * .09)), .88, .98))
          Moon.GANYMEDE ->
              mixColor(
                  m.color,
                  if (rough > 0) 0xD5CBBB else 0x6E6257,
                  .7 * ramp(abs(rough), .3, 1.5),
              )
          Moon.CALLISTO -> mixColor(m.color, 0xB4A797, .6 * ramp(rough, .8, 2.0))
        }
    val day = ramp(n.dot(sun), -.06, .45)
    return tone(
        color,
        moonLight(s) *
            eclipse *
            (.03 + 1.05 * day * (.62 + .38 * max(.0, facing).pow(.4))) *
            (.95 + .1 * grain),
    )
  }

  /** 月が雲の上に落とす、真っ黒な円い影。 */
  private fun eclipse(m: Moon): List<Swarm.Part> =
      List(SHADOW) { i ->
        // 円に内接する四角を、少しずつ回して重ねる
        val turn = PI / 2 * i / SHADOW
        val size = m.size * 1.06
        Swarm.Part { scene ->
          val s = scene.t * 60
          val f = shown(s) ?: return@Part null
          if (moonLight(s) < .5) return@Part null
          val center = place(m, s)
          val along = center.dot(sun)
          val off = Vector3d(center).sub(Vector3d(sun).mul(along))
          val deep = 1 - off.lengthSquared()
          if (along < 0 || deep < .03) return@Part null
          val n = off.add(Vector3d(sun).mul(sqrt(deep)))
          if (f.facing(n) < .22) return@Part null
          // 影は球の面に落ちるので、地表の点をそのまま見た向きへ移す
          val u = Vector3d(-n.y, n.x, .0).normalize()
          val v = Vector3d(n).cross(u)
          fun corner(k: Int): Vector3d {
            val a = turn + k * PI / 2
            return f.look(
                Vector3d(n)
                    .add(Vector3d(u).mul(size * cos(a)))
                    .add(Vector3d(v).mul(size * sin(a)))
                    .normalize()
            )
          }
          val (a, b) = corner(0) to corner(1)
          val (c, d) = corner(2) to corner(3)
          val across = Vector3d(b).sub(a).add(c).sub(d).mul(.5)
          val down = Vector3d(d).sub(a).add(c).sub(b).mul(.5)
          val middle = a.add(b).add(c).add(d).normalize()
          tile(middle, across, down, BODY - 1.58 - .004 * i, 0x070405, 1.0)
        }
      }

  private const val SHADOW = 18

  // ---- 夜の側のオーロラ

  private fun glowing(s: Double) = ramp(s, 110.0, 122.0) * (1 - ramp(s, 148.0, 157.0))

  /** 極を囲む光の輪。[ray] なら、輪から宇宙へ立つ細い光。 */
  private fun aurora(rng: Random, north: Boolean, ray: Boolean): Swarm.Part {
    val at = rng.nextDouble(2 * PI)
    val inward = if (rng.nextDouble() < .7) rng.nextDouble(-1.2, 1.2) else rng.nextDouble(.0, 8.0)
    val length = if (ray) rng.nextDouble(.05, .15) else rng.nextDouble(.16, .34)
    val width =
        if (ray) rng.nextDouble(.025, .06)
        else if (rng.nextDouble() < .35) rng.nextDouble(.06, .11) else rng.nextDouble(.012, .035)
    val (phase, late) = rng.nextDouble(2 * PI) to rng.nextDouble()
    val alpha = if (ray) rng.nextDouble(.15, .22) else rng.nextDouble(.24, .5)
    // 広い板は暗い下地にして、細い筋をその手前で光らせる
    val dim = if (!ray && width > .05) .34 else 1.0
    val lift = if (dim < 1) .0 else rng.nextDouble(.1, .4)
    val sign = if (north) 1 else -1
    // 磁場の軸は自転軸から傾いている
    val pole = Sight.from(1.0, -160.0, sign * 81.0)
    val u = Vector3d(pole).cross(.0, 1.0, .0).normalize()
    val v = Vector3d(pole).cross(u)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val light = glowing(s)
      if (light < .06 + .9 * late) return@Part null
      val f = shown(s) ?: return@Part null
      fun on(a: Double, high: Double = 1.0): Vector3d {
        val size =
            Math.toRadians(26.0 + 1.4 * sin(3 * a + .25 * s) + .9 * sin(7 * a - .4 * s) - inward)
        return Vector3d(pole)
            .mul(cos(size))
            .add(Vector3d(u).mul(sin(size) * cos(a)))
            .add(Vector3d(v).mul(sin(size) * sin(a)))
            .mul(high)
      }
      val a = at + .03 * s
      val n = on(a)
      if (f.facing(n) < .02) return@Part null
      // 輪に沿って走る脈動と、全体の息づかい
      val pulse = .62 + .30 * sin(2 * a - 1.7 * s + phase * .25) + .22 * sin(.9 * s + sign)
      val strong = Show.clamp(pulse)
      val (from, to) =
          if (ray) f.look(n) to f.look(on(a, 1 + length * (.5 + .6 * strong)))
          else f.look(on(a - length, 1.005)) to f.look(on(a + length, 1.005))
      val along = Vector3d(to).sub(from)
      val long = along.length()
      if (long < 1e-6) return@Part null
      val d = Vector3d(from).add(to).normalize()
      val thick =
          if (ray) width / f.distance
          else f.look(on(a, 1 + width)).distance(f.look(n)).coerceAtLeast(.35 * width / f.distance)
      val tint = mixColor(0x1F4DFF, 0xBFE4FF, strong * (if (ray) .3 else .9) * (1 - .4 * late))
      stroke(
          d,
          along.div(long),
          long,
          thick,
          BODY - 1.75 - lift,
          tone(tint, (.35 + .8 * strong) * (if (ray) .6 else dim)),
          if (ray) alpha else alpha * (.55 + .6 * strong),
      )
    }
  }

  // ---- イオの噴煙

  private val ioSize = Curve(118.0 to .02, 130.0 to .10, 142.0 to .36, 156.0 to .50, 168.0 to .52)
  private val ioAzimuth = Curve(118.0 to 248.0, 142.0 to 236.0, 168.0 to 230.0)
  private val ioAltitude = Curve(118.0 to 24.0, 142.0 to 20.0, 168.0 to 22.0)

  private val ios = Memo { s ->
    Sight.toward(
        Sight.from(1 / sin(ioSize(s)), -160.0, -6.0),
        Sky.horizontal(ioAzimuth(s), ioAltitude(s)),
        -.25,
    )
  }

  fun io(s: Double) = ios(s)

  private fun ioLight(s: Double) = ramp(s, 119.0, 127.0) * (1 - ramp(s, 157.0, 164.5))

  private fun ioPaint(s: Double, n: Vector3d, facing: Double, grain: Double): Int? {
    val light = ioLight(s)
    if (light < GONE) return null
    val lat = Math.toDegrees(asin(n.z.coerceIn(-1.0, 1.0)))
    val lon = atan2(n.y, n.x)
    val rough =
        sin(4 * lon + 2 * sin(lat * .06)) + sin(7 * lon - lat * .12) + sin(lat * .17 + 2 * lon)
    val color =
        mixColor(
            mixColor(0xE8C64C, 0xA85A26, ramp(rough, .2, 1.6)),
            0xF6EBB4,
            ramp(-rough, .6, 2.0),
        )
    val day = ramp(n.dot(ioSun), -.04, .40)
    // 夜の側は、木星の照り返しでかすかに見える
    return tone(color, light * (.11 + .03 * (grain - .5) + .95 * day * (.5 + .5 * facing)))
  }

  /** イオを照らす太陽。細い三日月だけが光る。 */
  private val ioSun: Vector3d = Sight.from(1.0, -22.0, 20.0)

  /** 噴煙の根元。空へ向いた縁の、少し手前。 */
  private fun vent(f: Sight): Vector3d {
    val up = Vector3d(.0, 1.0, .0)
    val rise = up.sub(Vector3d(f.ahead).mul(up.dot(f.ahead))).normalize()
    return f.toBody(rise.mul(cos(.06)).sub(Vector3d(f.ahead).mul(sin(.06)))).normalize()
  }

  /** 噴き上がって傘のように開き、落ちていく粒の筋。 */
  private fun plume(rng: Random): Swarm.Part {
    val life = rng.nextDouble(7.0, 10.0)
    val start = rng.nextDouble(life)
    val around = rng.nextDouble(2 * PI)
    val lean =
        Math.toRadians(
            if (rng.nextDouble() < .28) rng.nextDouble(.0, 16.0) else rng.nextDouble(30.0, 50.0)
        )
    val power = rng.nextDouble(.93, 1.03)
    val (late, grain) = rng.nextDouble() to rng.nextDouble()
    val width = rng.nextDouble(.005, .014)
    val alpha = rng.nextDouble(.16, .36)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val strong = ramp(s, 127.0, 138.0) * (1 - ramp(s, 156.0, 163.5))
      if (strong < .05 + .9 * late) return@Part null
      val age = (s + start) % life
      if (age < .8) return@Part null
      val u = (age - .8) / (life - .8)
      val f = ios(s)
      val root = vent(f)
      val side = Vector3d(root).cross(f.toBody(Vector3d(f.ahead))).normalize()
      val deep = Vector3d(root).cross(side)
      // 重力に引かれる粒の道。高さは傾きによらず、初速だけで決まる
      fun at(t: Double): Vector3d {
        val high = HEIGHT * power * power * cos(lean) * cos(lean) * 4 * t * (1 - t)
        val out = HEIGHT * power * power * 2.1 * sin(2 * lean) * t
        return Vector3d(root)
            .mul(.985 + high)
            .add(Vector3d(side).mul(out * cos(around)))
            .add(Vector3d(deep).mul(out * sin(around)))
      }
      val step = .09
      val (a, b) = f.look(at(max(.0, u - step))) to f.look(at(min(1.0, u + step)))
      val along = Vector3d(b).sub(a)
      val long = along.length()
      if (long < 1e-6) return@Part null
      val d = f.look(at(u))
      // 傘の縁ほど氷が集まって青白く光る
      val rim = .55 + .45 * ramp(u, .25, .6)
      val fade = ramp(u, .0, .05) * (1 - ramp(u, .80, 1.0))
      val color = mixColor(0x3E6FD8, 0xD6ECFF, .75 * rim * (.6 + .5 * grain))
      if (fade < .45) return@Part null
      stroke(
          d,
          along.div(long),
          long,
          width * f.disc,
          21.55 - .1 * late,
          tone(color, .95 * rim * strong),
          alpha,
      )
    }
  }

  private const val HEIGHT = .62

  /** 噴煙の傘を満たす、淡く丸い光。イオの奥に置き、下半分は地平線に隠す。縁のほうが明るい。 */
  private fun dome(rng: Random) =
      List(DOME) { i ->
        val turn = PI / 2 * (i * 4 % 9 + i / 9 * .25 + rng.nextDouble(.2)) / 9
        val inner = i / (DOME - 1.0)
        Swarm.Part { scene ->
          val s = scene.t * 60
          val strong = ramp(s, 127.0, 138.0) * (1 - ramp(s, 156.0, 163.5))
          if (strong < .03) return@Part null
          val f = ios(s)
          val p = Vector3f(f.look(vent(f))).mul((24.3 - .004 * i).toFloat())
          val wide = 2 * 24.3 * f.disc * HEIGHT * (1.34 - 1.0 * inner.pow(1.3)) * (.5 + .5 * strong)
          val light =
              ramp(inner, -.05, .30) * (1 - .55 * ramp(inner, .35, .8)) + .5 * ramp(inner, .8, 1.0)
          glow(p, LEVEL_X, wide, wide, turn, tone(0x4F7FD0, .42 * light * strong), .15)
        }
      }

  private const val DOME = 54

  /** 火口の赤い光。 */
  private fun lava(s: Double): Pair<Vector3d, Double>? {
    val light = ramp(s, 125.0, 133.0) * (1 - ramp(s, 156.0, 163.0)) * (.86 + .12 * sin(2.3 * s))
    if (light <= .1) return null
    val f = ios(s)
    return f.look(vent(f).mul(.99)) to light
  }

  // ---- はじまり

  private fun spark(s: Double): Pair<Vector3d, Double>? {
    val light = ramp(s, 1.0, 4.0) * (1 - ramp(s, 14.0, 19.5))
    return if (light <= 0) null else sights(s).ahead to light
  }

  /** 望遠鏡に見えたとおりの、木星に並ぶ4つの光の点。 */
  private fun point(m: Moon): (Double) -> Pair<Vector3d, Double>? = { s ->
    val light = ramp(s, 3.0 + m.ordinal, 5.0 + m.ordinal) * (1 - ramp(s, 21.0, 26.0))
    val f = sights(s)
    val at =
        Sight.from(m.real * START[m.ordinal].second, START[m.ordinal].first + .6 * m.speed * s, .0)
    if (light <= 0) null else f.look(at) to light
  }

  /** はじめに見える月の方位角と、並びを見やすくする広げ方。 */
  private val START = listOf(70.0 to 1.9, -110.0 to 1.7, 60.0 to 1.35, -100.0 to 1.1)

  private const val BODY = 25.6

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_610_107)
    return buildList<List<Swarm.Part>> {
      add(halo(rng, 54, 4.8, 0xFFE6BC, BODY - .6, ::spark))
      for (m in Moon.entries) {
        add(halo(rng, 18, .85, mixColor(m.color, 0xFFFFFF, .5), 21.5, point(m)))
      }
      addAll(Globe(sun, ::shown, { BODY }, paint = ::paint).parts(rng, 160, 900, 320))
      val night = { s: Double -> lit(s) * ramp(s, 106.0, 120.0) }
      for (part in crescent(rng, 210, ::shown, sun, BODY - .85, 0xFFE3BC, night)) add(listOf(part))
      for (m in Moon.entries) {
        val ball =
            Globe(sun, { s -> moon(m, s) }, { s -> depth(m, s) }, true) { s, n, facing, grain ->
              moonPaint(m, s, n, facing, grain)
            }
        add(eclipse(m))
        addAll(ball.parts(rng, 20, 84, 120))
      }
      val near = { s: Double -> ios(s).takeIf { ioLight(s) > GONE } }
      addAll(Globe(ioSun, near, { 23.0 }, paint = ::ioPaint).parts(rng, 80, 330, 240))
      for (part in crescent(rng, 170, near, ioSun, 22.3, 0xFFE9A8, ::ioLight)) add(listOf(part))
      add(halo(rng, 18, 1.5, 0xFF7A2E, 21.4, ::lava))
      repeat(460) { add(listOf(whirl(rng, it < 200))) }
      for (part in List(WISPS) { wisp(rng, it, WISPS) }.shuffled(rng)) add(listOf(part))
      repeat(900) { add(listOf(aurora(rng, it % 2 == 0, it % 4 == 1 || it % 8 == 2))) }
      add(dome(rng))
      repeat(520) { add(listOf(plume(rng))) }
    }
  }

  private const val WISPS = 1750
}
