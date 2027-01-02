package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random
import org.joml.Matrix3d
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 絹のように見える土星の環へ下り、氷のひと粒になって回り、衛星ダフニスが立てる波を見る。
 *
 * 空間の単位は土星の半径。土星の中心が原点、環は z = 0 の面、太陽は北（z が正）から浅く照らす。宇宙船は x の向きにいて、環は y の向きへ回る。
 */
internal object InsideRings {
  // ---- 宇宙船の道のり

  /** 1キロの長さ（土星の半径が1）。 */
  private const val KM = 1 / 60_268.0

  /** ダフニスが走る、キーラーの間隙の真ん中。 */
  private const val GAP = 2.2650

  /** 間隙の幅の半分（キロ）。 */
  private const val HALF = 8.0

  /** 環の面からの高さ（土星の半径）の常用対数。 */
  private val climb =
      Curve(
          .0 to -.42,
          8.0 to -.50,
          20.0 to -1.15,
          32.0 to -2.6,
          44.0 to -4.3,
          50.0 to -5.2,
          72.0 to -5.2,
          80.0 to -3.62,
          98.0 to -3.70,
          128.0 to -3.62,
          140.0 to -2.7,
          158.0 to -1.3,
          165.0 to -1.2,
      )

  /** 間隙の真ん中から外側への隔たり（キロ）。 */
  private val outward =
      Curve(.0 to -900.0, 50.0 to -900.0, 70.0 to -900.0, 76.0 to 3.5, 165.0 to 3.5)

  /** 空での環の傾き（度）。大きいほど、環が頭上へかぶさる。 */
  private val lean =
      Curve(.0 to 142.0, 24.0 to 138.0, 50.0 to 112.0, 70.0 to 112.0, 82.0 to 136.0, 165.0 to 140.0)
  private val planet = Curve(.0 to 40.0, 50.0 to 44.0, 72.0 to 44.0, 84.0 to 36.0, 165.0 to 38.0)
  private val bearing = Curve(.0 to 196.0, 50.0 to 186.0, 84.0 to 190.0, 165.0 to 184.0)

  /** ある時刻の眺め。[toward] は土星、[along] は環の回る向き、[north] は環の北。どれも空での向き。 */
  class View(s: Double) {
    val eye = Vector3d(GAP + outward(s) * KM, .0, 10.0.pow(climb(s)))
    val toward = Vector3d(Sky.horizontal(bearing(s), planet(s))).normalize()
    val north = run {
      val side = Vector3d(toward).cross(Vector3d(.0, 1.0, .0)).normalize()
      val up = Vector3d(side).cross(toward)
      val a = Math.toRadians(lean(s))
      up.mul(cos(a)).add(side.mul(sin(a))).normalize()
    }
    val along = Vector3d(toward).cross(north)
    val saturn = Sight(eye, Matrix3d(Vector3d(toward).negate(), along, north))

    /** 環の向き・土星の向き・北の向きの長さから、空での位置。 */
    fun place(a: Double, b: Double, c: Double): Vector3d =
        Vector3d(along).mul(a).add(Vector3d(toward).mul(b)).add(Vector3d(north).mul(c))
  }

  private val views = Memo { s -> View(s) }

  fun view(s: Double) = views(s)

  /** 太陽の向き（土星の空間）。環の面から、わずか10度の高さ。 */
  val sun: Vector3d = run {
    val (h, a) = Math.toRadians(10.0) to Math.toRadians(38.0)
    Vector3d(cos(h) * sin(a), -cos(h) * cos(a), sin(h))
  }

  // ---- 明るさと、場面の移り変わり

  private const val GONE = .02

  private fun lit(s: Double) = ramp(s, 2.8, 8.5) * (1 - ramp(s, 149.0, 158.0))

  /** 絹がほどけている割合。0なら一枚の面、1なら粒だけ。 */
  fun loose(s: Double) = ramp(s, 30.0, 46.0) * (1 - ramp(s, 74.0, 75.0))

  /** 2度目に環を見下ろす場面の明るさ。 */
  private fun sea(s: Double) = ramp(s, 76.5, 82.0)

  // ---- 環の面

  private val mottle = Mottle(2_265)

  private fun band(r: Double): Saturn.Band? =
      Saturn.Band.entries.firstOrNull { r in it.inner..it.outer }

  /** 環の明るさ。見えている細かさ [fine]（土星の半径）に合わせ、近づくほど新しい溝が現れる。 */
  private fun silk(r: Double, fine: Double): Double {
    val b = band(r) ?: return .0
    var v = .0
    var wave = .21
    for (k in 0 until 16) {
      val seen = wave / fine
      val weight = ramp(seen, 1.6, 5.0) * (1 - ramp(seen, 34.0, 120.0))
      if (weight > 0) {
        val x = (r - GAP) / wave
        v += weight * (.62 * sin(2 * PI * x + 2.4 * k) + .5 * sin(2 * PI * x * 1.618 + 1.1 * k))
      }
      wave *= .42
    }
    return b.day.pow(.5) * (1.06 + .22 * v)
  }

