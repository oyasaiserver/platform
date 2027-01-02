package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Matrix3f
import org.joml.Quaternionf
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 冥王星の氷原から、空の一点に留まるカロンを見上げ、日食のあと夜の側の宇宙へ出て青い大気の輪を振り返る。
 *
 * 星空はコースの `sky` が回す。1時間ぶんの恒星時が、太陽とカロンの隔たり15度にあたり、太陽は恒星時0時に南中する。
 */
internal object PlutoCharon {
  /**
   * J2000 の赤道座標から、冥王星の赤道座標への回転。
   *
   * 北極は赤経133度・赤緯-6度。x は、日食が起きる季節に太陽がいる向き（赤経43度・赤緯0度）。
   */
  val axis: Quaternionf = run {
    val pole = Sky.equatorial(132.99, -6.16)
    val x = Sky.equatorial(42.99, .0)
    val y = Vector3f(pole).cross(x)
    Quaternionf().setFromNormalized(Matrix3f(x, y, pole).transpose())
  }

  /** 日食が始まる・太陽が隠れきる時刻と、氷原を離れる時刻。 */
  const val CONTACT = 94.0
  const val LEAVE = 108.0

  /** 太陽の、冥王星の赤道からの高さ（度）。季節とともに、カロンの通り道へ下りてくる。 */
  private val season = Curve(.0 to 21.0, 30.0 to 20.0, 72.0 to 17.0, 90.0 to -1.0, 165.0 to -2.0)

  /** 太陽の見える向き。 */
  fun sun(scene: Show.Scene): Vector3d {
    val dec = Math.toRadians(season(scene.t * 60))
    val own = Vector3f(cos(dec).toFloat(), 0f, sin(dec).toFloat())
    return Vector3d(scene.rotation.transform(axis.transformInverse(own)))
  }

  // ---- カロン

  /** カロンの見かけの半径（ラジアン）。本物の約5倍に誇張している。 */
  const val CHARON = .19

  /** 空の一点。自転がそろっているので、いつまでも動かない。 */
  private val charon =
      Sight.toward(Sight.from(1 / sin(CHARON), .0, 16.0), Sky.horizontal(180.0, 60.0), .0)
  val charonAt: Vector3d = charon.ahead

  /** 氷原とカロンの明るさ。 */
  private fun lit(s: Double) = ramp(s, 1.5, 7.0) * (1 - ramp(s, LEAVE - 4, LEAVE + 2))

  private const val GONE = .02

  /** カロンの凹凸。[deep] は深さ、[rim] は縁までの大きさ（ラジアン）。 */
  private class Crater(val at: Vector3d, val rim: Double, val deep: Double, val rays: Double)

  private val mottle = Mottle(134_340)
  private val craters = run {
    val rng = Random(606)
    List(64) { i ->
      val rim = if (i < 8) rng.nextDouble(.13, .22) else .035 + .09 * rng.nextDouble().pow(2)
      val at =
          Vector3d(rng.nextDouble(.1, 1.0), rng.nextDouble(-1.0, 1.0), rng.nextDouble(-.9, 1.0))
      Crater(at.normalize(), rim, rim * .16, if (i % 9 == 4) 1.0 else .0)
    }
  }

  /** 赤道の北を横切る大峡谷の、緯度（ラジアン）からの隔たり。 */
  private fun chasm(n: Vector3d): Double {
    val lon = atan2(n.y, n.x)
    return asin(n.z) - (.17 + .10 * sin(1.7 * lon + .6) + .035 * mottle(4 * lon, .3, 2.0))
  }

  private fun height(n: Vector3d): Double {
    var h = .016 * mottle.rough(n, 3.2, 4)
    for (c in craters) {
      val u = acos(n.dot(c.at).coerceIn(-1.0, 1.0)) / c.rim
      if (u < 1.9) h += if (u < 1) c.deep * (u * u * 1.5 - 1) else c.deep * .5 * exp(-(u - 1) * 3.2)
    }
    val lon = atan2(n.y, n.x)
    val long = .55 + .45 * mottle(2.2 * lon, 5.0, 1.0)
    h -= .042 * long * bell(chasm(n), .0, .052)
    h += .014 * bell(chasm(n), .085, .035)
    h -= .020 * bell(chasm(n), -.16, .022) * ramp(lon, -.5, .1)
    return h
  }

