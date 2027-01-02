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
 * 横倒しの天王星と環、海王星とトリトン、ふり返って見る小さな地球。
 *
 * 惑星は点のような大きさから近づき、また遠ざかる。薄くして出し入れしないので、面が割れて見えない。
 */
internal object IceGiants {
  /** 天王星の板を、海王星に引き継ぐ時刻。 */
  private const val TURN = 72.0

  /** 環の板を、光の帯に引き継ぐ時刻。 */
  private const val LOOK_BACK = 110.0

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_989)
    val (pale, mist) = Sphere(rng, 300, 620, 340).parts({ uranus(it) }, ::haze)
    val (deep, storm) = Sphere(rng, 360, 860, 380).parts({ neptune(it) }, ::cobalt)
    val (ice, frost) = Sphere(rng, 150, 420, 200).parts({ triton(it) }, ::pink)
    val first = pale + mist + moons(rng)
    val second = deep + storm + cirrus(rng) + ice + frost + plumes(rng)
    return (relay(first, second, TURN) +
            relay(rings(rng), beams(rng), LOOK_BACK) +
            sun(rng) +
            dot())
        .map(::listOf)
  }

  // ---- 天王星

  /** 惑星の半径（ブロック）。はじめは星のように小さい。 */
  private val near =
      Curve(
          3.0 to .05,
          9.0 to .12,
          18.0 to .55,
          27.0 to 1.7,
          36.0 to 3.2,
          46.0 to 3.75,
          58.0 to 3.85,
          64.0 to 2.3,
          69.0 to .6,
          71.5 to .05,
      )

  val uranus = Shared { s ->
    if (s < 3 || s > 71.4) null
    else {
      val high = Curve(.0 to 56.0, 36.0 to 62.0, 58.0 to 66.0, 72.0 to 84.0)(s)
      Place(Vector3d(Sky.horizontal(180.0, high)).mul(FAR), near(s))
    }
  }
  private const val FAR = 20.5

  /** 環の面が、視線に直角な向きからどれだけ傾くか。近づくにつれて正面を向き、車輪のように立ちあがる。 */
  private val lean =
      Curve(.0 to 1.20, 20.0 to 1.08, 30.0 to .62, 40.0 to .26, 50.0 to .13, 72.0 to .16)
  private const val TILT = .34

  /** 環の面の点。[a] は回る角で、[r] は惑星の半径を1とする。 */
  private class Wheel(val p: Place, lean: Double) {
    private val long = p.way(sin(TILT), cos(TILT))
    private val short =
        p.way(cos(TILT), -sin(TILT)).mul(cos(lean)).add(Vector3d(p.ahead).mul(sin(lean)))
    private val pole = Vector3d(long).cross(short)

    fun way(a: Double): Vector3d = Vector3d(long).mul(cos(a)).add(Vector3d(short).mul(sin(a)))

    fun at(r: Double, a: Double): Vector3d = way(a).mul(r * p.size).add(p.center)

    /** 面に寝かせた、接線方向の光。 */
    fun strand(r: Double, a: Double, length: Double, width: Double, argb: Int): Swarm.Pose {
      val facing = if (pole.dot(p.ahead) > 0) pole else Vector3d(pole).negate()
      return Swarm.Pose(
          Cut.needle(length, width)
              .at(Vector3f(at(r, a)), Sky.facing(Vector3f(facing), Vector3f(way(a + PI / 2)))),
          argb,
      )
    }
  }

  private val wheel = Shared { s -> uranus(s)?.let { Wheel(it, lean(s)) } }

  private fun haze(s: Double, x: Double, y: Double, z: Double, grain: Double): Int {
    // 自転の軸はほぼこちらを向き、縞も極を囲む輪になる
    val (px, py) = .30 to .16
    val pole = x * px + y * py + z * sqrt(1 - px * px - py * py)
    val band = .030 * sin(11 * pole + .8) + .018 * sin(23 * pole)
    val cap = ramp(pole, .55, 1.0)
    val lit = max(.0, x * -.34 + y * .20 + z * .92)
    val tone = mixColor(mixColor(0x5FB4C4, 0x9CDCE2, .35 + .65 * lit), 0xDDF4F2, .62 * cap)
    val shade = (.10 + .95 * lit.pow(.75)) * (1 + band) * (.994 + .012 * grain)
    return Projector.dim(
        mixColor(tone, 0x2C6F92, .55 * (1 - z).pow(2.0)),
        shade * ramp(s, 3.0, 5.0),
    )
  }

  /** 環の半径（惑星の半径が1）、幅、明るさ。内側の塵の環から、淡く広い外の2本まで。 */
  val RINGS =
      listOf(
          doubleArrayOf(1.50, .070, .32),
          doubleArrayOf(1.637, .007, .52),
          doubleArrayOf(1.662, .007, .48),
          doubleArrayOf(1.690, .009, .56),
          doubleArrayOf(1.755, .014, .74),
          doubleArrayOf(1.800, .013, .68),
          doubleArrayOf(1.848, .008, .52),
          doubleArrayOf(1.878, .010, .64),
          doubleArrayOf(1.912, .009, .66),
          doubleArrayOf(1.962, .006, .42),
          doubleArrayOf(2.030, .030, 1.0),
          doubleArrayOf(2.56, .110, .30),
          doubleArrayOf(3.25, .170, .28),
      )

  private fun rings(rng: Random): List<Swarm.Part> {
    val uneven = Noise(13)
    fun strand(
        r: Double,
        long: Double,
        wide: Double,
        alpha: Double,
        tone: Int,
        seed: Double,
        patchy: Double,
    ): Swarm.Part {
      val (phase, late) = rng.nextDouble(2 * PI) to rng.nextDouble()
      val speed = .16 * r.pow(-1.5)
      return Swarm.Part { scene ->
        val s = scene.t * 60
        val w = wheel(s) ?: return@Part null
        if (w.p.size < .35 + .5 * late) return@Part null
        val a = phase + speed * s
        // 粒の集まり方にむらがあり、所々で細く、途切れる。むらも環と一緒に回る
        val clump =
            1 - .3 * patchy +
                patchy * uneven(3.1 * cos(phase) + seed, 3.1 * sin(phase) + seed, seed)
        val lit = alpha * clump
        if (lit < .125) return@Part null
        // 光の来る左側ほど明るい
        val bright = .80 + .20 * cos(a - 2.0)
        w.strand(
            r,
            a,
            long * w.p.size,
            max(.020, wide * w.p.size * (.65 + .45 * clump)),
            Swarm.argb(Projector.dim(tone, bright), min(.85, lit)),
        )
      }
    }
    val lines = RINGS.flatMapIndexed { k, (r, width, light) ->
      val dusty = width > .05
      val count = (r * if (dusty) 62 else if (width > .02) 80 else 42).toInt()
      List(count) {
        val off = rng.nextDouble(-.5, .5) + rng.nextDouble(-.5, .5)
        val grain = rng.nextDouble()
        val tone = mixColor(0x8F97A3, if (grain < .5) 0xB9B2A8 else 0xC6D2DC, abs(2 * grain - 1))
        if (dusty)
            strand(
                r + off * width,
                rng.nextDouble(.50, .90),
                width * rng.nextDouble(.25, .65),
                rng.nextDouble(.15, .20),
                mixColor(0x3A414B, 0x565E69, grain),
                3.0 * k,
                .15,
            )
        else
            strand(
                r + off * width * .9,
                rng.nextDouble(.16, .52),
                width * rng.nextDouble(.45, 1.15),
                light * rng.nextDouble(.40, .90),
                tone,
                3.0 * k,
                .50,
            )
      }
    }
    // 環と環の間をうっすら埋める塵。線の並びを、1枚の円盤になじませる
    val dust =
        List(420) {
          val r = rng.nextDouble(1.60, 2.06)
          strand(
              r,
              rng.nextDouble(.35, .70),
              rng.nextDouble(.035, .10),
              rng.nextDouble(.15, .19),
              mixColor(0x2C323B, 0x4B525E, rng.nextDouble()),
              60.0,
              .15,
          )
        }
    return (dust + lines).shuffled(rng)
  }

  /** 縦に回る4つの衛星。軌道の半径、大きさ、はじめの角、色。 */
  private val MOONS =
      listOf(
          Moon(2.30, .050, .4, 0xB9BDC4),
          Moon(2.86, .078, 2.3, 0xD3D6DA),
          Moon(3.42, .070, 4.4, 0x8F8C8A),
          Moon(3.80, .088, 5.7, 0xB8ADA6),
      )

  private class Moon(val r: Double, val size: Double, val from: Double, val color: Int)

  private fun moons(rng: Random) = MOONS.flatMap { m ->
    val turns = List(18) { rng.nextDouble(PI) }
    List(18) { i ->
      val (dx, dy) = rng.nextDouble(-.5, .5) to rng.nextDouble(-.5, .5)
      Swarm.Part { scene ->
        val s = scene.t * 60
        val w = wheel(s) ?: return@Part null
        val p = w.p
        if (p.size < .9) return@Part null
        val c = Place(w.at(m.r, m.from + .62 * m.r.pow(-1.5) * s), m.size * p.size)
        // 暗い円の上に、光の当たる側へ寄せた明るい円を重ねる
        val lit = i >= 7
        val k = if (lit) (i - 6) / 11.0 else .0
        val size = if (lit) 2 * (1 - .52 * k) else 2.0
        val tone = mixColor(Projector.dim(m.color, .34), m.color, if (lit) .25 + .75 * k else .0)
        val at = c.at(-.30 * k + .05 * dx * k, .18 * k + .05 * dy * k, .1 + .012 * i)
        c.oval(
            at,
            c.right,
            size * c.size,
            size * c.size,
            turns[i],
            Swarm.argb(tone, if (lit) .34 else .85),
        )
      }
    }
  }

  // ---- 海王星

  private val large =
      Curve(
          73.5 to .05,
          78.0 to .5,
          85.0 to 2.9,
          92.0 to 4.5,
          104.0 to 4.9,
          114.0 to 4.7,
          121.0 to 2.9,
          128.0 to 1.0,
          133.0 to .30,
          137.0 to .05,
      )

  val neptune = Shared { s ->
    if (s < 73.5 || s > 136.8) null
    else {
      // ふり返る間は、星空と一緒に西へ流れて遠ざかる
      val (azimuth, high) =
          Curve(73.0 to 172.0, 104.0 to 181.0, 118.0 to 186.0, 137.0 to 262.0)(s) to
              Curve(73.0 to 50.0, 92.0 to 42.0, 118.0 to 42.0, 137.0 to 24.0)(s)
      Place(Vector3d(Sky.horizontal(azimuth, high)).mul(FAR), large(s))
    }
  }

  /** 通り過ぎると、光の当たらない側が見えて細い三日月になる。 */
  private fun light(s: Double): Vector3d {
    val a = Curve(70.0 to .62, 112.0 to .78, 124.0 to 2.05, 137.0 to 2.45)(s)
    return Vector3d(-sin(a) * .94, sin(a) * .34, cos(a)).normalize()
  }

  private fun spin(s: Double) = 5.2 * (s - 100)

  private const val ROLL = .42

  /** 面の点の経度と緯度（度）。 */
  private fun lonLat(s: Double, x: Double, y: Double, z: Double): Vector2d {
    val (u, v) = x * cos(ROLL) + y * sin(ROLL) to -x * sin(ROLL) + y * cos(ROLL)
    val (h, w) = v * cos(NOD) + z * sin(NOD) to -v * sin(NOD) + z * cos(NOD)
    return Vector2d(
        Math.toDegrees(atan2(u, w)) - spin(s),
        Math.toDegrees(asin(h.coerceIn(-1.0, 1.0))),
    )
  }

  private const val NOD = -.32

  private fun surface(s: Double, lon: Double, lat: Double): Vector3d {
    val (a, b) = Math.toRadians(lon + spin(s)) to Math.toRadians(lat)
    val (u, h, w) = Triple(cos(b) * sin(a), sin(b), cos(b) * cos(a))
    val (v, z) = h * cos(NOD) - w * sin(NOD) to h * sin(NOD) + w * cos(NOD)
    return Vector3d(u * cos(ROLL) - v * sin(ROLL), u * sin(ROLL) + v * cos(ROLL), z)
  }

  /** 暗い嵐の経度・緯度・東西と南北の広がり（度）。 */
  private val SPOTS =
      listOf(doubleArrayOf(-14.0, -21.0, 21.0, 10.0), doubleArrayOf(38.0, -52.0, 9.0, 5.0))

  private val flow = Noise(1_846)

  private fun cobalt(s: Double, x: Double, y: Double, z: Double, grain: Double): Int {
    val q = lonLat(s, x, y, z)
    val sun = light(s)
    val lit = max(.0, x * sun.x + y * sun.y + z * sun.z + .06)
    val wave = flow.rough(q.x / 26 + 20, q.y / 7 + 20, 3.0, 3)
    val band = .5 + .26 * sin(q.y / 8.5 + 1.2 * wave) + .55 * wave
    var tone = mixColor(0x1C40B4, 0x3E7CEC, band)
    tone = mixColor(tone, 0x16308C, .55 * ramp(abs(q.y + 62), 16.0, .0))
    for ((lon, lat, w, h) in SPOTS) {
      val dx = ((q.x - lon + 540).mod(360.0) - 180) / w
      val d = hypot(dx, (q.y - lat) / h)
      tone = mixColor(tone, 0x0C1C5A, .88 * (1 - ramp(d, .55, 1.12)))
      // 嵐の縁は、押し上げられた雲でわずかに明るい
      tone = mixColor(tone, 0x6CA4F4, .30 * exp(-((d - 1.25) / .16).pow(2)))
    }
    tone = mixColor(tone, 0x6CB0FF, .50 * (1 - z).pow(2.4))
    val shade = .035 + 1.08 * ramp(lit, .0, .46) * (.36 + .64 * lit.pow(.7))
    return Projector.dim(tone, shade * (.985 + .03 * grain))
  }

  /** 白いメタンの巻雲。嵐の南の縁と、いくつかの緯度に細く集まる。 */
  private fun cirrus(rng: Random): List<Swarm.Part> {
    class Streak(val lon: Double, val lat: Double, val long: Double, val alpha: Double)
    val bright =
        List(120) {
          // 嵐の下の縁に沿う弓なりの雲
          val u = rng.nextDouble(-1.0, 1.0)
          Streak(
              -14 + 19 * u + rng.nextDouble(-3.0, 3.0),
              -33.5 + 5 * u * u + rng.nextDouble(-1.7, 1.7),
              rng.nextDouble(5.0, 15.0),
              rng.nextDouble(.24, .62) * (1.1 - .5 * abs(u)),
          )
        }
    val groups =
        List(15) {
          rng.nextDouble(360.0) to listOf(27.0, 20.0, -6.0, -41.0, -68.0, 41.0).random(rng)
        }
    val thin =
        List(260) {
          val (lon, lat) = groups.random(rng)
          Streak(
              lon + rng.nextDouble(-19.0, 19.0),
              lat + rng.nextDouble(-2.6, 2.6),
              rng.nextDouble(7.0, 20.0),
              rng.nextDouble(.18, .46),
          )
        }
    return (bright + thin).map { c ->
      val wide = rng.nextDouble(.010, .030)
      val lift = rng.nextDouble(.0, .1)
      val slant = rng.nextDouble(-.6, .6)
      Swarm.Part { scene ->
        val s = scene.t * 60
        val p = neptune(s) ?: return@Part null
        if (p.size < 1.2) return@Part null
        val (a, b) =
            surface(s, c.lon - c.long / 2, c.lat - slant) to
                surface(s, c.lon + c.long / 2, c.lat + slant)
        val n = Vector3d(a).add(b).div(2.0)
        if (min(a.z, b.z) < .10 || max(hypot(a.x, a.y), hypot(b.x, b.y)) > .965) return@Part null
        val lit = ramp(n.dot(light(s)), .02, .45)
        val alpha = c.alpha * (.4 + .6 * lit) * ramp(n.z, .05, .45)
        if (alpha < .14 || lit < .1) return@Part null
        val along = Vector3d(b).sub(a)
        p.needle(
            p.at(n.x, n.y, (.50 + lift) * p.size / 4),
            p.way(along.x, along.y),
            hypot(along.x, along.y) * p.size,
            wide * p.size,
            Swarm.argb(Projector.dim(0xF0F6FF, .25 + .75 * lit), alpha),
        )
      }
    }
  }

  // ---- トリトン

  /** 海王星の手前を、ほかの月とは逆向きに、右から左へ横切る。 */
  val triton = Shared { s ->
    if (s < 92 || s > 126) null
    else {
      val azimuth = Curve(92.0 to 238.0, 101.0 to 203.0, 112.0 to 176.0, 126.0 to 108.0)(s)
      val high = Curve(92.0 to 20.0, 104.0 to 27.0, 113.0 to 27.0, 126.0 to 14.0)(s)
      val size =
          Curve(92.0 to .05, 101.0 to 1.7, 107.0 to 2.15, 114.0 to 2.1, 121.0 to 1.0, 126.0 to .05)(
              s
          )
      Place(Vector3d(Sky.horizontal(azimuth, high)).mul(18.9), size)
    }
  }

  private val ICE = Noise(2_705)

  private fun pink(s: Double, x: Double, y: Double, z: Double, grain: Double): Int {
    val turn = .035 * (s - 108)
    val (u, w) = x * cos(turn) - z * sin(turn) to x * sin(turn) + z * cos(turn)
    // 南の極冠は桃色の氷で、その外は網目のくぼんだ灰白色の地面
    val rim = y - .18 + .22 * ICE.rough(3 * u + 9, 3 * y + 9, 3 * w + 9, 3)
    val cell = ICE.rough(8 * u + 4, 8 * y + 4, 8 * w + 4, 2)
    val cap = mixColor(0xF3D3C8, 0xFFF0EA, .5 + 1.1 * cell)
    val land = mixColor(0x9DA7AE, 0xD5CFCB, .5 + 1.3 * cell)
    val tone = mixColor(cap, land, ramp(rim, -.06, .10))
    val streak = ramp(ICE(2.2 * u + 30, 9 * y + 30, 5.0), .35, .75) * (1 - ramp(rim, -.3, -.05))
    val sun = Vector3d(-.62, .30, .72)
    val lit = max(.0, x * sun.x + y * sun.y + z * sun.z)
    val shade = .05 + .98 * ramp(lit, .0, .40) * (.45 + .55 * lit.pow(.7))
    return Projector.dim(mixColor(tone, 0x8A6A68, .42 * streak), shade * (.97 + .06 * grain))
  }

  /** 噴き出す所。面の上の位置と、煙の太さ。 */
  private val VENTS =
      listOf(
          doubleArrayOf(-.50, .58, 1.0),
          doubleArrayOf(.10, .80, .85),
          doubleArrayOf(-.16, -.02, .8),
          doubleArrayOf(.42, .34, .65),
      )

  /** 窒素の間欠泉。まっすぐ噴き上がり、上空の風で横へ長くなびく。 */
  private fun plumes(rng: Random): List<Swarm.Part> = VENTS.flatMapIndexed { k, (x, y, scale) ->
    List(80) {
      val start = rng.nextDouble()
      val period = rng.nextDouble(8.5, 12.0)
      val (sway, grain) = rng.nextDouble(-1.0, 1.0) to rng.nextDouble()
      val alpha = rng.nextDouble(.20, .44)
      fun path(u: Double, s: Double): Vector2d {
        val rise = .52 * scale * (1 - exp(-u * 7))
        val drift = max(.0, u - .10).pow(1.2) * 1.75 * scale
        val wide = sway * (.010 + .13 * max(.0, u - .08))
        val wave = .022 * sin(9 * u - .9 * s + 2 * k) * u
        return Vector2d(x + drift, y + rise + wide + wave - .06 * u)
      }
      Swarm.Part { scene ->
        val s = scene.t * 60
        val p = triton(s) ?: return@Part null
        if (p.size < .8) return@Part null
        val u = (s / period + start) % 1
        // 根元へ戻るときは、前の姿とつながらないだけ消しておく
        if (u < .04 || u > .93) return@Part null
        val gone = alpha * (1 - ramp(u, .45, .93)) * ramp(s, 101.0, 105.0)
        if (gone < .125) return@Part null
        val (a, b) = path(max(.0, u - .05), s) to path(u + .06, s)
        val along = Vector2d(b).sub(a)
        // 明るい氷の上では暗い筋、空の上では淡い霧に見える
        val tone = mixColor(0xB79E9C, 0xE9DCDC, .25 + .75 * grain)
        p.needle(
            p.at((a.x + b.x) / 2, (a.y + b.y) / 2, .62 * p.size / 4 + .25),
            p.way(along.x, along.y),
            along.length() * p.size * 1.25,
            (.040 + .085 * u) * scale * p.size,
            Swarm.argb(mixColor(tone, 0x7C86A4, ramp(u, .4, .9)), gone),
        )
      }
    }
  }

  // ---- ふり返る

  /** 遠い太陽と地球の、星空での位置。星と一緒に回り、ふり返ると南の空へ来る。 */
  private const val BACK = 8.6

  private fun fixed(azimuth: Double, high: Double): Vector3f =
      Sky.rotation(BACK, 35.0).conjugate().transform(Sky.horizontal(azimuth, high))

  private val sunPlace = fixed(212.0, 62.0)
  val earthPlace = fixed(178.0, 38.0)

  private fun gone(s: Double) = 1 - ramp(s, 157.0, 164.5)

  private fun sun(rng: Random) =
      List(30) { i ->
        val turn = rng.nextDouble(PI)
        Swarm.Part { scene ->
          val s = scene.t * 60
          val p = scene.rotation.transform(Vector3f(sunPlace)).mul(21.2f - .008f * i)
          val lit = ramp(s, .5, 3.0) * gone(s) * aboveFloor(p)
          if (lit < .2) return@Part null
          val big = 1 + .9 * ramp(s, 122.0, 136.0)
          when {
            i < 18 -> {
              val grow = 1 - i / 18.0
              val size = (.30 + 1.5 * grow.pow(1.5)) * big
              val tone = mixColor(0xFFE9C8, 0x17110D, grow.pow(.6))
              glow(p, LEVEL_X, size, size, turn, Projector.dim(tone, lit), .15)
            }
            i < 22 -> {
              // 不揃いの淡い光条
              val long = listOf(2.1, 1.5, 1.2, .9)[i - 18] * big
              val way = Sky.facing(p, LEVEL_X).rotateZ((.3 + 1.37 * (i - 18)).toFloat())
              Swarm.Pose(
                  Cut.needle(long, .05).at(p, way),
                  Swarm.argb(Projector.dim(0xFFEBCF, lit), .30),
              )
            }
            else -> glow(p, LEVEL_X, .27 * big, .27 * big, turn, Projector.dim(0xFFFBF0, lit), .8)
          }
        }
      }

  /** 太陽から伸びる、散乱光の帯。1本は地球を通る。 */
  private fun beams(rng: Random): List<Swarm.Part> {
    val (sun, earth) = Vector3d(sunPlace) to Vector3d(earthPlace)
    val toEarth = Vector3d(earth).sub(Vector3d(sun).mul(earth.dot(sun))).normalize()
    val across = Vector3d(sun).cross(toEarth)
    // 帯の向き（地球の向きが0）、半分の幅、色、明るさ
    val bands =
        listOf(
            doubleArrayOf(.0, .15, 1.0) to 0x6E5A3E,
            doubleArrayOf(-.50, .17, .6) to 0x3F5A4C,
            doubleArrayOf(.44, .15, .65) to 0x5A4468,
            doubleArrayOf(.98, .20, .5) to 0x34506A,
        )
    return bands.flatMapIndexed { k, (band, color) ->
      val (way, half, strength) = band
      List(if (k == 0) 190 else 110) {
        val u = rng.nextDouble(.12, 1.3)
        val off = (rng.nextDouble(-1.0, 1.0) + rng.nextDouble(-1.0, 1.0)) / 2
        val a = way + off * half * (1 + .2 * u)
        val reach = rng.nextDouble(.10, .24)
        val wide = rng.nextDouble(.5, 1.0) * half * (.40 + .9 * u) * 21 * (1 - .5 * abs(off))
        val (late, grain) = rng.nextDouble() to rng.nextDouble()
        fun point(u: Double): Vector3f {
          val side = Vector3d(toEarth).mul(cos(a)).add(Vector3d(across).mul(sin(a)))
          return Vector3f(Vector3d(sun).mul(cos(u)).add(side.mul(sin(u))))
        }
        val (p, q) = point(u - reach) to point(u + reach)
        Swarm.Part { scene ->
          val s = scene.t * 60
          val lit = ramp(s, 124.0 + 10 * late, 134.0 + 10 * late) * gone(s)
          if (lit < .05) return@Part null
          val (from, to) =
              scene.rotation.transform(Vector3f(p)).mul(22.6f) to
                  scene.rotation.transform(Vector3f(q)).mul(22.6f)
          val floor = aboveFloor(Vector3f(from).add(to).div(2f))
          val dim =
              lit * strength * floor * (1.05 - .6 * u) * ramp(u, .05, .30) * (.75 + .5 * grain)
          if (dim < .10) return@Part null
          ray(from, to, wide, Projector.dim(color, .62 * dim), .14, 1.6)
        }
      }
    }
  }

  /** かすかに息づく、水色の点。まわりの星より先に現れ、いちばん最後に消える。 */
  private fun dot() =
      List(12) { i ->
        Swarm.Part { scene ->
          val s = scene.t * 60
          val on = ramp(s, 136.0, 142.0) * (1 - ramp(s, 163.5, 166.5))
          if (on < .25) return@Part null
          val breath = .5 + .5 * sin(2 * PI * s / 5.2)
          val p = scene.rotation.transform(Vector3f(earthPlace)).mul(20.6f - .01f * i)
          if (i < 6) {
            val grow = 1 - i / 6.0
            val size = (.34 + .66 * grow) * (.85 + .25 * breath) * on
            glow(
                p,
                LEVEL_X,
                size,
                size,
                i * .55,
                mixColor(0x4E8FD0, 0x1C3350, grow),
                .14 + .03 * breath,
            )
          } else {
            val side = (.20 + .035 * breath) * on
            dot(p, side, mixColor(0x9CD2FF, 0xCDE9FF, breath), .62 + .3 * breath, i * .5)
          }
        }
      }

  /** 向き [p] の星が、惑星に隠されず、地球の光の点を見分けるじゃまにならない割合。 */
  fun veil(p: Vector3f, s: Double): Double {
    val way = Vector3d(p)
    for (body in listOf(uranus(s), neptune(s), triton(s))) {
      if (body == null || body.size < .2) continue
      val edge = atan2(body.size, body.center.length())
      if (way.angle(body.ahead) < edge + .004) return .0
    }
    if (s < 128) return 1.0
    val earth = Vector3d(Sky.rotation(hour(s), 35.0).transform(Vector3f(earthPlace)))
    val alone = ramp(way.angle(earth), Math.toRadians(3.0), Math.toRadians(8.0))
    return 1 - ramp(s, 128.0, 136.0) * (1 - alone)
  }

  /** ふり返り終えたあとの空の向き。 */
  private fun hour(s: Double) = 8.5 + .3 * Show.clamp((s - 139.2) / 28.8)
}
