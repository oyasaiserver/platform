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
 * 土星へ近づき、環の面をすれすれに横切って、夜の側へ回り込む。
 *
 * 空間の単位は土星の半径。環は z = 0 の面にあり、太陽は北側（z が正）から照らす。宇宙船は北から来て南へ抜けるので、後半は環の裏から、透けた光を見る。
 */
internal object Saturn {
  /** 環の帯。[day] は照らされた側、[night] は裏から透かして見た明るさ。[veil] は裏の星をさえぎる割合。 */
  enum class Band(
      val inner: Double,
      val outer: Double,
      val day: Double,
      val night: Double,
      val veil: Double,
      val share: Double,
  ) {
    C(1.25, 1.52, .40, .66, .35, .34),
    B(1.525, 1.95, .95, .60, 1.0, .40),
    A(2.03, 2.205, .76, .92, .8, .18),
    /** エンケの間隙の外側の、細い残り。 */
    EDGE(2.222, 2.27, .72, .95, .8, .08),
  }

  /** 太陽の向き。環を北から21度の高さで照らす。 */
  val sun: Vector3d = Sight.from(1.0, .0, 21.0)
  private val sunHeight = Math.toRadians(21.0)

  /** 環の面を抜ける時刻。 */
  const val CROSSING = 88.0

  // ---- 宇宙船の道のり

  private val distance =
      Curve(
          .0 to 6.2,
          12.0 to 5.9,
          28.0 to 1.10,
          42.0 to .68,
          56.0 to .64,
          76.0 to .93,
          88.0 to .97,
          104.0 to 1.22,
          118.0 to 1.20,
          140.0 to .98,
          168.0 to 1.36,
      )
  private val latitude =
      Curve(
          .0 to 17.0,
          28.0 to 21.0,
          46.0 to 24.0,
          60.0 to 19.0,
          72.0 to 6.0,
          82.0 to 1.3,
          94.0 to -1.3,
          104.0 to -9.0,
          122.0 to -25.0,
          145.0 to -30.0,
          168.0 to -27.0,
      )
  private val longitude =
      Curve(
          .0 to -50.0,
          30.0 to -44.0,
          60.0 to -28.0,
          80.0 to 20.0,
          94.0 to 75.0,
          112.0 to 138.0,
          128.0 to 152.0,
          168.0 to 168.0,
      )
  private val azimuth = Curve(.0 to 172.0, 30.0 to 180.0, 90.0 to 184.0, 168.0 to 180.0)
  private val altitude =
      Curve(
          .0 to 46.0,
          28.0 to 54.0,
          58.0 to 60.0,
          84.0 to 47.0,
          104.0 to 50.0,
          140.0 to 58.0,
          168.0 to 56.0,
      )
  private val roll =
      Curve(
          .0 to -24.0,
          28.0 to -34.0,
          50.0 to -58.0,
          62.0 to -52.0,
          88.0 to -14.0,
          112.0 to 12.0,
          140.0 to 20.0,
          168.0 to 22.0,
      )

  private val sights = Memo { s ->
    Sight.toward(
        Sight.from(exp(distance(s)), longitude(s), latitude(s)),
        Sky.horizontal(azimuth(s), altitude(s)),
        Math.toRadians(roll(s)),
    )
  }

  fun sight(s: Double) = sights(s)

  // ---- 明るさ

  /** 本体と環の明るさ。板の濃さは変えず、色を空の暗さまで落とす。 */
  private fun lit(s: Double) = ramp(s, 13.0, 19.0) * (1 - ramp(s, 153.0, 161.0))

  /** 色が空に溶けきったら、板を片付ける。 */
  private const val GONE = .02

  private fun shown(s: Double) = sights(s).takeIf { lit(s) > GONE }

  private fun tone(rgb: Int, light: Double, s: Double) = tone(rgb, light * lit(s))

  fun stars(s: Double) =
      1 - .45 * ramp(s, 18.0, 30.0) - .15 * ramp(s, 96.0, 110.0) + .60 * ramp(s, 152.0, 162.0)

  /** 星を送り直す間にも本体は広がるので、少し先まで見て隠す。 */
  fun veil(p: Vector3f, s: Double): Double {
    val d = Vector3d(p)
    return (0..2).minOf { ahead ->
      val now = s + ahead * 1.2
      // はじまりの金色の光に、ほかの星を重ねない
      if (spark(now) != null && d.angle(sights(now).ahead) < .05) return@minOf .0
      val f = shown(now) ?: return@minOf 1.0
      if (d.angle(f.ahead) < f.disc * 1.02) return@minOf .0
      if (shadowed(f, d)) return@minOf 1.0
      val v = f.toBody(d)
      val far = -f.eye.z / v.z
      if (far <= 0) 1.0 else 1 - shade(hypot(f.eye.x + v.x * far, f.eye.y + v.y * far))
    }
  }