  private fun albedo(n: Vector3d, grain: Double): Int {
    val lat = Math.toDegrees(asin(n.z.coerceIn(-1.0, 1.0)))
    val vague = mottle.rough(n, 2.4, 3)
    var color = mixColor(0x8F8D8C, 0xC9C5BF, .45 + .55 * vague + .25 * (grain - .5))
    // 大峡谷より南は、なめらかで少し暗い平原
    color = mixColor(color, 0xA9A6A3, .5 * (1 - ramp(chasm(n), -.12, .02)))
    for (c in craters) if (c.rays > 0) {
      val u = acos(n.dot(c.at).coerceIn(-1.0, 1.0)) / c.rim
      color = mixColor(color, 0xE9EDF0, .75 * exp(-u * 1.1))
    }
    // モルドー・マキュラ。冥王星から届いた大気が凍りつき、赤茶に変わった北極
    val cap = ramp(lat + 7 * vague, 46.0, 72.0)
    return mixColor(
        mixColor(color, 0x9A6650, .85 * cap),
        0x6E3A2C,
        .9 * ramp(lat + 5 * vague, 62.0, 80.0),
    )
  }

  /** 見かけの円盤に留めた1点の、地表の色と傾き。カロンは同じ面しか見せないので、一度だけ求める。 */
  private class Ground(x: Double, y: Double, grain: Double) {
    val at = charon.spot(x, y)
    val n = charon.ground(at)
    val color = albedo(n, grain)
    val normal = run {
      val east = Vector3d(-n.y, n.x, .0).normalize()
      val north = Vector3d(n).cross(east)
      val e = .012
      fun slope(v: Vector3d) =
          (height(Vector3d(n).add(Vector3d(v).mul(e)).normalize()) -
              height(Vector3d(n).sub(Vector3d(v).mul(e)).normalize())) / (2 * e)
      Vector3d(n)
          .sub(east.mul(1.5 * slope(Vector3d(east))))
          .sub(north.mul(1.5 * slope(Vector3d(north))))
          .normalize()
    }

    /** 太陽が [sun]（カロンの空間）にあるときの色。夜の側は、冥王星の照り返しでかすかに見える。 */
    fun shade(sun: Vector3d, shine: Double, light: Double): Int {
      val day = ramp(n.dot(sun), -.06, .10) * max(.0, normal.dot(sun)).pow(.72)
      return tone(
          mixColor(color, 0x8FA4C4, .35 * (1 - ramp(day, .0, .12))),
          (1.22 * day + shine) * light,
      )
    }
  }

  private fun shineOn(scene: Show.Scene): Double {
    // 新月のカロンから見た冥王星は満ちている
    val away = charonAt.angle(sun(scene))
    return .035 + .075 * (1 - ramp(away, .2, 2.4))
  }

  private class Glare(val sun: Vector3d, val shine: Double)