  /** 土星の影に入っているか。 */
  private fun inShadow(p: Vector3d): Boolean {
    val along = p.dot(sun)
    return along < 0 && p.lengthSquared() - along * along < 1
  }

  /** 切れ目なく続く環の、内と外の端。間隙は、見分けられるほど近づいたら分ける。 */
  private val whole = Saturn.Band.entries.map { it.inner to it.outer }
  private val parted =
      whole.dropLast(1) +
          (Saturn.Band.EDGE.inner to GAP - HALF * KM) +
          (GAP + HALF * KM to Saturn.Band.EDGE.outer)

  /** 波を立体で作る間は、縁の近くを空けておく。奥は、立体の面のすき間を塞ぐ下地として残す。 */
  private val cleared =
      whole.dropLast(1) +
          (Saturn.Band.EDGE.inner to GAP - (HALF + .34 * DEPTH) * KM) +
          (GAP + (HALF + SHELF - 1) * KM to Saturn.Band.EDGE.outer)

  /** 幅 [low]〜[high] のうち、環がある所。いちばん広く重なる1つだけを残す。 */
  private fun trim(low: Double, high: Double, lanes: List<Pair<Double, Double>>) =
      lanes
          .map { (a, b) -> max(low, a) to min(high, b) }
          .maxBy { (a, b) -> b - a }
          .takeIf { (a, b) -> b - a > .04 * (high - low) }

  /**
   * 絹の1枚。宇宙船から見た角度で決めた細い輪に沿わせる。[low]・[high] は真下から測った輪の両端の角度（土星の側が負）、[psi] は輪の中での位置。
   *
   * 板は空にほぼ留まり、その先に見える環の色だけが変わる。同じ輪の板はそろって色が変わるので、どこまで近づいても切れ目のない筋になる。
   */
  private fun thread(
      rng: Random,
      low: Double,
      high: Double,
      psi: Double,
      reach: Double,
      bed: Boolean,
      later: Swarm.Part?,
  ): Swarm.Part {
    val alpha = if (bed) 1.0 else rng.nextDouble(.25, .6)
    val (grain, lift) = rng.nextDouble() to rng.nextDouble()
    val (order, speck) = rng.nextDouble() to rng.nextDouble()
    val (near, far) = tan(low) to tan(high)
    val half = psi / 2
    val stray = Vector3d(rng.nextDouble(-.5, .5), rng.nextDouble(-.5, .5), rng.nextDouble(-.5, .5))
    return Swarm.Part { scene ->
      val s = scene.t * 60
      if (s > 46.5 && s < 75.5) return@Part later?.pose(scene)
      val light = lit(s) * if (s > 60) sea(s) else 1.0
      if (light < GONE) return@Part null
      val v = views(s)
      val (flat, height) = v.eye.x to v.eye.z
      val (r0, r1) = flat + height * near to flat + height * far
      val middle = (r0 + r1) / 2
      // 輪の上を、見かけの角度が等しくなるように分ける
      val a = middle * middle + flat * flat + height * height
      val k = sqrt((a + 2 * middle * flat) / max(1e-13, a - 2 * middle * flat))
      fun around(h: Double) = 2 * atan2(sin(h), k * cos(h))
      val turn = around(half)
      val open = height * 40 < GAP * .5
      val segments =
          if (!open) whole
          else if (s > 60 && s < MERGE && abs(turn * middle / KM) < SPAN - 6) cleared else parted
      val (inner, outer) = trim(r0, r1, segments) ?: return@Part null
      val r = (inner + outer) / 2
      val km = (r - GAP) / KM
      fun at(angle: Double, radius: Double = r) =
          Vector3d(radius * cos(angle), radius * sin(angle), .0)
      val p = at(turn)
      val gaze = Vector3d(p).sub(v.eye)
      val away = gaze.length()
      val sky = v.saturn.look(p)
      val behind = sky.angle(v.saturn.ahead) < v.saturn.disc
      if (behind && away > v.eye.length()) return@Part null
      val place = if (behind || away < v.eye.length()) 24.3 else 26.9
      val rise = aboveFloor(Vector3f(sky).mul(place.toFloat()))
      if (rise < .04) return@Part null
      // ほどけるとき、1枚ずつ縮んで氷の粒になる
      val apart = ramp(loose(s), .80 * order, .80 * order + .18)
      if (apart > .97) return@Part null
      fun ends(part: Double) =
          v.saturn.look(at(around(half - part / 2))) to v.saturn.look(at(around(half + part / 2)))
      var (from, to) = ends(reach)
      // 弦が輪からはみ出さない長さに縮める
      val bow = Vector3d(from).add(to).mul(.5).distance(sky)
      val slack = if (bed) .012 else .006
      if (bow > slack) {
        val (a, b) = ends(reach * sqrt(slack / bow))
        from = a
        to = b
      }
      val chord = Vector3d(to).sub(from)
      // 輪の折り返しをまたぐ板は、畳まれて横へ突き出すので出さない
      if (chord.length() < .85 * (from.distance(sky) + to.distance(sky)) + 1e-7) return@Part null
      val across = v.saturn.look(at(turn, outer)).sub(v.saturn.look(at(turn, inner)))
      // 輪の先端では、面の長い辺が入れ替わる。回って横へ突き出さないよう、その間だけ消す
      val ratio = across.length() / chord.length()
      if (bed && ratio in 1.4..2.9 && chord.angle(across).let { sin(it) } > .3) return@Part null
      val rough = (r1 - r0) * if (bed) .8 else .5
      var bright = silk(r, rough) * (if (bed) 1.0 else .90 + .24 * grain)
      if (inShadow(p)) bright *= .06
      if (s > 60) bright *= .80 * shade(km.coerceIn(-1.0, 1.0), abs(km) - HALF, p.y / KM, .0, s)
      bright *= 1 + apart * (1.1 * speck - .5)
      // 浅い日ざしを受けて、絹のようなつやが太陽の側へ流れる
      bright *= .78 + .42 * (gaze.dot(sun) / away * .5 + .5).pow(1.5)
      val warm = mixColor(0xE8D2AC, 0xFFF0D6, .5 + .5 * sin(37 * r))
      val color = tone(mixColor(warm, 0xE6F1FF, .10 + .6 * apart), bright * light * rise)
      val center = Vector3d(from).add(to).mul(.25).add(Vector3d(sky).mul(.5)).normalize()
      // ほどけたかけらは、列を離れて散らばる
      if (apart > 0) center.add(Vector3d(stray).mul(.16 * apart)).normalize()
      val depth = place + (if (bed) .8 + .1 * grain else -.4 * lift)
      if (bed && apart == .0) tile(center, chord.mul(1.06), across.mul(1.05), depth, color, 1.0)
      else {
        val l = min(chord.length(), .5) * (1 - .92 * apart)
        val flowing = Vector3d(chord).normalize().add(Vector3d(stray).mul(1.6 * apart)).normalize()
        val w = across.sub(Vector3d(flowing).mul(across.dot(flowing))).length() * (1 - .62 * apart)
        stroke(center, flowing, l, w, depth, color, alpha, soft = true)
      }
    }
  }