  /** 半径 [r] の環が、光をさえぎる割合。 */
  private fun shade(r: Double) = Band.entries.firstOrNull { r in it.inner..it.outer }?.veil ?: .0

  // ---- 本体

  private val BELTS =
      Palette(
          -90.0 to 0x9A8A6C,
          -68.0 to 0xB9A37A,
          -52.0 to 0xD6BE8E,
          -40.0 to 0xC7A772,
          -30.0 to 0xE6CF9F,
          -19.0 to 0xCDA872,
          -10.0 to 0xF0DDB2,
          .0 to 0xF8EAC8,
          8.0 to 0xF3DFB2,
          15.0 to 0xD2A96C,
          21.0 to 0xE3C48C,
          30.0 to 0xC9A067,
          37.0 to 0xE2C793,
          46.0 to 0xC6A873,
          55.0 to 0xD2BB8C,
          65.0 to 0xB09B74,
          74.0 to 0x94906F,
      )

  private fun paint(s: Double, n: Vector3d, facing: Double, grain: Double): Int? {
    if (lit(s) <= GONE) return null
    val lat = Math.toDegrees(asin(n.z.coerceIn(-1.0, 1.0)))
    val lon = atan2(n.y, n.x)
    val mu = max(.0, facing)
    var color = BELTS(lat + .7 * sin(3 * lon + lat * .2 + .05 * s) + 1.6 * (grain - .5))
    // 北極の六角形。内側は青みを帯びて暗い
    val hex = 77.5 + 1.5 * cos(6 * (lon - .02 * s))
    color = mixColor(color, 0xC9B98A, .7 * bell(lat, hex, 1.3))
    color = mixColor(color, 0x5F7274, .85 * ramp(lat, hex, hex + 1.6))
    val toward = n.dot(sun)
    val day = ramp(toward, -.10, .42).pow(.8) * (.45 + .55 * max(.0, toward).pow(.6))
    val edge = .30 + .70 * mu.pow(.42)
    // 環が落とす影
    val far = -n.z / sun.z
    val shadow =
        if (far <= 0) 1.0
        else {
          val r = hypot(n.x + far * sun.x, n.y + far * sun.y)
          1 - .24 * (shade(r - .03) + shade(r) + shade(r + .03))
        }
    // 夜の側は、環の照り返しでかすかに見えるだけ
    val glow = .030 * (1 - ramp(toward, -.3, .1)) * (.3 + .7 * bell(lat, 24.0, 30.0))
    val streak = 1 + .09 * sin(lat * 2.1 + 1) * mu + .05 * sin(lat * 5.3) + .05 * (grain - .5)
    // 逆光の縁で、大気がにじむ細い光
    val rim = .25 * (1 - ramp(mu, .05, .30)) * ramp(toward, -.10, .25) * ramp(s, 98.0, 112.0)
    return tone(mixColor(color, 0xFFF1D6, rim), 1.12 * day * edge * shadow * streak + glow + rim, s)
  }

  // ---- 環

  /** 細い輪ごとの濃淡。半径だけで決まるので、同じ輪の板がそろって明るくなる。 */
  private fun groove(r: Double) =
      .93 + .12 * sin(41 * r + .4) + .13 * sin(97 * r + 2) + .10 * sin(213 * r + 1)

  /** 環の影になる所の、太陽と反対の方角から測った半分の幅（ラジアン）。影が届かない半径なら0。 */
  fun shadow(r: Double): Double {
    val h = sin(sunHeight) * sin(sunHeight)
    val u = (1 / (r * r) - h) / (1 - h)
    return if (u <= 0) .0 else asin(sqrt(min(1.0, u)))
  }

  private fun wrap(a: Double) = a - 2 * PI * Math.round(a / (2 * PI))