  private fun charonParts(rng: Random): List<List<Swarm.Part>> {
    val glares = Memo { s -> arrayOfNulls<Glare>(1) to s }
    fun glare(scene: Show.Scene): Glare {
      val slot = glares(scene.t * 60).first
      return slot[0] ?: Glare(charon.toBody(sun(scene)), shineOn(scene)).also { slot[0] = it }
    }
    fun patch(
        x: Double,
        y: Double,
        length: Double,
        width: Double,
        angle: Double,
        far: Double,
        alpha: Double,
        soft: Boolean,
        grain: Double,
    ): Swarm.Part {
      val ground = Ground(x, y, grain)
      val side = Vector3d(ground.at).cross(Vector3d(.0, 1.0, .0)).normalize()
      val up = Vector3d(side).cross(ground.at)
      val along = side.mul(cos(angle)).add(up.mul(sin(angle)))
      return Swarm.Part { scene ->
        val light = lit(scene.t * 60)
        if (light < GONE) return@Part null
        val g = glare(scene)
        stroke(
            ground.at,
            along,
            length * CHARON,
            width * CHARON,
            far,
            ground.shade(g.sun, g.shine, light),
            alpha,
            soft,
        )
      }
    }
    return buildList {
      // 奥の丸い下地。円に内接する四角を回して重ねる
      val middle = Ground(.0, .0, .5)
      add(
          List(14) { i ->
            Swarm.Part { scene ->
              val light = lit(scene.t * 60)
              if (light < GONE) return@Part null
              val g = glare(scene)
              val wide = 2 * .96 * CHARON * 20.9
              val p = Vector3f(charonAt).mul(20.9f)
              glow(
                  p,
                  LEVEL_X,
                  wide,
                  wide,
                  PI / 2 * i / 14,
                  middle.shade(g.sun, g.shine, light),
                  1.0,
              )
            }
          }
      )
      val under = strew(rng, 150) { anywhere(rng, .90) }
      add(
          under.map {
            patch(
                it.x,
                it.y,
                .17,
                .15,
                rng.nextDouble(PI),
                20.75 - rng.nextDouble(.1),
                1.0,
                false,
                .5,
            )
          }
      )
      for ((i, p) in strew(rng, 1120, 6) { anywhere(rng, .968) }.withIndex()) {
        val reach = p.length()
        val room = 1.96 * sqrt(max(.0, 1 - reach * reach))
        val round = atan2(p.y, p.x) + PI / 2
        val rim = reach > .86
        val length = min(rng.nextDouble(.080, .14), room)
        val width = min(rng.nextDouble(.050, .075), 1.9 * (1 - reach) + .012)
        val turn = if (rim) round else rng.nextDouble(PI)
        add(
            listOf(
                patch(
                    p.x,
                    p.y,
                    length,
                    width,
                    turn,
                    20.55 - .1 * (i % 7) / 7.0,
                    .92,
                    false,
                    rng.nextDouble(),
                )
            )
        )
      }
      // 輪郭を円にそろえる
      repeat(150) { i ->
        val a = 2 * PI * (i + rng.nextDouble(-.3, .3)) / 150
        add(
            listOf(
                patch(.985 * cos(a), .985 * sin(a), .058, .028, a + PI / 2, 20.4, 1.0, false, .5)
            )
        )
      }
    }
  }

  // ---- 氷原。目の高さを0とした地形を立体で置き、向きへ直接移す

  private const val EYE = .055

  /** 方位 [azimuth]（ラジアン、北が0で東回り）・遠さ [r] の平原の高さ。 */
  private fun terrain(azimuth: Double, r: Double): Double {
    val p = Vector3d(r * sin(azimuth), r * cos(azimuth), .0)
    return .012 * mottle.rough(p, 2.6, 3) * ramp(r, .15, .6)
  }

  private fun rise(azimuth: Double, r: Double) = (terrain(azimuth, r) - EYE) / r

  private val rows = (0..7).map { .34 * (5.0 / .34).pow(it / 7.0) }

  /** 水の氷でできた山なみの1列。[high] は峰の高さ（度）、[base] はふもとの高さ。 */
  private class Range(seed: Int, count: Int, val high: Double, val base: Double, val far: Double) {
    private class Peak(val at: Double, val tall: Double, val west: Double, val east: Double)

    private val rough = Mottle(seed)
    private val peaks = run {
      val rng = Random(seed)
      List(count) { i ->
        val at = 2 * PI * (i + rng.nextDouble(-.42, .42)) / count
        // 南と南西に高い
        val south = .42 + .58 * max(.0, cos(at - Math.toRadians(196.0))).pow(1.4)
        val tall = high * south * rng.nextDouble(.35, 1.0)
        Peak(at, tall, tall * rng.nextDouble(.9, 1.9), tall * rng.nextDouble(.9, 1.9))
      }
    }