  /** 環の面。[later] は、面がほどけたあと、同じ板に受け持たせる氷塊の役。 */
  private fun silks(rng: Random, later: List<Swarm.Part>): List<Swarm.Part> {
    // 真下のまわりは等間隔に、地平の近くは細かく分ける
    val step = Math.toRadians(2.7)
    val edges =
        generateSequence(Math.toRadians(83.0)) { it - step }
            .takeWhile { it > Math.toRadians(-84.0) }
            .toList() +
            generateSequence(6.0) { it * .72 }
                .takeWhile { it > .12 }
                .map { Math.toRadians(it - 90) }
    val moments = (0..165 step 3).filter { it !in 46..75 }.map { views(it.toDouble()) }
    /** 床の上に、環が1度でも見える輪の位置か。 */
    fun visible(angle: Double, psi: Double) = moments.any { v ->
      val r = v.eye.x + v.eye.z * tan(angle)
      if (r !in 1.1..2.4) false
      else {
        val a = r * r + v.eye.x * v.eye.x + v.eye.z * v.eye.z
        val k = sqrt((a + 2 * r * v.eye.x) / max(1e-13, a - 2 * r * v.eye.x))
        val turn = 2 * atan2(sin(psi / 2), k * cos(psi / 2))
        v.saturn.look(Vector3d(r * cos(turn), r * sin(turn), .0)).y > -.10
      }
    }
    val spare = later.iterator()
    fun next() = if (spare.hasNext()) spare.next() else null
    val beds =
        edges.zipWithNext().flatMap { (high, low) ->
          val shift = rng.nextDouble()
          (0 until AROUND)
              .map { 2 * PI * (it + shift) / AROUND - PI }
              .filter { visible((low + high) / 2, it) }
              .map { thread(rng, low, high, it, 2 * PI / AROUND, true, next()) }
        }
    val fibers = ArrayList<Swarm.Part>()
    while (fibers.size < FIBERS) {
      val angle = Math.toRadians(rng.nextDouble(-88.0, 80.0))
      val psi = rng.nextDouble(-PI, PI)
      if (!visible(angle, psi)) continue
      val thin = Math.toRadians(rng.nextDouble(.25, .95)) * (.25 + .75 * cos(angle))
      fibers +=
          thread(
              rng,
              angle - thin / 2,
              angle + thin / 2,
              psi,
              rng.nextDouble(.25, .80),
              false,
              next(),
          )
    }
    return beds + fibers
  }

