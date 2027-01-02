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
import org.joml.Vector2d
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 火星の大地で見る青い夕焼けと、月の大地で見上げる地球。
 *
 * 前半は空を覆う塵の色を時刻で変え、後半は黒い空に球の地球を浮かべる。板は前半と後半で使い回す。
 */
internal object MarsAndMoon {
  /** 火星の空が消えてから、月の星空が現れるまでの境目。 */
  private const val TURN = 65.5

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_877)
    val (rock, face) = Sphere(rng, 130, 260, 150, ::potato).parts({ phobos(it) }, ::rock)
    val mars = sky(rng) + sunset(rng) + hills(rng, MARS) + rock + face + star()
    val (ball, skin) = Sphere(rng, 380, 1180, 400).parts({ earth(it) }, ::ground)
    val moon =
        hills(rng, MOON) + ball + skin + clouds(rng) + air(rng) + sun(rng) + corona(rng) + ring(rng)
    return relay(mars, moon, TURN).map(::listOf)
  }

  // ---- 火星の空

  /** 沈む太陽の高さ（度）と方位。 */
  private val sinking = Curve(.0 to 21.0, 8.0 to 18.5, 30.0 to 8.5, 46.0 to .5, 54.0 to -4.0)
  private const val WEST = 268.0

  /** 板は少しずつ出るので、空と丘を暗いまま敷き終えるこの時刻から、一斉に明るくする。 */
  const val DAWN = 3.7

  /** 昼の明るさ。映り始めは黒い空から明け、日が沈むと夜になる。 */
  private val day =
      Curve(
          DAWN to .0,
          7.7 to 1.0,
          24.0 to .92,
          38.0 to .72,
          47.0 to .44,
          55.0 to .19,
          63.0 to .0,
      )

  /** 太陽の周りの青さ。 */
  private val blue = Curve(4.0 to .22, 16.0 to .45, 30.0 to .85, 44.0 to 1.0, 62.0 to .8)

  private val dusty = Palette(-.05 to 0xD8A070, .12 to 0xCB9062, .40 to 0xAE7549, 1.0 to 0x8A5836)
  private val dusk = Palette(-.05 to 0x9C5E40, .15 to 0x84492F, .45 to 0x5E3324, 1.0 to 0x42241C)

  private val lowSun = Shared { s -> Vector3d(Sky.horizontal(WEST, sinking(s))) }

  /** 向き [p] の空の色。太陽のまわりだけが青い。 */
  private fun dust(s: Double, p: Vector3d, grain: Double): Int? {
    val light = day(s)
    if (light < UNSEEN && s > DAWN + 1) return null
    val sun = lowSun(s)
    val away = Math.toDegrees(p.angle(sun))
    // 光は沈む太陽の上へ、縦に長く広がる
    val side =
        Math.toDegrees(abs(atan2(p.x, -p.z) - atan2(sun.x, -sun.z)).let { min(it, 2 * PI - it) })
    val shape = hypot(side, .62 * (away * away - side * side).coerceAtLeast(.0).pow(.5))
    val late = ramp(s, 14.0, 46.0)
    val base = mixColor(dusty(p.y), dusk(p.y), late)
    val wide = blue(s) * exp(-(shape / 21).pow(1.7))
    val near = blue(s) * exp(-(shape / 8).pow(1.5))
    val color = mixColor(mixColor(base, 0x6F9CC6, .92 * wide), 0xCFE6FA, .80 * near)
    // 太陽から遠い空ほど早く暮れる
    val dim = light.pow(1 + .5 * late * (1 - exp(-(away / 55).pow(2))))
    val glow = 1 + .9 * late * wide
    return Projector.dim(color, min(1.0, dim * glow) * (.992 + .016 * grain))
  }

  private const val SKY = 27.0

  /** 空を覆う塵。濃い下地の上に淡い板を重ね、太陽の近くは細かくする。 */
  private fun sky(rng: Random): List<Swarm.Part> {
    fun dome(): Vector3d {
      // 高さの正弦を一様に引くと、空の面に一様に散る
      val (a, y) = rng.nextDouble(2 * PI) to rng.nextDouble(-.07, 1.0)
      val flat = sqrt(1 - y * y)
      return Vector3d(flat * cos(a), y, flat * sin(a))
    }
    fun west(count: Int) =
        List(count) {
          val x = 38 * (rng.nextDouble() + rng.nextDouble() - 1)
          val y = 52 * rng.nextDouble() * rng.nextDouble() + rng.nextDouble(-3.0, 6.0)
          Vector3d(Sky.horizontal(WEST + x, y))
        }
    fun plate(p: Vector3d, size: Double, flat: Double, alpha: Double, far: Double): Swarm.Part {
      val (turn, grain) = rng.nextDouble(PI) to rng.nextDouble()
      // 板の下の端が床に重ならない高さまで持ち上げる
      val low = (-1.3 + .5 * size * flat * sqrt(1 - p.y * p.y)) / far
      val q = Vector3d(p.x, max(p.y, low), p.z).normalize()
      val at = Vector3f(Vector3d(q).mul(far))
      return Swarm.Part { scene ->
        dust(scene.t * 60, q, grain)?.let {
          glow(at, Sky.level(at), size, size * flat, turn, it, alpha)
        }
      }
    }
    // 地平線のすぐ上は、横に寝かせた帯で埋める
    val rim =
        List(110) { i ->
          val a = 2 * PI * (i + rng.nextDouble(-.5, .5)) / 110
          val (tall, grain) = rng.nextDouble(3.0, 5.0) to rng.nextDouble()
          val p = Vector3d(sin(a), (-1.3 + tall / 2) / SKY, -cos(a)).normalize()
          val at = Vector3f(p).mul((SKY + 1.5).toFloat())
          Swarm.Part { scene ->
            dust(scene.t * 60, p, grain)?.let {
              glow(at, Sky.level(at), 8.0, 1.41 * tall, .0, it, .85)
            }
          }
        }
    return rim +
        spread(430, ::dome).map {
          plate(it, rng.nextDouble(12.0, 15.5), rng.nextDouble(.75, 1.0), .82, SKY + 1)
        } +
        spread(560, ::dome).map {
          plate(
              it,
              rng.nextDouble(7.0, 11.0),
              rng.nextDouble(.62, .95),
              rng.nextDouble(.22, .36),
              SKY,
          )
        } +
        west(460).map {
          plate(
              it,
              rng.nextDouble(3.2, 6.0),
              rng.nextDouble(.62, .95),
              rng.nextDouble(.16, .28),
              SKY - .5,
          )
        }
  }

  /** 塵に透けた小さな太陽。にじみの上に、角のない円を置く。 */
  private fun sunset(rng: Random): List<Swarm.Part> {
    val halo =
        List(30) { i ->
          val turn = rng.nextDouble(PI)
          val grow = (i + 1) / 30.0
          Swarm.Part { scene ->
            val s = scene.t * 60
            val lit = ramp(s, DAWN, 7.2)
            if (s > 54) return@Part null
            val p = Vector3f(lowSun(s)).mul((25.3 + .5 * grow).toFloat())
            // 沈むにつれて縮め、丘の下の床際へはみ出させない
            val size = (.95 + 2.9 * grow.pow(1.6)) * ramp(sinking(s), -3.2, 1.0)
            if (size < .1) return@Part null
            val color =
                mixColor(
                    Projector.dim(0xE6F3FF, lit),
                    dust(s, lowSun(s), .5) ?: 0,
                    max(1 - lit, grow.pow(.7)),
                )
            glow(p, LEVEL_X, size, size, turn, color, .15 + .12 * (1 - grow))
          }
        }
    // 丘にすっかり隠れたら消す
    fun lit(s: Double) = ramp(s, DAWN, 7.2)
    val core =
        disc(
            rng,
            { s -> if (sinking(s) < -2) null else Place(Vector3d(lowSun(s)).mul(25.0), .44) },
        ) {
          Projector.dim(0xF7FBFF, lit(it))
        }
    return halo + core
  }

  /** 宵の明星のように光る地球。 */
  private fun star() =
      List(7) { i ->
        Swarm.Part { scene ->
          val s = scene.t * 60
          val light = ramp(s, 46.0, 51.0) * (1 - ramp(s, 60.0, 63.5))
          val p = Vector3f(Sky.horizontal(WEST - 15, 25.0 - .12 * (s - 46))).mul(21f + .01f * i)
          val alpha = light * if (i < 4) .9 else .17
          if (alpha < .13) return@Part null
          if (i < 4) dot(p, .17, 0xCFE4FF, alpha, i * .4)
          else dot(p, .26 + .1 * i, 0x4E7CC0, alpha, i * .55)
        }
      }

  // ---- 大地

  private class Land(val near: (Double) -> Double, val far: (Double) -> Double, val color: Tint)

  private fun interface Tint {
    /** 方位 [a]（ラジアン）、尾根からの深さ [v]（0〜1）の色。 */
    fun at(s: Double, a: Double, v: Double, far: Boolean, grain: Double): Int?
  }

  private val rough = Noise(34)

  private fun round(a: Double, scale: Double, layer: Double, octaves: Int) =
      rough.rough(scale * cos(a) + 40, scale * sin(a) + 40, layer, octaves)

  /** 平らな頂の台地と、なだらかな砂丘。 */
  private val MARS =
      Land(
          { a -> .15 + 1.0 * round(a, 2.6, 3.0, 3) },
          { a -> .75 + 1.25 * ramp(round(a, 3.2, 9.0, 2), -.14, .26) + .3 * round(a, 9.0, 5.0, 2) },
      ) { s, a, v, far, grain ->
        val light = day(s)
        if (light < UNSEEN && s > DAWN + 1) return@Land null
        val warm = exp(-((a - Math.toRadians(WEST)) / .7).pow(2)) * ramp(s, 20.0, 44.0)
        val rust = mixColor(if (far) 0x96583A else 0x6E3520, 0x3A1A12, .40 * v + .10 * grain)
        val color = mixColor(rust, 0x5E6C84, .40 * warm * (if (far) 1.0 else .5) * (1 - v))
        Projector.dim(color, light.pow(.9) * if (far) .86 else .74)
      }

  /** 丸い丘の連なる月の地平線。太陽、地球の光、食の赤い光の順に照らされる。 */
  private val MOON =
      Land(
          { a -> .1 + 1.1 * round(a, 2.2, 21.0, 2) },
          { a -> .9 + 1.9 * round(a, 3.0, 31.0, 3) },
      ) { s, a, v, far, grain ->
        val shown = appear(s)
        if (shown < UNSEEN) return@Land null
        val high = sunlight(s)
        val earthlit = .30 * (.5 - .5 * cos(phase(s)))
        val red = fire(s)
        val lump = .5 + .5 * rough(14 * cos(a) + 9, 14 * sin(a), 5 * v)
        val relief = (.62 + .38 * lump) * (1 - .35 * v) * (.96 + .08 * grain) * if (far) 1.0 else .8
        fun add(k: Int) =
            (((0xA8A29A shr k and 255) * .78 * high) +
                    ((0x7C90B8 shr k and 255) * earthlit) +
                    ((0xC2421C shr k and 255) * .42 * red) +
                    7)
                .times(relief * shown)
                .toInt()
                .coerceIn(0, 255) shl k
        add(16) or add(8) or add(0)
      }

  private const val FLOOR = -3.6

  private fun hills(rng: Random, land: Land): List<Swarm.Part> {
    fun ridge(far: Boolean, body: Int, crest: Int): List<Swarm.Part> {
      val top = if (far) land.far else land.near
      val radius = if (far) 21.0 else 20.4
      // 遠い丘の裾は、手前の丘が隠す
      val floor = if (far) -1.0 else FLOOR
      val rows = if (far) 3 else 4
      fun point(a: Double, y: Double) =
          Vector3f((radius * sin(a)).toFloat(), y.toFloat(), (-radius * cos(a)).toFloat())
      fun block(a: Double, half: Double, top: Double, tall: Double, slope: Double): Swarm.Part {
        val at = point(a, top - tall / 2).mul((1 + .004 * rng.nextDouble()).toFloat())
        val along = point(a + .01, top + .01 * slope).sub(point(a - .01, top - .01 * slope))
        val v = Show.clamp((top(a) - top + tall / 2) / 2.6)
        val (grain, turn) = rng.nextDouble() to rng.nextDouble(-.05, .05)
        // 板は内側の四角の√2倍で指定する
        val (long, high) = 1.414 * 2 * half * radius to 1.414 * tall
        return Swarm.Part { scene ->
          land.color.at(scene.t * 60, a, v, far, grain)?.let {
            glow(at, along, long, high, turn, it, .82)
          }
        }
      }
      val fill =
          List(body) { i ->
            // 段に分けて、床から稜線まで隙間なく埋める
            val a =
                2 * PI * (i / rows + i % rows / rows.toDouble() + rng.nextDouble(-.2, .2)) /
                    (body / rows)
            val half = 2 * PI / (body / rows) * rng.nextDouble(.72, .95)
            val roof = max(floor + .3, (-4..4).minOf { top(a + it * half / 4) } - .06)
            val step = (roof - floor) / rows
            val up = min(roof, floor + step * (i % rows + 1.25 + rng.nextDouble(.0, .25)))
            block(a, half, up, min(1.75 * step, up - floor), .0)
          }
      val line =
          List(crest) { i ->
            val a = 2 * PI * (i + rng.nextDouble(-.4, .4)) / crest
            val half = 2 * PI / crest * rng.nextDouble(.75, 1.2)
            val slope = (top(a + half) - top(a - half)) / (2 * half)
            val dip = max(.0, top(a) - (top(a + half) + top(a - half)) / 2)
            // 急な斜面ほど厚くして、柱との間を埋める
            val deep = min(rng.nextDouble(.50, .80) + .12 * abs(slope), .8 * (top(a) - floor))
            block(a, half, top(a) - .6 * dip - rng.nextDouble(.0, .03), deep, slope)
          }
      return fill + line
    }
    return ridge(true, 225, 180) + ridge(false, 220, 130)
  }

  // ---- フォボス

  /** 西から昇り、頭上の少し南を越えて東へ沈む。 */
  val phobos = Shared { s ->
    if (s < 28.5 || s > 64 || day(s) < UNSEEN) null
    else {
      fun way(s: Double): Vector3d {
        val turn = Math.toRadians(-6 + 186 * Show.clamp((s - 28) / 37))
        val lean = Math.toRadians(17.0)
        return Vector3d(
            -cos(turn),
            sin(turn) * cos(lean),
            sin(turn) * sin(lean),
        )
      }
      val p = way(s)
      // 頭上ほど近く、大きく見える
      Place(p.mul(19.8), 1.1 + .8 * max(.0, p.y / 19.8), way(s + .5).sub(way(s - .5)))
    }
  }

  private fun potato(a: Double) =
      (1 / hypot(cos(a), sin(a) / .74)) *
          (1 + .045 * sin(2 * a + .8) + .035 * sin(3 * a + 2.1) + .018 * sin(5 * a)) *
          // 片側の端をえぐる大きなクレーター
          (1 - .13 * exp(-((a - .35) / .34).pow(2)))

  /** クレーターの位置・大きさ・深さ。 */
  private val craters =
      Random(77).let { rng ->
        List(17) {
          val (a, d) = rng.nextDouble(2 * PI) to .86 * sqrt(rng.nextDouble())
          doubleArrayOf(d * cos(a), d * sin(a), rng.nextDouble(.09, .21), rng.nextDouble(.4, .9))
        } + doubleArrayOf(.66, .24, .38, 1.0)
      }

  private fun rock(s: Double, x: Double, y: Double, z: Double, grain: Double): Int? {
    val p = phobos(s) ?: return null
    val sun = lowSun(s)
    var (nx, ny) = x to y
    for ((cx, cy, size, deep) in craters) {
      val (dx, dy) = x - cx to y - cy
      val d = hypot(dx, dy) / size
      // くぼみの斜面は、真ん中へ向けて傾く
      if (d < 1.25) {
        val slope = deep * (if (d < 1) d * 1.1 else -2.2 * (1.25 - d))
        nx -= slope * dx / (d * size + 1e-6)
        ny -= slope * dy / (d * size + 1e-6)
      }
    }
    val n = p.way(nx, ny).sub(Vector3d(p.ahead).mul(z + .15)).normalize()
    val lit = max(.0, n.dot(sun))
    // 西の低い空では逆光になるので、火星の照り返しで形を見せる
    val shine = .26 + .20 * max(.0, -n.y)
    val tone = mixColor(0xB59C86, 0x8F7A6C, grain)
    val bright = (shine + 1.0 * lit.pow(.8)) * (.84 + .16 * z)
    return Projector.dim(tone, bright * min(1.0, .25 + 1.7 * day(s)) * ramp(day(s), .0, .05))
  }

  // ---- 地球

  private const val SOUTH = 192.0
  private const val HEIGHT = 54.0
  private const val FAR = 20.3
  private const val SIZE = 5.0

  private fun appear(s: Double) = ramp(s, 67.0, 72.0) * (1 - ramp(s, 157.0, 164.0))

  private val home =
      Place(
          Vector3d(Sky.horizontal(SOUTH, HEIGHT)).mul(FAR),
          SIZE,
      )

  val earth = Shared { s -> if (s < 70 || appear(s) < UNSEEN) null else home }

  /**
   * 地球から見て、太陽がどこにいるか（度）。0で地球の真後ろ、180で見る人の真後ろ。
   *
   * 三日月から満ち、欠けて、360で地球の裏へ入る。
   */
  private val turning =
      Curve(
          68.0 to 42.0,
          80.0 to 62.0,
          94.0 to 118.0,
          104.0 to 170.0,
          110.0 to 196.0,
          119.0 to 270.0,
          127.0 to 327.0,
          133.0 to 347.0,
          140.0 to 356.0,
          150.0 to 361.0,
          168.0 to 365.0,
      )

  private fun phase(s: Double) = Math.toRadians(turning(s))

  /** 空での太陽の向き。地球を通る大円を、東から西へ回る。 */
  private val sunny = Shared { s ->
    val a = phase(s)
    Vector3d(home.ahead)
        .mul(cos(a))
        .add(Vector3d(home.right).mul(sin(a)))
        .add(Vector3d(home.up).mul(.05 * sin(a)))
        .normalize()
  }

  /** 地球の輪郭から、太陽がどれだけ外にいるか。0で隠れきり、1で全部見える。 */
  private fun outside(s: Double): Double {
    val off = sunny(s).angle(home.ahead)
    val edge = asin(SIZE / FAR)
    return if (cos(phase(s)) < 0) 1.0 else ramp(off, edge - .030, edge + .045)
  }

  private fun sunlight(s: Double) = ramp(sunny(s).y, -.03, .30) * outside(s)

  /** 皆既の間の、赤い輪の強さ。 */
  fun fire(s: Double) = ramp(s, 131.5, 139.0) * (1 - ramp(s, 154.0, 163.0))

  private val globe = Atlas

  /** 面の点を、経度と緯度（度）へ。自転で模様が東へ流れる。 */
  private fun spin(s: Double) = 130.0 - 2.6 * (s - 106)

  private const val ROLL = -.20
  private const val NOD = .20

  private fun onGlobe(s: Double, x: Double, y: Double, z: Double): Vector2d {
    val (u, v) = x * cos(ROLL) + y * sin(ROLL) to -x * sin(ROLL) + y * cos(ROLL)
    val (h, w) = v * cos(NOD) + z * sin(NOD) to -v * sin(NOD) + z * cos(NOD)
    return Vector2d(
        Math.toDegrees(atan2(u, w)) + spin(s),
        Math.toDegrees(asin(h.coerceIn(-1.0, 1.0))),
    )
  }

  /** [onGlobe] の逆。 */
  private fun fromGlobe(s: Double, lon: Double, lat: Double): Vector3d {
    val (a, b) = Math.toRadians(lon - spin(s)) to Math.toRadians(lat)
    val (u, h, w) = Triple(cos(b) * sin(a), sin(b), cos(b) * cos(a))
    val (v, z) = h * cos(NOD) - w * sin(NOD) to h * sin(NOD) + w * cos(NOD)
    return Vector3d(u * cos(ROLL) - v * sin(ROLL), u * sin(ROLL) + v * cos(ROLL), z)
  }

  /** 昼の側の明るさ。夜との境はやわらかい。 */
  private fun daylight(s: Double, x: Double, y: Double, z: Double): Double {
    val a = phase(s)
    val d = x * sin(a) + y * .05 * sin(a) - z * cos(a)
    return ramp(d, -.10, .30) * (.42 + .58 * max(.0, d).pow(.6))
  }

  private fun ground(s: Double, x: Double, y: Double, z: Double, grain: Double): Int? {
    if (appear(s) < UNSEEN) return null
    val lit = daylight(s, x, y, z) * outside(s)
    if (lit < .01) return 0x010103
    val q = onGlobe(s, x, y, z)
    val cloud = globe.cloud(q.x, q.y)
    val (land, soil) = globe.land(q.x, q.y) to globe.soil(q.x, q.y)
    val sea = mixColor(0x0C3A86, 0x1C6CB8, Show.clamp(.5 - abs(q.y) / 70 + .5 * lit))
    var color = mixColor(sea, soil, ramp(land, .32, .68))
    color = mixColor(color, 0xF6FAFF, .80 * cloud)
    // 大気を斜めに見通す縁ほど、青白くかすむ
    color = mixColor(color, 0x86BCF6, .70 * (1 - z).pow(2.2))
    return Projector.dim(color, appear(s) * lit * (.97 + .06 * grain) * 1.02)
  }

  /** 雲の筋。地球と一緒に回り、渦や帯の流れに沿う。 */
  private fun clouds(rng: Random): List<Swarm.Part> {
    val spots = ArrayList<DoubleArray>()
    while (spots.size < 950) {
      val lat = Math.toDegrees(asin(rng.nextDouble(-.97, .97)))
      val lon = rng.nextDouble(360.0)
      val thick = globe.cloud(lon, lat)
      if (thick > rng.nextDouble(.12, .75)) spots += doubleArrayOf(lon, lat, thick)
    }
    return spots.map { (lon, lat, thick) ->
      val flow = globe.flow(lon, lat) + rng.nextDouble(-.14, .14)
      val long = rng.nextDouble(.11, .25)
      val wide = long * rng.nextDouble(.10, .20)
      val step = 2.0
      val (lon2, lat2) =
          lon + step * cos(flow) / cos(Math.toRadians(lat)).coerceAtLeast(.2) to
              lat + step * sin(flow)
      val (grain, lift) = rng.nextDouble() to rng.nextDouble(.0, .12)
      val alpha = rng.nextDouble(.13, .22) + .34 * thick
      Swarm.Part { scene ->
        val s = scene.t * 60
        val p = earth(s) ?: return@Part null
        val n = fromGlobe(s, lon, lat)
        if (n.z < .16) return@Part null
        val lit = daylight(s, n.x, n.y, n.z) * outside(s)
        if (lit < .10) return@Part null
        val m = fromGlobe(s, lon2, lat2).sub(n).div(Math.toRadians(step))
        val short = hypot(m.x, m.y)
        val color = mixColor(mixColor(0xFFFFFF, 0xDCE8F6, grain), 0x9CC8F8, .6 * (1 - n.z).pow(2))
        val length = long * max(.3, short)
        if (hypot(n.x, n.y) + length / 2 > .97) return@Part null
        p.needle(
                p.at(n.x, n.y, (.46 + lift) * SIZE / 4),
                p.way(m.x, m.y),
                length * SIZE,
                min(wide, length / 2.5) * SIZE * (.45 + .55 * n.z),
                Swarm.argb(Projector.dim(color, appear(s) * lit), alpha * ramp(n.z, .05, .4)),
            )
            .takeIf { it.argb ushr 24 > 30 }
      }
    }
  }

  /** 昼の側の縁をつつむ、薄い大気。 */
  private fun air(rng: Random) =
      List(190) { i ->
        val a = 2 * PI * (i + rng.nextDouble(-1.0, 1.0)) / 190
        val far = rng.nextDouble(.995, 1.035)
        val long = rng.nextDouble(.20, .36)
        val wide = rng.nextDouble(.025, .06)
        val alpha = rng.nextDouble(.16, .26) * (1.35 - 10 * (far - 1))
        Swarm.Part { scene ->
          val s = scene.t * 60
          val p = earth(s) ?: return@Part null
          val (x, y) = cos(a) to sin(a)
          val lit = daylight(s, x, y, .05).pow(.7) * outside(s) * appear(s)
          if (lit < .06) return@Part null
          p.needle(
              p.at(x * far, y * far, .1),
              p.way(-y, x),
              long * SIZE,
              wide * SIZE,
              Swarm.argb(Projector.dim(0x5E9CF0, lit), max(.13, alpha)),
          )
        }
      }

  // ---- 太陽と食

  private const val BEHIND = 21.9

  private fun up(s: Double) =
      // 地球の裏へ入りきったら、明かりごと消す
      if (s > 142) .0 else ramp(sunny(s).y, .02, .10) * appear(s)

  private fun sun(rng: Random): List<Swarm.Part> {
    val halo =
        List(18) { i ->
          val turn = rng.nextDouble(PI)
          Swarm.Part { scene ->
            val s = scene.t * 60
            val up = up(s)
            if (up < .15) return@Part null
            val p = Vector3f(Vector3d(sunny(s)).mul(BEHIND + .01 * (26 - i)))
            val size = 1.5 + 2.4 * (18 - i) / 18.0
            val warm = mixColor(0x0C0B10, 0x6C675E, (i / 18.0).pow(1.5))
            glow(p, LEVEL_X, size, size, turn, Projector.dim(warm, up), .16)
          }
        }
    val core =
        disc(rng, { s -> if (up(s) < .15) null else Place(Vector3d(sunny(s)).mul(BEHIND), .62) }) {
          Projector.dim(0xFFFDF4, up(it))
        }
    return halo + core
  }

  /** 地球の裏の太陽から広がるコロナ。奥の空にだけ重なる。 */
  private fun corona(rng: Random) =
      List(330) { i ->
        val a = rng.nextDouble(2 * PI)
        val bed = i < 250
        // 太陽の赤道の側へ長く伸びる
        val stretch = .55 + .75 * abs(cos(a)).pow(1.6)
        val long = (if (bed) rng.nextDouble(.45, 1.1) else rng.nextDouble(.5, 1.0)) * stretch
        val wide = if (bed) rng.nextDouble(.22, .46) else rng.nextDouble(.09, .20)
        val alpha = if (bed) rng.nextDouble(.13, .17) else rng.nextDouble(.13, .17)
        val (late, lean) = rng.nextDouble() to rng.nextDouble(-.12, .12)
        Swarm.Part { scene ->
          val s = scene.t * 60
          val on =
              ramp(s, 130.0 + 5 * late, 137.0 + 6 * late) * (1 - ramp(s, 152.0, 159.0 + 3 * late))
          if (on < .05) return@Part null
          val p = home
          val out = p.way(cos(a), sin(a))
          val ahead = p.way(cos(a + lean), sin(a + lean))
          val from = if (bed) .78 else .86
          val middle = Vector3d(out).mul(from).add(Vector3d(ahead).mul(long / 2)).mul(SIZE)
          val at = middle.add(p.center).mul(BEHIND / FAR)
          val scale = SIZE * BEHIND / FAR
          val tone = if (bed) 0x38404E else mixColor(0x59657A, 0x7A7068, late)
          p.needle(
              at,
              ahead,
              long * scale,
              wide * scale,
              Swarm.argb(Projector.dim(tone, on * (1.25 - .62 * long)), alpha),
          )
        }
      }

  /** 大気を通り抜けた、世界中の夕焼けと朝焼けの光。太陽に近い側ほど明るく、雲のある所で途切れる。 */
  private fun ring(rng: Random): List<Swarm.Part> {
    val uneven = Noise(5)
    return List(800) { i ->
      val kind = if (i < 240) 0 else if (i < 520) 1 else 2
      val a = rng.nextDouble(2 * PI)
      val far =
          when (kind) {
            0 -> rng.nextDouble(.975, 1.060)
            1 -> rng.nextDouble(.985, 1.024)
            else -> rng.nextDouble(.992, 1.010)
          }
      val long =
          when (kind) {
            0 -> rng.nextDouble(.32, .58)
            1 -> rng.nextDouble(.16, .36)
            else -> rng.nextDouble(.09, .24)
          }
      val wide =
          when (kind) {
            0 -> rng.nextDouble(.06, .15)
            1 -> rng.nextDouble(.022, .05)
            else -> rng.nextDouble(.010, .024)
          }
      val alpha =
          when (kind) {
            0 -> rng.nextDouble(.15, .22)
            1 -> rng.nextDouble(.24, .42)
            else -> rng.nextDouble(.40, .80)
          }
      val (grain, late) = rng.nextDouble() to rng.nextDouble()
      Swarm.Part { scene ->
        val s = scene.t * 60
        val p = home
        val side = (turning(s) - 360) / 13
        val toward = max(.0, 1 + .55 * side.coerceIn(-1.0, 1.0) * cos(a))
        val patch = .86 + .55 * uneven(2.2 * cos(a) + 9, 2.2 * sin(a) + 9, .05 * s)
        val fleck = .90 + .55 * uneven(9 * cos(a) + 50, 9 * sin(a) + 50, .03 * s)
        val power = Show.clamp(1.35 * fire(s) - .35 * late) * toward * patch * fleck
        val lit = alpha * min(1.25, power)
        if (lit < .13 || power < .12) return@Part null
        val color =
            when (kind) {
              // 外へ離れるほど暗く、空に溶かす
              0 -> mixColor(0x8E2208, 0x2A0604, ramp(far, .99, 1.055))
              1 -> mixColor(0xC22A0C, 0xF26420, grain)
              else -> mixColor(0xFF8A3A, 0xFFD79A, grain * Show.clamp(power))
            }
        p.needle(
            p.at(cos(a) * far, sin(a) * far, (.56 + .04 * kind) * SIZE / 4),
            p.way(-sin(a), cos(a)),
            long * SIZE,
            wide * SIZE * (.7 + .3 * min(1.0, power)),
            Swarm.argb(color, min(.9, lit)),
        )
      }
    }
  }

  /** 向き [p] の星が、地球に隠されずに残る割合。 */
  fun veil(p: Vector3f, s: Double): Double {
    // 丘の下の床際には、星も天の川も出さない
    if (p.y < -.035) return .0
    if (s < 70 || appear(s) < UNSEEN) return 1.0
    val off = Vector3d(p).angle(home.ahead)
    val edge = atan2(SIZE, FAR)
    // 太陽は星の板より奥にあるので、手前の星を消しておく
    if (up(s) >= .15 && Vector3d(p).angle(sunny(s)) < .05) return .0
    return 1 - ramp(s, 70.0, 72.0) * (1 - ramp(off, edge, edge + .01))
  }
}