    /** 細かなぎざぎざを除いた、峰の高さ（度）。 */
    private fun body(azimuth: Double): Double {
      var h = .0
      for (p in peaks) {
        val off = Math.toDegrees(azimuth - p.at).let { it - 360 * Math.round(it / 360) }
        val u = 1 - (if (off < 0) -off / p.west else off / p.east)
        if (u > 0) h = max(h, p.tall * u.pow(1.12))
      }
      return h
    }

    /** 稜線の高さ（ラジアン）。 */
    fun top(azimuth: Double): Double {
      var h = body(azimuth)
      val x = Vector3d(sin(azimuth), cos(azimuth), .0)
      h += (.10 * high * rough.rough(x, 14.0, 3)) * ramp(h, .0, .3 * high)
      return Math.toRadians(base + max(.15, h))
    }

    /** 稜線の傾き。東へ上るとき正。 */
    fun lean(azimuth: Double) = (top(azimuth + .010) - top(azimuth - .010)) / .020

    /** 斜面が東西のどちらを向くか。東へ上るとき正。 */
    fun face(azimuth: Double) = Math.toRadians(body(azimuth + .012) - body(azimuth - .012)) / .024

    fun grain(a: Double, k: Double) = rough(a * 40, k * 3.0, 2.0)
  }

  private val ranges = listOf(Range(71, 34, 7.5, .8, 20.9), Range(29, 30, 3.8, .1, 20.55))

  /** 方位ごとの、地面が隠す高さ（ラジアン）。 */
  private val skyline = DoubleArray(720) { i -> ranges.maxOf { it.top(2 * PI * (i + .5) / 720) } }

  private fun skylineAt(d: Vector3d): Double {
    val a = Math.floorMod((atan2(d.x, -d.z) / (2 * PI) * 720).toInt(), 720)
    return skyline[a]
  }

  private fun direction(azimuth: Double, slope: Double) =
      Vector3d(sin(azimuth), slope, -cos(azimuth)).normalize()

  private fun aloft(azimuth: Double, height: Double) =
      Vector3d(Sky.horizontal(Math.toDegrees(azimuth), Math.toDegrees(height)))

  /** 山なみ。稜線に沿わせた細い帯を上から下へ重ね、斜面の向きごとに日なたと日かげに分ける。 */
  private fun mountains(rng: Random): List<List<Swarm.Part>> = buildList {
    for ((k, range) in ranges.withIndex()) {
      // 南は細かく、背中側は粗く
      var a = .0
      while (a < 2 * PI) {
        val fine = cos(a - Math.toRadians(185.0)) > .1
        val step = Math.toRadians(if (fine) 1.15 else 3.2) * rng.nextDouble(.75, 1.25)
        val mid = a + step / 2
        val (top, lean) = range.top(mid) to range.lean(mid)
        val foot = Math.toRadians(range.base - 1.6)
        val layers = if (top - foot > .07) 3 else if (top - foot > .04) 2 else 1
        for (i in 0 until layers) {
          val (f0, f1) = i.toDouble() / layers to (i + 1.0) / layers
          val (low, high) = foot + (top - foot) * (f0 - .08) to foot + (top - foot) * f1
          val tilt = lean * (f0 + f1) / 2
          val half = step * .56
          val du =
              aloft(mid + half, (low + high) / 2 + tilt * half)
                  .sub(aloft(mid - half, (low + high) / 2 - tilt * half))
          val dv = aloft(mid, high).sub(aloft(mid, low))
          val at = aloft(mid, (low + high) / 2)
          // 斜面は手前へ下りながら、稜線の傾きに応じて左右を向く
          val side = direction(mid + PI / 2, .0)
          val spur = range.grain(mid, f1)
          val normal =
              Vector3d(direction(mid, .0))
                  .mul(-.55)
                  .add(.0, .62, .0)
                  .add(side.mul((-range.face(mid) * 1.5 + .22 * spur).coerceIn(-1.1, 1.1)))
                  .normalize()
          val frost =
              ramp(top - Math.toRadians(range.base), .02, .07) * ramp(f1 + .25 * spur, .45, 1.0)
          val rock = mixColor(0x6F5A52, 0x9A8C84, .5 + .5 * spur)
          val color = mixColor(mixColor(rock, 0xCFC4B6, if (k == 1) .45 else .2), 0xF1F4F6, frost)
          val grain = rng.nextDouble(.95, 1.05)
          val far = range.far - .05 * i - rng.nextDouble(.02)
          add(
              listOf(
                  Swarm.Part { scene ->
                    val light = lit(scene.t * 60)
                    if (light < GONE) return@Part null
                    tile(at, du, dv, far, tone(color, glow(scene, normal) * grain * light), 1.0)
                  }
              )
          )
        }
        a += step
      }
    }
  }