  /** 1本の輪を分ける板の数と、上に重ねる細い筋の数。 */
  private const val AROUND = 38
  private const val FIBERS = 760

  // ---- 土星

  private fun paint(s: Double, n: Vector3d, facing: Double, grain: Double): Int? {
    val light = lit(s)
    if (light < GONE) return null
    val v = views(s)
    // 環の向こうに沈んだ所は描かない
    if (n.z < -.10 && (s < 40 || s > 79)) {
      val f = v.eye.z / (v.eye.z - n.z)
      val r = hypot(v.eye.x + (n.x - v.eye.x) * f, n.y * f)
      if (band(r)?.let { it != Saturn.Band.C } == true) return null
    }
    val lat = Math.toDegrees(asin(n.z.coerceIn(-1.0, 1.0)))
    val lon = atan2(n.y, n.x)
    val color = Saturn.BELTS(lat + .8 * sin(3 * lon + lat * .2 + .05 * s) + 1.6 * (grain - .5))
    val toward = n.dot(sun)
    val day = ramp(toward, -.08, .40).pow(.8) * (.5 + .5 * max(.0, toward).pow(.6))
    val edge = .32 + .68 * max(.0, facing).pow(.42)
    // 南半球には、環の影が幅広く落ちる
    var shadow = 1.0
    if (n.z < 0) {
      val far = -n.z / sun.z
      val r = hypot(n.x + far * sun.x, n.y + far * sun.y)
      shadow = 1 - .78 * (band(r)?.veil ?: .0)
    }
    val streak = 1 + .08 * sin(lat * 2.1 + 1) + .05 * (grain - .5)
    return tone(color, (1.08 * day * edge * shadow * streak + .02) * light)
  }

  // ---- 氷塊

  /** 太陽と土星に照らされた氷の色。[normal] は土星の空間での面の向き。 */
  private fun ice(normal: Vector3d, tint: Double, light: Double): Int {
    val day = max(.0, normal.dot(sun))
    val back = max(.0, -normal.x)
    val body = mixColor(mixColor(0xBACDE4, 0xF2F7FF, tint), 0xE2D2B8, .35 * back)
    val night = mixColor(0x5C7FA8, 0xC79E68, back)
    // 氷は光をためるので、影の側もうっすら青い
    return if (day > .02)
        tone(mixColor(night, body, ramp(day, .0, .35)), (.24 + .74 * day.pow(.75)) * light)
    else tone(night, (.20 + .14 * back + .10 * tint) * light)
  }

  /** 漂う氷塊の居場所。宇宙船から見た、環の向き・土星の向き・北の隔たり（メートル）。 */
  private class Drift(
      rng: Random,
      near: Double,
      out: Double,
      val size: Double,
      late: Boolean = false,
      side: Int? = null,
  ) {
    private val reach = out * 1.5
    private val b = (side ?: if (rng.nextDouble() < .58) 1 else -1) * rng.nextDouble(near, out)
    private val c = rng.nextDouble(-1.0, 1.0) * min(out, 9.0)
    private val a = rng.nextDouble(-reach, reach)
    // 土星に近い氷ほど速く回り、外側の氷は遅れていく
    private val speed = .085 * b + rng.nextDouble(-.10, .10) + .22 * if (b > 0) 1 else -1
    private val first = if (late) rng.nextDouble(47.5, 52.0) else rng.nextDouble(33.0, 46.0)
    private val last = rng.nextDouble(70.0, if (late) 74.5 else 76.5)

    /** 位置と、見せる大きさの割合。 */
    fun at(s: Double): Pair<Vector3d, Double>? {
      val here = ramp(s, first, first + 5) * (1 - ramp(s, last - 4, last))
      if (here < .03) return null
      val x = a + speed * (s - 58)
      val lap = Math.floorMod(Math.floor((x + reach) / (2 * reach)).toInt(), 2)
      val u = (x + reach).mod(2 * reach) - reach
      // 端で遠くへ溶けてから、反対の端へ戻る
      val edge = ramp(reach - abs(u), .25, .30 * reach)
      if (edge < .05) return null
      return Vector3d(u, b, c + .03 * lap) to here * edge
    }
  }

  /** 遠さ [away]（メートル）の物を置く、客席の中央からの遠さ。 */
  private fun depth(away: Double) = 18.6 + 1.15 * ln(max(1.0, away))