  /**
   * 環の面に沿う、接線方向の光。[bed] は面を作る淡い帯、そうでなければ細い筋。
   *
   * 宇宙船に近いほど大きく見えるので、そこへ板を寄せる。本体の影の縁では切りそろえ、影を鋭く見せる。
   */
  private fun strand(
      rng: Random,
      band: Band,
      r0: Double,
      psi: Double,
      bed: Boolean,
      width: Double = rng.nextDouble(.004, .014),
      lane: Int = 0,
      reach: Double = if (band == Band.C) rng.nextDouble(.20, .42) else rng.nextDouble(.08, .24),
  ): Swarm.Part {
    val r = r0.coerceIn(band.inner + width / 2, band.outer - width / 2)
    val grain = rng.nextDouble()
    val alpha = if (bed) 1.0 else rng.nextDouble(.16, .5)
    val lift = rng.nextDouble(.5)
    val fall = shadow(r)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val f = shown(s) ?: return@Part null
      val (flat, height) = hypot(f.eye.x, f.eye.y) to f.eye.z
      val a = r * r + flat * flat + height * height
      val k = ((a + 2 * r * flat) / max(1e-4, a - 2 * r * flat)).pow(.33)
      val half = psi / 2
      val turn = 2 * atan2(sin(half), k * cos(half))
      val dense = k / (k * k * cos(half) * cos(half) + sin(half) * sin(half))
      var span = min(reach * dense, if (bed) .17 else .30)
      val eyeAt = atan2(f.eye.y, f.eye.x)
      fun at(angle: Double, radius: Double = r) =
          Vector3d(radius * cos(angle), radius * sin(angle), .0)
      // 影は太陽と反対の側へ伸びる
      val off = wrap(eyeAt + turn - PI)
      val side = if (off < 0) -1 else 1
      // 影の縁は、あとから空と同じ色の帯で切りそろえるので、少しだけはみ出させておく
      val (from, to) =
          max(abs(off) - span, fall - (if (fall > 0) .07 / r else .0)) to abs(off) + span
      if (to - from < .25 * span) return@Part null
      val mid = PI + side * (from + to) / 2
      span = (to - from) / 2
      val center = at(mid)
      var d = f.look(center)
      var (left, right) = f.look(at(mid - span)) to f.look(at(mid + span))
      // 細い筋は、曲がりの強い所で弦が輪からはみ出さない長さまで縮める
      val across = f.look(at(mid, r + width / 2)).sub(f.look(at(mid, r - width / 2)))
      val bow = Vector3d(left).add(right).mul(.5).normalize().distance(d)
      if (!bed && bow > ROOM) {
        span *= sqrt(ROOM / bow)
        left = f.look(at(mid - span))
        right = f.look(at(mid + span))
      }
      d = Vector3d(left).add(right).mul(.25).add(Vector3d(d).mul(.5)).normalize()
      val along = Vector3d(right).sub(left)
      if (along.length() < 1e-7) return@Part null
      // 手前の環は本体の前、奥の環は裏。横へ離れた所で、なだらかにつなぐ
      val depth = cos(mid - eyeAt)
      val back = ramp(-depth, -.5, .5)
      if (depth < 0 && d.angle(f.ahead) < .95 * f.disc) return@Part null
      // 輪ごとに重なる順を決め、境目をそろえる
      val far = far(f, back) + (if (bed) .05 * lane else -.3 - .4 * lift)
      // 床の近くでは、色を空の暗さへ溶かす
      val rise = aboveFloor(Vector3f(d).mul(far.toFloat()))
      if (rise < .04) return@Part null
      val under = ramp(-height, -.03, .03)
      val view = Vector3d(center).sub(f.eye).normalize()
      // 裏から見ると、太陽に近い向きほど氷の粒が光を前へ散らす
      val forward = .55 + .75 * max(.0, view.dot(sun)).pow(2)
      val bright =
          (band.day * (1 - under) + band.night * forward * under) *
              groove(r) *
              (if (bed) .88 else .86 + .36 * grain) *
              (1 + .5 * bell(height, .0, .06)) *
              rise
      val warm =
          mixColor(0xF3DDB4, if (band == Band.B) 0xFFF0D2 else 0xCFC5B4, if (bed) .5 else grain)
      val cold = mixColor(0xD9E8F8, 0x9DBFE6, if (bed) .5 else grain)
      val color = tone(mixColor(warm, cold, under), bright, s)
      if (bed) tile(d, along, across, far, color, alpha)
      else {
        val length = along.length()
        along.div(length)
        val thick = across.sub(Vector3d(along).mul(across.dot(along))).length()
        stroke(d, along, length, thick, far, color, alpha)
      }
    }
  }

  /** 細い筋の弦が、輪から離れてよい幅（ラジアン）。 */
  private const val ROOM = .005

  /** 客席の中央からの遠さ。手前の環、本体、奥の環の順に並ぶ。 */
  private const val BODY = 25.3

  /** 環の遠さ。[back] は手前の端で0、奥の端で1。小さく見えるうちは差を縮め、横の席から見たときのずれを抑える。 */
  private fun far(f: Sight, back: Double): Double {
    val open = ramp(f.disc, .02, .25)
    val (near, deep) = BODY - 1.0 - 1.4 * open to BODY + 1.6 + 1.1 * open
    return near + (deep - near) * back
  }

  /** 環の面。細い輪ごとに、切れ目なく重ねた帯を1周させる。輪の中では明るさをそろえ、継ぎ目を見せない。 */
  private fun sheets(rng: Random): List<Swarm.Part> =
      Band.entries
          .filter { it != Band.C }
          .flatMap { b ->
            val lanes = max(1, ((b.outer - b.inner) / .037).toInt())
            val step = (b.outer - b.inner) / lanes
            (0 until lanes).flatMap { k ->
              val r = b.inner + step * (k + .5)
              val shift = rng.nextDouble()
              List(AROUND) {
                val psi = wrap(2 * PI * (it + shift + rng.nextDouble(-.25, .25)) / AROUND)
                val lane = k + LANES * b.ordinal
                strand(
                    rng,
                    b,
                    r,
                    psi,
                    true,
                    min(step * 1.1, b.outer - b.inner),
                    lane,
                    1.7 * PI / AROUND,
                )
              }
            }
          }

  /** 1本の帯を分ける輪の数の上限と、1周に並べる板の数。 */
  private const val LANES = 6
  private const val AROUND = 104

  /** 輪の上の、細い濃淡の筋。C環はこれだけで作り、向こうを透かす。 */
  private fun threads(rng: Random, count: Int): List<Swarm.Part> =
      Band.entries.flatMap { b ->
        strew(rng, (count * b.share).toInt(), 3) {
              Vector2d(rng.nextDouble(-PI, PI), 3 * rng.nextDouble(b.inner, b.outer))
            }
            .map { strand(rng, b, it.y / 3, it.x, false) }
      }

  /** 本体の影の縁。環の筋の端がそろって見えるよう、影の側から空と同じ色の帯で押さえる。 */
  private fun blade(side: Int, i: Int): Swarm.Part {
    fun radius(k: Double) = 1.50 + (2.36 - 1.50) * k / BLADES
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val f = shown(s) ?: return@Part null
      fun at(k: Double, inward: Double): Vector3d {
        val r = radius(k)
        val angle = PI + side * (shadow(r) - inward / r)
        return Vector3d(r * cos(angle), r * sin(angle), .0)
      }
      val (a, b) = f.look(at(i - .15, WIDE / 2)) to f.look(at(i + 1.15, WIDE / 2))
      val center = at(i + .5, WIDE / 2)
      val d = f.look(center)
      val depth = cos(atan2(center.y, center.x) - atan2(f.eye.y, f.eye.x))
      // 本体の縁を欠けさせない
      if (depth < .35 && d.angle(f.ahead) < 1.03 * f.disc) return@Part null
      val along = Vector3d(b).sub(a)
      val long = along.length()
      along.div(long)
      val across = f.look(at(i + .5, .0)).sub(f.look(at(i + .5, WIDE)))
      val thick = across.sub(Vector3d(along).mul(across.dot(along))).length()
      val far = far(f, ramp(-depth, -.3, .2)) - .9
      if (aboveFloor(Vector3f(d).mul(far.toFloat())) < .04) return@Part null
      stroke(d, along, long, thick, far, NIGHT, 1.0, soft = false)
    }
  }

  private const val BLADES = 12
  private const val WIDE = .18

  /** 向き [d] が、環に落ちた本体の影の中を通るか。 */
  private fun shadowed(f: Sight, d: Vector3d): Boolean {
    val v = f.toBody(d)
    val far = -f.eye.z / v.z
    if (far <= 0) return false
    val (x, y) = f.eye.x + v.x * far to f.eye.y + v.y * far
    return abs(wrap(atan2(y, x) - PI)) < shadow(max(1.0, hypot(x, y))) - .12
  }

  // ---- 環の面で、すぐそばを流れる氷

  /** 板が戻るときに、飛んで見えないよう隠しておく秒数。 */
  private const val REST = .8

  private fun ice(rng: Random): Swarm.Part {
    val life = rng.nextDouble(4.5, 9.0)
    val start = rng.nextDouble(life)
    val side = (if (rng.nextBoolean()) 1 else -1) * (.4 + 9 * rng.nextDouble().pow(1.4))
    val height = rng.nextDouble(-.8, 2.6)
    val size = rng.nextDouble(.003, .007)
    val (late, tint) = rng.nextDouble() to rng.nextDouble()
    val light = rng.nextDouble(.45, .95)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val crowd = ramp(s, 66.0, 80.0) * (1 - ramp(s, 97.0, 108.0))
      if (crowd < .08 + .9 * late) return@Part null
      val f = sights(s)
      val age = (s + start) % life
      if (age < REST) return@Part null
      // 後ろから頭上を越えて、土星のほうへ遠ざかる
      val axis = f.toSky(Vector3d(.0, .0, 1.0))
      val across = Vector3d(f.ahead).cross(axis).normalize()
      val sign = if (axis.y < 0) -1 else 1
      fun at(u: Double) =
          Vector3d(f.ahead)
              .mul(-9 + 34 * u.pow(1.25))
              .add(Vector3d(across).mul(side))
              .add(Vector3d(axis).mul(height * sign))
      val u = (age - REST) / (life - REST)
      val p = at(u)
      val length = p.length()
      if (length < 1.6) return@Part null
      val (a, b) = at(max(.0, u - .012)).normalize() to at(u + .012).normalize()
      val along = Vector3d(b).sub(a)
      val d = Vector3d(p).normalize()
      val strong = light * ramp(u, .0, .1) * (1 - ramp(u, .8, 1.0))
      if (aboveFloor(Vector3f(d).mul(22f)) < .5) return@Part null
      stroke(
          d,
          along,
          along.length() + .006,
          min(size * 5 / length, .0055),
          21.8,
          mixColor(0xFFF6E2, 0xCFE6FF, tint),
          strong,
      )
    }
  }

  // ---- タイタンと、遠くの土星

  private const val TITAN = .040

  private val titans = Memo { s ->
    val at = Sky.horizontal(126.0 + .05 * (s - 130), 27.0 + .04 * (s - 130))
    Sight.toward(Sight.from(1 / sin(TITAN), 88.0, -8.0), at, .3)
  }

  private fun titanLight(s: Double) = ramp(s, 124.0, 131.0) * (1 - ramp(s, 156.0, 163.0))

  private fun haze(s: Double, n: Vector3d, facing: Double, grain: Double): Int? {
    val light = titanLight(s)
    if (light < GONE) return null
    val day = ramp(n.dot(sun), -.75, .55)
    val color = mixColor(0xE39A3C, 0xF7C877, 1 - facing)
    return tone(color, light * (.16 + .95 * day) * (.96 + .08 * grain))
  }

  /** タイタンを包む、もやの薄い輪。 */
  private fun shroud(rng: Random) =
      List(24) { i ->
        val turn = PI / 2 * (i * 7 % 24 + rng.nextDouble(.3)) / 24
        Swarm.Part { scene ->
          val light = titanLight(scene.t * 60)
          if (light < GONE) return@Part null
          val grow = 1 - i / 23.0
          val p = Vector3f(titans(scene.t * 60).ahead).mul((26.2 - .01 * i).toFloat())
          val wide = 2 * TITAN * 26.2 * (1.04 + .55 * grow)
          val tint = mixColor(0xB0702C, 0x120E14, grow.pow(.5))
          glow(p, LEVEL_X, wide, wide, turn, tone(tint, light), .2)
        }
      }

  private fun spark(s: Double): Pair<Vector3d, Double>? {
    val light = ramp(s, 1.0, 4.0) * (1 - ramp(s, 14.0, 19.5))
    return if (light <= 0) null else sights(s).ahead to light
  }

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_655)
    val titan =
        Globe(
            sun,
            { s -> titans(s).takeIf { titanLight(s) > GONE } },
            { 24.3 },
            true,
            paint = ::haze,
        )
    return buildList<List<Swarm.Part>> {
      add(halo(rng, 54, 4.6, 0xFFD58A, BODY - .6, ::spark))
      addAll(Globe(sun, ::shown, { BODY }, paint = ::paint).parts(rng, 130, 740, 320))
      val night = { s: Double -> lit(s) * ramp(s, 98.0, 112.0) }
      for (part in crescent(rng, 210, ::shown, sun, BODY - .75, 0xFFF0D0, night)) add(listOf(part))
      add(shroud(rng))
      addAll(titan.parts(rng, 20, 60, 120))
      add(List(2 * BLADES) { blade(if (it % 2 == 0) 1 else -1, it / 2) })
      // 環は近い所から遠い所まで同時に動くので、送る tick を散らす
      for (part in (sheets(rng) + threads(rng, 1150)).shuffled(rng)) add(listOf(part))
      repeat(260) { add(listOf(ice(rng))) }
    }
  }
}

/** [rgb] を、空の暗さから [light] 倍の明るさまで持ち上げる。 */
internal fun tone(rgb: Int, light: Double): Int =
    if (light >= 1) mixColor(rgb, 0xFFFFFF, .5 * (light - 1)) else mixColor(NIGHT, rgb, light)

/** ドームの天井の暗さ。 */
internal const val NIGHT = 0x050406