  /** 氷原の面。遠い列ほど外側に置き、手前の列で隠す。 */
  private fun land(rng: Random): List<List<Swarm.Part>> = buildList {
    addAll(mountains(rng))
    val count = 64
    for (j in rows.size - 2 downTo 0) {
      val (near, out) = rows[j] to rows[j + 1]
      val shift = rng.nextDouble()
      for (i in 0 until count) {
        val a = 2 * PI * (i + shift + rng.nextDouble(-.2, .2)) / count
        val half = PI / count * 1.55
        val r = sqrt(near * out) * rng.nextDouble(.95, 1.05)
        val at = direction(a, rise(a, r))
        val du = direction(a + half, rise(a + half, r)).sub(direction(a - half, rise(a - half, r)))
        val dv = direction(a, rise(a, out * 1.06)).sub(direction(a, rise(a, near * .94)))
        if (dv.y < .006) dv.set(.0, .014, .0)
        val p = Vector3d(r * sin(a), r * cos(a), .0)
        val dust = mottle.rough(p, 1.1, 3)
        val color =
            mixColor(
                mixColor(0xC4B6A4, 0xE6E0D8, .5 + .6 * dust),
                0x86604F,
                .6 * ramp(-dust, .15, .6),
            )
        val normal =
            Vector3d(.18 * mottle(p.x * 3, p.y * 3, 1.0), 1.0, .18 * mottle(p.x * 3, p.y * 3, 6.0))
                .normalize()
        val far = 19.7 + .08 * j + rng.nextDouble(.04)
        add(
            listOf(
                Swarm.Part { scene ->
                  val light = lit(scene.t * 60)
                  if (light < GONE) return@Part null
                  tile(at, du, dv, far, tone(color, glow(scene, normal) * light), 1.0)
                }
            )
        )
      }
    }
    // 表面の霜のきらめきと、風が刻んだ溝
    repeat(230) {
      val a = rng.nextDouble(2 * PI)
      val r = .42 * (4.5 / .42).pow(rng.nextDouble())
      val wide = rng.nextDouble(.03, .09) * (1 + .3 / r)
      val at = direction(a, rise(a, r) + .002)
      val along = direction(a + wide, rise(a + wide, r)).sub(direction(a - wide, rise(a - wide, r)))
      val bright = rng.nextBoolean()
      val normal = Vector3d(rng.nextDouble(-.25, .25), 1.0, rng.nextDouble(-.25, .25)).normalize()
      val (thick, alpha) = rng.nextDouble(.002, .006) to rng.nextDouble(.25, .55)
      add(
          listOf(
              Swarm.Part { scene ->
                val light = lit(scene.t * 60)
                if (light < GONE) return@Part null
                val color = if (bright) 0xFFFAF2 else 0x6E5A52
                val day = glow(scene, normal) * if (bright) 1.2 else .75
                stroke(at, along, along.length(), thick, 19.4, tone(color, day * light), alpha)
              }
          )
      )
    }
  }

  /** 向き [normal] の斜面の明るさ。日が沈むと、カロンの明かりだけが残る。 */
  private fun glow(scene: Show.Scene, normal: Vector3d): Double {
    val sun = sun(scene)
    val s = scene.t * 60
    val up = ramp(sun.y, -.03, .10) * (1 - .97 * hidden(s, sun))
    val direct = max(.0, normal.dot(sun)) * up
    val full = (1 - cos(charonAt.angle(sun))) / 2
    val moon = .09 * full * max(.0, normal.dot(charonAt))
    return .035 + .10 * up + .95 * direct.pow(.8) + moon
  }