  /** 面を重ねた立体の氷塊。ゆっくり回りながら追い越していく。 */
  private fun boulder(
      rng: Random,
      drift: Drift,
      faces: Int,
      cover: Double = 1.0,
  ): List<Swarm.Part> {
    val shape = Mottle(rng.nextInt())
    val stretch =
        Vector3d(rng.nextDouble(.8, 1.3), rng.nextDouble(.7, 1.05), rng.nextDouble(.65, .95))
    val facets =
        crag(rng, faces, cover) { d ->
          val long = Vector3d(d).mul(stretch).length()
          long * (1 + .24 * shape.rough(d, 1.3, 2) + .06 * shape.rough(d, 3.2, 1))
        }
    val pole =
        Vector3d(rng.nextDouble(-1.0, 1.0), rng.nextDouble(-1.0, 1.0), rng.nextDouble(-1.0, 1.0))
            .normalize()
    val spin = rng.nextDouble(.05, .16) * if (rng.nextBoolean()) 1 else -1
    return facets.map { f ->
      Swarm.Part { scene ->
        val s = scene.t * 60
        val (p, grow) = drift.at(s) ?: return@Part null
        val v = views(s)
        val turn = spin * s
        fun spun(q: Vector3d) = Vector3d(q).rotateAxis(turn, pole.x, pole.y, pole.z)
        val n = spun(f.normal)
        // 土星の空間での位置。土星は x の負の向き
        val size = drift.size * grow
        val at = Vector3d(-p.y, p.x, p.z).add(spun(f.at).mul(size))
        val away = at.length()
        val front = -n.dot(at) / away
        if (front < .02 || away < 1.1 * drift.size) return@Part null
        val d = at.div(away)
        val sky = v.saturn.toSky(d)
        val far = depth(p.length()) - .25 * front + if (f.inner) .22 else .0
        if (aboveFloor(Vector3f(sky).mul(far.toFloat())) < .5) return@Part null
        fun side(q: Vector3d): Vector3d {
          val w = v.saturn.toSky(spun(q)).mul(size / away)
          return w.sub(Vector3d(sky).mul(w.dot(sky)))
        }
        val (one, two) = side(f.u) to side(f.v)
        if (max(one.length(), two.length()) * far < .035) return@Part null
        tile(sky, one, two, far, ice(n, f.tint, .55 + .45 * grow), 1.0)
      }
    }
  }

  /** 遠くの氷。ひと粒が1枚で、大きさも向きも明るさも揃えない。 */
  private fun crumb(rng: Random): Swarm.Part {
    val out = 5 * 32.0.pow(rng.nextDouble())
    val drift = Drift(rng, .25 * out, out, out * .0036 * 4.5.pow(rng.nextDouble()))
    val normal =
        Vector3d(rng.nextDouble(-1.0, 1.0), rng.nextDouble(-1.0, 1.0), rng.nextDouble(-.4, 1.0))
            .normalize()
    val (tint, turn) = rng.nextDouble() to rng.nextDouble(PI)
    val (ratio, skew) = rng.nextDouble(.45, .95) to rng.nextDouble(.25, 1.3)
    val spray = if (rng.nextInt(5) < 3) Spray(rng) else null
    return Swarm.Part { scene ->
      val s = scene.t * 60
      if (s > 78) return@Part spray?.pose(s)
      val (p, grow) = drift.at(s) ?: return@Part null
      val at = Vector3d(-p.y, p.x, p.z)
      val away = at.length()
      val sky = views(s).saturn.toSky(at.div(away))
      val far = depth(away)
      if (aboveFloor(Vector3f(sky).mul(far.toFloat())) < .3) return@Part null
      // 1枚の面だと分かる大きさにはしない。近くの塊は、面を重ねた boulder が受け持つ
      val size = min(2 * drift.size * grow / away, .028)
      if (size * far < .03) return@Part null
      val spot = Vector3f(sky).mul(far.toFloat())
      glow(
          spot,
          Vector3f(LEVEL_X).rotateY(turn.toFloat()),
          size * far * 1.2,
          size * far * 1.2 * ratio,
          skew,
          ice(normal, tint, .9 / (1 + away / 260)),
          .95,
      )
    }
  }