  /** 太陽がカロンに隠れている割合。 */
  private fun hidden(s: Double, sun: Vector3d) =
      if (s < 84) .0 else 1 - ramp(sun.angle(charonAt), CHARON * .97, CHARON * 1.04)

  /** 遠い太陽。点にしか見えないが、まだ鋭くまぶしい。 */
  private fun sunSpot(rng: Random): List<Swarm.Part> {
    fun place(scene: Show.Scene): Pair<Vector3d, Double>? {
      val s = scene.t * 60
      val d = sun(scene)
      val light =
          ramp(s, .8, 3.0) *
              ramp(asin(d.y) - skylineAt(d), -.01, .05) *
              (1 - hidden(s, d)) *
              (1 - ramp(s, LEAVE - 4, LEAVE - 2))
      return if (light < .05) null else d to light
    }
    return flare(rng, 20.95, 2.3, place = ::place)
  }

  /** 光の芯とにじみと細い光条。[place] は向きと強さ。 */
  private fun flare(
      rng: Random,
      far: Double,
      size: Double,
      edge: Int = 0x0A0C14,
      place: (Show.Scene) -> Pair<Vector3d, Double>?,
  ): List<Swarm.Part> {
    val rays =
        List(14) { i ->
          val turn = PI * (i + rng.nextDouble(-.35, .35)) / 14
          val long = size * rng.nextDouble(.5, 1.25) * if (i % 5 == 0) 1.5 else 1.0
          Swarm.Part { scene ->
            val (d, light) = place(scene) ?: return@Part null
            val side = Vector3d(d).cross(Vector3d(.3, 1.0, .2)).normalize()
            val along = Vector3d(side).mul(cos(turn)).add(Vector3d(d).cross(side).mul(sin(turn)))
            stroke(
                d,
                along,
                long * (.3 + .7 * light) / far,
                .055 / far,
                far - .1,
                0xDCE8FF,
                .42 * light,
            )
          }
        }
    val rounds =
        List(48) { i ->
          val step = i / 6
          val grow = 1 - step / 7.0
          val turn = PI / 2 * (i % 6 + step * .37) / 6
          Swarm.Part { scene ->
            val (d, light) = place(scene) ?: return@Part null
            if (light < .15 + .7 * grow || edge > 0x200000 && grow > .5) return@Part null
            val p = Vector3f(d).normalize((far - .004 * i).toFloat())
            val wide = size * (.11 + .75 * grow.pow(2.0)) * (.6 + .4 * light)
            val tint =
                if (grow < .2) 0xFFFFFF else mixColor(0xD4E2FF, edge, ((grow - .2) / .8).pow(.45))
            glow(p, LEVEL_X, wide, wide, turn, tint, if (grow < .2) .9 else .17)
          }
        }
    return rounds + rays
  }

  // ---- 夜の側の宇宙から振り返る冥王星

  private val distance =
      Curve(109.0 to .05, 113.0 to .22, 119.0 to .68, 127.0 to .82, 145.0 to .88, 165.0 to 1.08)
  private val altitude =
      Curve(109.0 to -12.0, 114.0 to 22.0, 120.0 to 50.0, 128.0 to 56.0, 165.0 to 58.0)

  /** 太陽と反対の方角からの、宇宙船のずれ（度）。見かけの半径を越えると、縁から太陽がのぞく。 */
  private val drift =
      Curve(
          109.0 to 12.0,
          118.0 to 6.0,
          124.0 to 5.0,
          133.0 to 15.0,
          138.0 to 24.2,
          144.0 to 25.6,
          165.0 to 25.0,
      )
  private val sunward = Vector3d(1.0, .0, .0)
  private val sights = Memo { s ->
    Sight.toward(
        Sight.from(exp(distance(s)), 180.0 - .8 * drift(s), .6 * drift(s)),
        Sky.horizontal(180.0, altitude(s)),
        -.45,
    )
  }

  fun pluto(s: Double) = sights(s)

  /** 輪の明るさ。縁から少しずつともる。 */
  fun haze(s: Double) = ramp(s, 109.0, 118.0) * (1 - ramp(s, 149.0, 158.0))

  private const val ARRIVE = 109.0
  private const val CLOSE = 158.5

  private fun shown(s: Double) = if (s in ARRIVE..CLOSE) sights(s) else null

  /** 縁から半径の [out] 倍だけ外の霞の濃さ。およそ20の薄い層が重なって見える。 */
  private fun layers(out: Double) =
      exp(-out / .055) * (.80 + .20 * sin(out * 420 + 1.2) + .12 * sin(out * 171))

  /** 縁の方角ごとの明るさ。太陽に近い側ほど強く、真後ろに来ると一周つながる。 */
  private fun around(f: Sight, d: Vector3d): Double {
    val sun = f.toSky(sunward)
    val flat = Vector3d(sun).sub(Vector3d(f.ahead).mul(sun.dot(f.ahead)))
    val off = flat.length()
    if (off < 1e-6) return 1.0
    val out = Vector3d(d).sub(Vector3d(f.ahead).mul(d.dot(f.ahead))).normalize()
    val toward = out.dot(flat) / off
    val strong = min(1.0, off / sin(f.disc))
    return .74 + .55 * strong * toward.coerceAtLeast(-.55)
  }

  private val BLUE =
      Palette(
          .0 to 0xF2F8FF,
          .012 to 0xC4E0FF,
          .036 to 0x78B6FC,
          .075 to 0x3F80E6,
          .130 to 0x1E4AA4,
          .200 to 0x0B1C48,
      )

  private fun veilRing(rng: Random): List<Swarm.Part> {
    fun band(
        out: Double,
        angle: Double,
        length: Double,
        width: Double,
        alpha: Double,
        grain: Double,
        far: Double,
    ) = Swarm.Part { scene ->
      val s = scene.t * 60
      val f = shown(s) ?: return@Part null
      val a = angle
      val d = f.spot((1 + out) * cos(a), (1 + out) * sin(a))
      val glow = haze(s) * around(f, d)
      // 外側の淡い層ほど、遅くともり、早く消える
      val light = (glow * 1.25 - .25 * (out / .19)) * layers(out).pow(.28) * grain
      if (light < .05) return@Part null
      val p = Vector3f(d).mul(far.toFloat())
      if (aboveFloor(p) < .05) return@Part null
      val long = min(length, .30 / f.disc)
      stroke(
          d,
          Vector3d(f.ahead).cross(d),
          long * f.disc,
          width * f.disc,
          far,
          tone(BLUE(out), min(1.15, light)),
          alpha,
      )
    }
    return buildList {
      // 外から内へ、広く淡い下地を重ねる
      repeat(680) {
        val depth = it / 680.0
        val out = .185 * (1 - depth).pow(1.35) + rng.nextDouble(.004)
        add(
            band(
                out,
                rng.nextDouble(2 * PI),
                rng.nextDouble(.30, .55),
                .020 + .22 * out,
                .30,
                1.0,
                21.0 - .5 * depth,
            )
        )
      }
      // 薄い層の筋
      repeat(360) {
        val layer = rng.nextInt(15)
        val out = .007 + .0085 * layer + rng.nextDouble(-.0006, .0006)
        add(
            band(
                out,
                rng.nextDouble(2 * PI),
                rng.nextDouble(.16, .50),
                .0055,
                rng.nextDouble(.2, .5),
                rng.nextDouble(1.0, 1.3),
                20.35,
            )
        )
      }
      // 地表に接する、いちばん明るい縁
      val count = 200
      repeat(count) {
        val a = 2 * PI * (it + rng.nextDouble(-.4, .4)) / count
        add(band(.0035, a, .10, .013, .9, 1.15, 20.25))
      }
    }
  }