  /** 環の面を真横から見た、遠い氷の帯。土星の前を横切る。 */
  private fun river(rng: Random): Swarm.Part {
    val a = rng.nextDouble(2 * PI)
    val up = .020 * (rng.nextDouble(-1.0, 1.0) + rng.nextDouble(-1.0, 1.0))
    val d = Vector3d(cos(a), sin(a), up).normalize()
    val (long, wide) = rng.nextDouble(.14, .40) to rng.nextDouble(.004, .016)
    val (alpha, tint) = rng.nextDouble(.16, .42) to rng.nextDouble()
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val light = ramp(s, 40.0, 48.0) * (1 - ramp(s, 71.0, 76.0))
      if (light < .03) return@Part null
      val v = views(s)
      val sky = v.saturn.toSky(d)
      if (aboveFloor(Vector3f(sky).mul(23.9f)) < .3) return@Part null
      val flow = v.saturn.toSky(Vector3d(-d.y, d.x, .0))
      stroke(
          sky,
          flow,
          long,
          wide,
          23.9,
          tone(mixColor(0xE8DCC6, 0xDCEBFF, tint), light * (.5 + .5 * tint)),
          (.1 + alpha) * light,
      )
    }
  }

  // ---- ダフニスと大波

  /** 波を立体で作る、間隙の縁からの奥行きと、前後の長さ（キロ）。 */
  private const val DEPTH = 30.0
  private const val SHELF = 15.0

  /** 波がおさまり、立体の面を絹へ返す時刻。 */
  private const val MERGE = 145.5
  private const val SPAN = 78.0

  /** 波の高さ（キロ）と、うねり1つの長さ。見やすいよう、どちらも誇張している。 */
  private const val TALL = 6.0
  private const val WAVE = 19.0

  /** 宇宙船から見た、ダフニスの前後の位置（キロ）。後ろから追いつき、しばらく並んで飛ぶ。 */
  private val chase =
      Curve(
          76.0 to -120.0,
          86.0 to -62.0,
          96.0 to -16.0,
          104.0 to -5.0,
          120.0 to 2.0,
          134.0 to 16.0,
          165.0 to 60.0,
      )

  fun moon(s: Double) = chase(s)

  /**
   * 縁から [d] キロ入った、前後 [x] キロの所の、面からの高さ（キロ）。[side] は内側の縁なら負、外側の縁なら正。
   *
   * 内側の氷は衛星より速く、外側の氷は遅く回るので、波は内側では衛星の先へ、外側では後ろへ続く。
   */
  fun swell(side: Double, d: Double, x: Double, s: Double): Double {
    val reach = if (side < 0) DEPTH else SHELF
    if (d < -1 || d > reach) return .0
    val ahead = (x - chase(s)) * if (side < 0) 1 else -1
    if (ahead < 0) return .0
    val strong = ramp(ahead, .0, 9.0) * exp(-ahead / 62) * (1 - ramp(abs(x), SPAN - 24, SPAN - 4))
    val deep = exp(-max(.0, d) / 7.5) * (1 - ramp(d, .6 * reach, .95 * reach))
    // 奥ほど遅れて、山の列が斜めに流れる
    val phase = 2 * PI * (ahead - .55 * d) / WAVE
    val crest = sin(phase) + .28 * sin(2 * phase + .6)
    return TALL * strong * deep * crest * (1 - ramp(s, 131.0, 144.0))
  }

  /** 太陽の光が、手前の波にさえぎられず届く割合。 */
  private fun shade(side: Double, d: Double, x: Double, z: Double, s: Double): Double {
    if (d > DEPTH * 1.9) return 1.0
    // 縁の向き（奥が正）・前後・高さで見た、太陽への1キロ
    val flat = hypot(sun.x, sun.y)
    val (out, along, up) =
        Triple(sun.x / flat * (if (side < 0) -1 else 1), sun.y / flat, sun.z / flat)
    var open = 1.0
    var t = 1.2
    while (t < 34) {
      val (dd, xx) = d + out * t to x + along * t
      if (dd < -1) break
      val over = swell(side, dd, xx, s) - (z + up * t)
      if (over > 0) open = min(open, 1 - ramp(over, .0, .45))
      t *= 1.33
    }
    return .16 + .84 * open
  }

  /** 波の面の1点の、土星の空間での宇宙船からの隔たり（キロ）。 */
  private fun point(v: View, side: Double, d: Double, x: Double, s: Double): Vector3d {
    val z = swell(side, d, x, s)
    return Vector3d(GAP / KM + side * (HALF + d) - v.eye.x / KM, x, z - v.eye.z / KM)
  }

  /** 波の面の1枚。[i] は前後、[j] は奥行きの番号。先に [early] の役を終えてから使う。 */
  private fun wave(side: Double, i: Int, j: Int, grain: Double, early: Swarm.Part?): Swarm.Part {
    val (columns, rows, reach) =
        if (side < 0) Triple(COLUMNS, ROWS, DEPTH) else Triple(COLUMNS * 5 / 7, ROWS * 3 / 4, SHELF)
    // 前後は近くほど細かく分ける
    fun lengthwise(k: Double) =
        (k / (columns / 2.0) - 1).let { SPAN * (.42 * it + .58 * it * it * it) }
    fun inward(k: Double) = reach * (k / rows).pow(1.35)
    val (x0, x1) = lengthwise(i.toDouble()) to lengthwise(i + 1.0)
    val (d0, d1) = inward(j.toDouble()) to inward(j + 1.0)
    val (x, d) = (x0 + x1) / 2 to (d0 + d1) / 2
    return Swarm.Part { scene ->
      val s = scene.t * 60
      if (s < 78) return@Part early?.pose(scene)
      val light = lit(s) * sea(s)
      if (light < GONE || s > MERGE + .5) return@Part null
      val v = views(s)
      val at = point(v, side, d, x, s)
      val away = at.length()
      val sky = v.saturn.toSky(Vector3d(at).div(away))
      val far = 21.2 + 1.9 * ramp(away, 12.0, 95.0) - .05 * swell(side, d, x, s) / TALL
      val rise = aboveFloor(Vector3f(sky).mul(far.toFloat()))
      if (rise < .04) return@Part null
      fun look(dd: Double, xx: Double) = v.saturn.toSky(point(v, side, dd, xx, s).normalize())
      val lap = .17
      val u = look(d, x1 + lap * (x1 - x0)).sub(look(d, x0 - lap * (x1 - x0)))
      val w = look(d1 + lap * (d1 - d0), x).sub(look(max(.0, d0 - lap * (d1 - d0)), x))
      // 傾きから、光の当たり方を決める
      val e = .6
      val (fall, lie) =
          (swell(side, d + e, x, s) - swell(side, max(.0, d - e), x, s)) / (e + min(e, d)) to
              (swell(side, d, x + e, s) - swell(side, d, x - e, s)) / (2 * e)
      val normal = Vector3d(-side * fall, -lie, 1.0).normalize()
      val day = max(.0, normal.dot(sun)) * shade(side, d, x, swell(side, d, x, s) + .15, s)
      val groove = silk(GAP + side * (HALF + d) * KM, .8 * KM) / .95
      val color =
          mixColor(mixColor(0x6F88A8, 0xE9DFCF, ramp(day, .03, .22)), 0xFFFFFF, ramp(day, .45, .9))
      val fog = 1 - .35 * ramp(away, 40.0, 110.0)
      tile(
          sky,
          u,
          w,
          far,
          tone(color, (.16 + 1.08 * (1 - exp(-5.2 * day))) * groove * grain * light * rise * fog),
          1.0,
      )
    }
  }

  private const val COLUMNS = 70
  private const val ROWS = 12

  /** 波の面に乗って流れる氷の粒。内側の縁は衛星より速く回るので、波をくぐって前へ進む。 */
  private class Spray(rng: Random) {
    private val d = DEPTH * .9 * rng.nextDouble().pow(1.8)
    private val from = rng.nextDouble(2 * SPAN)
    private val speed = 1.1 + .055 * d + rng.nextDouble(-.2, .2)
    private val lift = .9 * rng.nextDouble().pow(3)
    private val size = .07 + .34 * rng.nextDouble().pow(2)
    private val tint = rng.nextDouble()
    private val turn = rng.nextDouble(PI / 2)
    private val ratio = rng.nextDouble(.4, .9)

    fun pose(s: Double): Swarm.Pose? {
      val light = lit(s) * sea(s)
      // 消えるときは、暗くせずに小さくする
      val rest = 1 - ramp(s, 129.0, 137.0)
      if (light < .1) return null
      val u = (from + speed * (s - 80)).mod(2 * SPAN)
      // 端から端へ戻る間は隠す
      if (u < 3) return null
      val x = u - SPAN
      val v = views(s)
      val z = swell(-1.0, d, x, s)
      val at = point(v, -1.0, d, x, s).add(.0, .0, .25 + lift * (1 + abs(z)))
      val away = at.length()
      val sky = v.saturn.toSky(at.div(away))
      val far = 20.9 + 1.9 * ramp(away, 12.0, 95.0)
      val wide = 2 * size * rest / away * far
      if (wide < .03 || aboveFloor(Vector3f(sky).mul(far.toFloat())) < .4) return null
      val day = shade(-1.0, d, x, z + .3, s)
      val spot = Vector3f(sky).mul(far.toFloat())
      val color = mixColor(0x8FA9CC, 0xFFFFFF, tint * day)
      return glow(
          spot,
          LEVEL_X,
          wide * 1.3,
          wide * 1.3 * ratio,
          turn,
          tone(color, (.16 + .62 * day) * light),
          .8,
      )
    }
  }

  /** 羊飼い衛星。赤道に、環の氷が積もった細い尾根をもつ。 */
  private fun daphnis(rng: Random, early: List<Swarm.Part>): List<Swarm.Part> {
    val shape = Mottle(8)
    val body =
        crag(rng, 400, .88) { d ->
          val belt = .20 * bell(d.z, .0, .13)
          Vector3d(d).mul(.92, 1.18, .80).length() * (1 + .15 * shape.rough(d, 1.5, 2)) + belt
        }
    return body.mapIndexed { i, f ->
      Swarm.Part { scene ->
        val s = scene.t * 60
        if (s < 78) return@Part early[i].pose(scene)
        val light = lit(s) * ramp(s, 79.0, 84.0)
        if (light < GONE) return@Part null
        val v = views(s)
        val center = Vector3d(GAP / KM - v.eye.x / KM, chase(s), -v.eye.z / KM)
        val at = Vector3d(f.at).mul(MOON).add(center)
        val away = at.length()
        val front = -f.normal.dot(at) / away
        if (front < .02) return@Part null
        val sky = v.saturn.toSky(at.div(away))
        val far = 20.3 - .25 * front + .8 * ramp(away, 20.0, 90.0) + if (f.inner) .3 else .0
        if (aboveFloor(Vector3f(sky).mul(far.toFloat())) < .05) return@Part null
        fun side(q: Vector3d): Vector3d {
          val w = v.saturn.toSky(q).mul(MOON / away)
          return w.sub(Vector3d(sky).mul(w.dot(sky)))
        }
        val (one, two) = side(f.u) to side(f.v)
        val day = max(.0, f.normal.dot(sun))
        val color =
            mixColor(mixColor(0xBDB4A8, 0xDDD5C8, f.tint), 0x6E83A4, .6 * (1 - ramp(day, .0, .25)))
        tile(sky, one, two, far, tone(color, (.09 + 1.1 * day.pow(.8)) * light), 1.0)
      }
    }
  }

  /** ダフニスの半径（キロ）。本物は約4キロ。 */
  private const val MOON = 3.3

  // ---- 星空

  fun stars(s: Double) = 1 - .25 * ramp(s, 6.0, 20.0) + .25 * ramp(s, 150.0, 160.0)

  fun veil(p: Vector3f, s: Double): Double {
    val sky = Vector3d(p).normalize()
    return (0..1).minOf { ahead ->
      val now = s + .6 * ahead
      if (lit(now) < GONE) return@minOf 1.0
      val v = views(now)
      if (sky.angle(v.saturn.ahead) < v.saturn.disc * 1.02) return@minOf .0
      val d = v.saturn.toBody(sky)
      val open = if (now in 46.0..76.0) .0 else 1 - loose(now)
      if (d.z > -.01 || open < .02) return@minOf 1.0
      val far = v.eye.z / -d.z
      val r = hypot(v.eye.x + far * d.x, far * d.y)
      if (band(r) == null || abs(r - GAP) < HALF * KM) 1.0 else 1 - ramp(open, .0, .5)
    }
  }

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(2_005)
    val globe =
        Globe(sun, { s -> if (lit(s) > GONE) views(s).saturn else null }, { 25.6 }, paint = ::paint)
    return buildList {
      val extra =
          List(44) {
                val out = 7 * 4.0.pow(rng.nextDouble())
                val drift = Drift(rng, .4 * out, out, out * rng.nextDouble(.026, .060), late = true)
                boulder(rng, drift, 30, 1.02)
              }
              .flatten()
      for (part in silks(rng, extra).shuffled(rng)) add(listOf(part))
      addAll(globe.parts(rng, 110, 460, 200))
      // 中くらいの氷塊の板は、あとで波の面に使い回す
      val stones =
          List(50) {
                val out = 9 * 4.2.pow(rng.nextDouble())
                boulder(rng, Drift(rng, .45 * out, out, out * rng.nextDouble(.028, .066)), 30, 1.02)
              }
              .flatten()
      fun grid(side: Double, columns: Int, rows: Int) =
          (0 until columns).flatMap { i -> (0 until rows).map { j -> Triple(side, i, j) } }
      val cells =
          (grid(-1.0, COLUMNS, ROWS) + grid(1.0, COLUMNS * 5 / 7, ROWS * 3 / 4)).shuffled(rng)
      for (k in 0 until max(stones.size, cells.size)) {
        val stone = stones.getOrNull(k)
        val cell = cells.getOrNull(k)
        add(
            listOfNotNull(
                if (cell == null) stone
                else wave(cell.first, cell.second, cell.third, rng.nextDouble(.975, 1.025), stone)
            )
        )
      }
      // 大きな氷塊の板は、ダフニスに使い回す
      val rocks =
          List(9) {
                boulder(
                    rng,
                    Drift(
                        rng,
                        3.9,
                        7.8,
                        rng.nextDouble(.55, 1.15),
                        side = if (it % 2 == 0) 1 else -1,
                    ),
                    130,
                    .84,
                )
              }
              .flatten()
      val moon = daphnis(rng, rocks)
      for (part in moon + rocks.drop(moon.size)) add(listOf(part))
      repeat(760) { add(listOf(crumb(rng))) }
      repeat(190) { add(listOf(river(rng))) }
    }
  }
}