  /** 夜の冥王星。黒い円盤の縁に、逆光の山なみがかすかに浮かぶ。 */
  private fun night(rng: Random): List<List<Swarm.Part>> {
    fun cover(x: Double, y: Double, size: Double, turn: Double, far: Double) = Swarm.Part { scene ->
      val s = scene.t * 60
      val f = shown(s) ?: return@Part null
      val d = f.spot(x, y)
      if (aboveFloor(Vector3f(d).mul(far.toFloat())) < .01) return@Part null
      val side = Vector3d(d).cross(Vector3d(.0, 1.0, .01)).normalize()
      val along = Vector3d(side).mul(cos(turn)).add(Vector3d(side).cross(d).mul(sin(turn)))
      stroke(d, along, 1.3 * size * f.disc, size * f.disc, far, NIGHT, 1.0, soft = false)
    }
    return buildList {
      add(
          strew(rng, 190) { anywhere(rng, .86) }
              .map { cover(it.x, it.y, .16, rng.nextDouble(PI), 20.2) }
      )
      // 縁の内側を、黒い円にそろえる
      val count = 130
      for (i in 0 until count) {
        val a = 2 * PI * i / count
        add(
            listOf(
                Swarm.Part { scene ->
                  val f = shown(scene.t * 60) ?: return@Part null
                  val d = f.spot(.962 * cos(a), .962 * sin(a))
                  if (aboveFloor(Vector3f(d).mul(20f)) < .01) return@Part null
                  stroke(
                      d,
                      Vector3d(f.ahead).cross(d),
                      .085 * f.disc,
                      .074 * f.disc,
                      20.1,
                      NIGHT,
                      1.0,
                      false,
                  )
                }
            )
        )
      }
      // 逆光の斜面。縁のすぐ内側に、短く不揃いな光を散らす
      repeat(230) {
        val a = rng.nextDouble(2 * PI)
        val depth = .004 + .045 * rng.nextDouble().pow(2.2)
        val long = rng.nextDouble(.012, .05)
        val strong = rng.nextDouble(.35, 1.0) * exp(-depth / .022)
        add(
            listOf(
                Swarm.Part { scene ->
                  val s = scene.t * 60
                  val f = shown(s) ?: return@Part null
                  val d = f.spot((1 - depth) * cos(a), (1 - depth) * sin(a))
                  val light = haze(s) * strong * (around(f, d) - .45)
                  if (light < .04 || aboveFloor(Vector3f(d).mul(20f)) < .05) return@Part null
                  stroke(
                      d,
                      Vector3d(f.ahead).cross(d),
                      long * f.disc,
                      .006 * f.disc,
                      20.0,
                      tone(0x9CC4F2, light),
                      .6,
                  )
                }
            )
        )
      }
    }
  }

  /** 縁からのぞく太陽。 */
  private fun dawn(rng: Random): List<Swarm.Part> =
      flare(rng, 19.9, 4.2, 0x4F8DEB) { scene ->
        val s = scene.t * 60
        val f = shown(s) ?: return@flare null
        val d = f.toSky(sunward)
        val light = ramp(d.angle(f.ahead) / f.disc, .985, 1.02) * (1 - ramp(s, 150.0, 157.0))
        if (light < .05) null else d to light
      }

  // ---- 星空

  fun stars(s: Double) = 1 - .35 * ramp(s, 112.0, 122.0) + .35 * ramp(s, 150.0, 160.0)

  /** 天の川。日食の暗がりでいちばん明るく、氷原を離れる前に消す。 */
  fun sky(s: Double) = 1 - ramp(s, 101.0, LEAVE)

  fun veil(p: Vector3f, s: Double): Double {
    val d = Vector3d(p).normalize()
    if (lit(s) > GONE) {
      if (d.angle(charonAt) < CHARON * 1.02) return .0
      if (asin(d.y.coerceIn(-1.0, 1.0)) < skylineAt(d) + .012) return .0
    }
    // 星を送り直す間にも縁は動くので、少し先まで見て隠す
    return (0..1).minOf { ahead ->
      val f = shown(s + ahead * .6) ?: return@minOf 1.0
      ramp(d.angle(f.ahead) / f.disc, 1.03, 1.12)
    }
  }

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_978)
    return buildList {
      addAll(land(rng))
      add(sunSpot(rng))
      addAll(charonParts(rng))
      addAll(night(rng))
      for (part in veilRing(rng)) add(listOf(part))
      add(dawn(rng))
    }
  }
}
