package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random
import org.joml.Vector3f

/**
 * ブラックホールと降着円盤。長さは質量を1とする（事象の地平線は2、光の円軌道は3）。
 *
 * 円盤の像は、シュワルツシルト時空を曲がって届く光の道すじを解いて置く。円盤の裏側が影の上へ、その下の面が影の下へ回り込むのは計算の結果で、絵として足したものではない。自転は入れていない。
 */
internal object Gargantua {
  /** 影の見かけの半径（光の道すじの、中心からの隔たり）。 */
  private val EDGE = 3 * sqrt(3.0)

  /** 近づくにつれて大きくなる、影の半径（ラジアン）。 */
  private val near =
      Curve(3.0 to .0, 14.0 to .085, 30.0 to .13, 52.0 to .21, 78.0 to .285, 104.0 to .34)

  /** 落ちていく間の、影の半径。天球の全部を覆うまで広がる。 */
  private val fall =
      Curve(
          112.0 to .34,
          126.0 to .80,
          137.0 to 1.62,
          147.0 to 2.45,
          156.0 to 2.96,
          162.5 to PI - .0005,
      )

  /** 影の中心の高さ。落ちるときは足元へ回り、外の宇宙が頭上へ集まる。 */
  private val height = Curve(0.0 to 52.0, 110.0 to 52.0, 124.0 to 34.0, 144.0 to -90.0)

  /** 円盤の面から測った、見る高さ。最後に面を横切る。 */
  private val above =
      Curve(26.0 to .60, 50.0 to .40, 76.0 to .19, 96.0 to .085, 108.0 to .0, 122.0 to -.12)

  /** 画面の中での円盤の傾き。 */
  private val roll = Curve(26.0 to -.30, 60.0 to -.16, 96.0 to -.10, 122.0 to .06, 160.0 to .5)

  private const val FALL = 112.0

  /** 光が消え、完全な闇になる時刻。 */
  const val DARK = 162.5

  /** 影の、今の見かけの半径。 */
  fun shadow(s: Double) = if (s < FALL) near(s) else fall(s)

  /** ある時刻の向きと縮尺。同じ時刻の板で使い回す。 */
  private class Frame(val s: Double) {
    val start = min(near(s), .34)
    val now = shadow(s)
    val scale = tan(start / 2) / EDGE

    /** 落ちる速さによる光行差。円は円のまま、外の宇宙が進む向きの反対へ集まる。 */
    val boost = if (start <= 0) 1.0 else tan(now / 2) / tan(start / 2)
    private val h = Math.toRadians(height(s))
    val ahead = Vector3f(0f, sin(h).toFloat(), cos(h).toFloat())
    val right = Vector3f(-1f, 0f, 0f)
    val up = Vector3f(0f, cos(h).toFloat(), -sin(h).toFloat())
    val lift = above(s)
    private val turn = roll(s)
    private val cosTurn = cos(turn)
    private val sinTurn = sin(turn)

    /** 円盤の表の像と、下へ回り込んだ像の、回る角の割り振り。 */
    private val paths = List(2) { k -> lazy { Array(RINGS) { path(this, it, k == 1) } } }

    /** 像の上で [q]（0〜2π）だけ進んだ所の、円盤の上での角度。 */
    fun turn(r: Double, q: Double, again: Boolean): Double {
      val lanes = paths[if (again) 1 else 0].value
      val x = ((r - NEAREST) / GAP).coerceIn(.0, RINGS - 1.001)
      val rounds = kotlin.math.floor(q / (2 * PI))
      val y = (q / (2 * PI) - rounds) * SLICES
      val (i, j) = x.toInt() to min(y.toInt(), SLICES - 1)
      val (u, v) = x - i to y - j
      fun at(lane: DoubleArray) = lane[j] + (lane[j + 1] - lane[j]) * v
      return at(lanes[i]) * (1 - u) + at(lanes[i + 1]) * u + rounds * 2 * PI
    }

    /** 隔たり1あたりの、天井での長さ。 */
    val unit = 56 * scale * boost

    /** 外の宇宙が収まる窓の半径。 */
    val window = PI - now
    val blue = ramp(s, 118.0, 146.0)
    val open = ramp(s, 114.0, 131.0)

    /** 影の中心から角度 [theta]、向き (x, y) の点。 */
    fun point(theta: Double, x: Double, y: Double, radius: Double): Vector3f {
      val n = max(1e-9, hypot(x, y))
      val (a, b) = sin(theta) * x / n to sin(theta) * y / n
      return Vector3f(ahead)
          .mul(cos(theta).toFloat())
          .add(Vector3f(right).mul(a.toFloat()))
          .add(Vector3f(up).mul(b.toFloat()))
          .mul(radius.toFloat())
    }

    /** 光の道すじの隔たり [b]、画面の向き (x, y) の点。 */
    fun image(b: Double, x: Double, y: Double, radius: Double) =
        point(
            2 * atan(scale * b * boost),
            x * cosTurn - y * sinTurn,
            x * sinTurn + y * cosTurn,
            radius,
        )
  }

  @Volatile private var last: Frame? = null

  private fun frame(s: Double): Frame = last?.takeIf { it.s == s } ?: Frame(s).also { last = it }

  /** 重力レンズで縁へ押し広げられ、落ちるときは窓へ集まる、星の見える向き。 */
  fun lens(p: Vector3f, s: Double): Vector3f {
    val f = frame(s)
    if (f.start <= 0) return p
    val beta = acos(p.dot(f.ahead).toDouble().coerceIn(-1.0, 1.0))
    val ring = f.start * RING
    val theta = min(PI - 1e-6, (beta + sqrt(beta * beta + 4 * ring * ring)) / 2)
    val seen = 2 * atan(tan(theta / 2) * f.boost)
    return f.point(seen, p.dot(f.right).toDouble(), p.dot(f.up).toDouble(), 1.0)
  }

  /** アインシュタインリングの半径は、影の何倍か。 */
  const val RING = 1.2

  /** 円盤の明るい所に重なる星を消す。 */
  fun veil(p: Vector3f, s: Double): Double {
    val lit = ramp(s, 30.0, 46.0)
    if (lit == .0) return 1.0
    val f = frame(s)
    val theta = acos(p.dot(f.ahead).toDouble().coerceIn(-1.0, 1.0))
    val b = tan(min(theta, PI - 1e-6) / 2) / f.boost / f.scale
    val flat = .5 + .5 * abs(sin(f.lift))
    val slope = p.dot(f.up) / max(1e-6, sin(theta))
    return 1 - .9 * lit * (1 - ramp(b / (1 + (flat - 1) * slope * slope), 11.0, 19.0))
  }

  // ---- 光の道すじ

  private const val TURNS = 256
  private const val SHELLS = 40
  private const val INNER = 3.4
  private const val OUTER = 34.0
  private val SHELL = ln(OUTER / INNER) / (SHELLS - 1)

  /** 観測者から角度 ψ だけ回った、半径 r の点から届く光の隔たり b。[TURNS] × [SHELLS] の表。 */
  private val table: Array<DoubleArray> by lazy {
    val count = 1700
    // 影の縁の近くほど細かく取る
    val spread = DoubleArray(count) { EDGE + .0015 * sinh(-8.75 + 19.4 * it / (count - 1)) }
    val heights = Array(TURNS) { DoubleArray(count) }
    val parts = 4
    val step = 2 * PI / (TURNS - 1) / parts
    for ((k, b) in spread.withIndex()) {
      if (b <= .01) {
        for (i in 1 until TURNS) heights[i][k] = 9.0
        continue
      }
      var u = .0
      var v = 1 / b
      for (i in 1 until TURNS) {
        repeat(parts) {
          if (u in .0..1.0) {
            fun pull(x: Double) = 3 * x * x - x
            val (a1, b1) = v to pull(u)
            val (a2, b2) = v + step / 2 * b1 to pull(u + step / 2 * a1)
            val (a3, b3) = v + step / 2 * b2 to pull(u + step / 2 * a2)
            val (a4, b4) = v + step * b3 to pull(u + step * a3)
            u += step / 6 * (a1 + 2 * a2 + 2 * a3 + a4)
            v += step / 6 * (b1 + 2 * b2 + 2 * b3 + b4)
          }
        }
        // 落ちた光は無限に近く、逃げた光は無限に遠いものとする
        heights[i][k] = if (u > 1) 9.0 else if (u < 0) -1.0 else u
      }
    }
    Array(TURNS) { i ->
      DoubleArray(SHELLS) { j ->
        val want = exp(-SHELL * j) / INNER
        var (low, high) = 0 to count - 1
        while (high - low > 1) {
          val middle = (low + high) / 2
          if (heights[i][middle] > want) low = middle else high = middle
        }
        if (i == 0) .0
        else {
          val (a, b) = heights[i][low].coerceAtMost(1.0) to heights[i][high].coerceAtLeast(.0)
          spread[low] + (spread[high] - spread[low]) * Show.clamp((a - want) / max(1e-9, a - b))
        }
      }
    }
  }

  /** 角度 [psi]・半径 [r] の点から届く光の隔たり。 */
  fun impact(r: Double, psi: Double): Double {
    val x = (psi / (2 * PI) * (TURNS - 1)).coerceIn(.0, TURNS - 1.001)
    val y = (ln(r / INNER) / SHELL).coerceIn(.0, SHELLS - 1.001)
    val (i, j) = x.toInt() to y.toInt()
    val (u, v) = x - i to y - j
    val (a, b) = table[i] to table[i + 1]
    return (a[j] * (1 - v) + a[j + 1] * v) * (1 - u) + (b[j] * (1 - v) + b[j + 1] * v) * u
  }

  /** 円盤の点の像。[x] は、画面で横にどれだけ離れているか。 */
  private class Spot(val at: Vector3f, val x: Double)

  /**
   * 円盤の、半径 [r]・回った角 [phi] の点の像。面から角度 [lift] だけ離れて見る。
   *
   * [again] なら、反対側を回って影の下（面の下から見るときは上）に届く、2つめの像。
   */
  private fun spot(
      f: Frame,
      r: Double,
      q: Double,
      phi: Double,
      lift: Double,
      again: Boolean,
      radius: Double,
  ): Spot {
    val px = cos(phi)
    val y = -sin(phi) * sin(lift)
    val psi = acos((sin(phi) * cos(lift)).coerceIn(-1.0, 1.0))
    val b = impact(r, if (again) 2 * PI - psi else psi)
    val side = if (again) -1 else 1
    val n = b * side / max(1e-6, hypot(px, y))
    // 面を通り抜けると、手前の帯も開いて、真後ろから届く光と同じひとつの輪になる
    val wide = impact(r, PI) * side
    val x = px * n + (wide * cos(q) - px * n) * f.open
    val h = y * n + (-wide * sin(q) * (if (lift < 0) -1 else 1) - y * n) * f.open
    return Spot(f.image(hypot(x, h), x, h, radius), x)
  }

  private const val RINGS = 12
  private const val NEAREST = 4.6
  private const val GAP = 1.4
  private const val SLICES = 120

  /**
   * 半径を [ring] とする輪を、像の上での長さが等しくなるように切った角度。
   *
   * 面すれすれから見ると、輪の奥のわずかな部分が影の上の大きな弧に引き伸ばされる。角度で均等に置くと弧がすかすかになるので、像の長さで配る。
   */
  private fun path(f: Frame, ring: Int, again: Boolean): DoubleArray {
    val r = NEAREST + GAP * ring
    val lift = max(THIN, abs(f.lift))
    val fine = 480
    val sum = DoubleArray(fine + 1)
    var before: Pair<Double, Double>? = null
    for (k in 0..fine) {
      val phi = 2 * PI * k / fine
      val toward = sin(phi) * cos(lift)
      val y = -sin(phi) * sin(lift)
      val psi = acos(toward.coerceIn(-1.0, 1.0))
      val b = impact(r, if (again) 2 * PI - psi else psi)
      val n = max(1e-6, hypot(cos(phi), y))
      val now = b * cos(phi) / n to b * y / n
      val last = before ?: now
      // 像が縮む所にも少しは残す
      sum[k] =
          (if (k == 0) .0
          else
              sum[k - 1] +
                  hypot(now.first - last.first, now.second - last.second) +
                  .25 * r * 2 * PI / fine)
      before = now
    }
    val result = DoubleArray(SLICES + 1)
    var k = 0
    for (i in 0..SLICES) {
      val want = sum[fine] * i / SLICES
      while (k < fine - 1 && sum[k + 1] < want) k++
      result[i] = 2 * PI * (k + Show.clamp((want - sum[k]) / (sum[k + 1] - sum[k]))) / fine
    }
    return result
  }

  // ---- 光の粒

  /** 円盤を作る光の筋の種類。長さは回る角、幅は半径の差。 */
  private class Weave(
      val count: Int,
      val reach: ClosedRange<Double>,
      val span: ClosedRange<Double>,
      val width: ClosedRange<Double>,
      val alpha: Double,
      val white: Double,
      val again: Boolean = false,
  )

  private val WEAVES =
      listOf(
          // 奥から、溶け合う地の光・流れの濃淡・白熱した細い筋
          Weave(1360, 5.3..20.0, .16..(.32), .8..1.7, .17, .0),
          Weave(720, 5.1..18.0, .16..(.34), .20..(.50), .17, .06),
          Weave(760, 5.0..16.5, .14..(.40), .05..(.10), .50, .30),
          // 影の下へ回り込む、裏側の下の面
          Weave(540, 5.2..19.0, .18..(.32), .8..1.8, .17, .0, again = true),
          Weave(200, 5.0..15.0, .16..(.36), .1..(.3), .45, .3, again = true),
      )

  private val HEAT =
      Palette(
          .20 to 0x240402,
          .38 to 0x641205,
          .56 to 0xB4300A,
          .74 to 0xEE641A,
          .92 to 0xFFA24A,
          1.12 to 0xFFD596,
          1.36 to 0xFFF3DC,
          1.70 to 0xEAF3FF,
          2.20 to 0xB4D6FF,
          3.20 to 0x86B8FF,
      )

  /** 円盤の厚みの見かけの角度と、面にいちばん近い見え方。 */
  private const val PUFF = .045
  private const val THIN = .02

  /** 筋の長さは、幅の何倍以上か。 */
  private const val SLIM = 4.6

  /** 筋の弦が弧から離れてよい、長さに対する割合。 */
  private const val BOW = .045

  private const val HALO = 180
  private const val STARS = 260
  private const val ARC = 110

  fun targets(s: Double) = buildList {
    val f = frame(s)
    // 地平線そのものは見えない。輪に囲まれた影の中心を入口にする。
    if (s in 18.0..125.0)
        add(
            Hotspot(
                "hole.horizon",
                Vector3f(f.ahead).mul(29.2f),
                min(9.0, Math.toDegrees(f.now) * .72),
                0xBDACFF,
                0,
                "事象の地平線",
                "光も戻れない境界",
                "見えている黒い影の内側に",
                "光さえ抜け出せない境界があります",
            )
        )
    if (s in 18.0..158.0)
        add(
            Hotspot(
                "hole.ring",
                f.image(EDGE * 1.008, .0, 1.0, 29.2),
                3.4,
                0xFFF4CD,
                4,
                "光子リング",
                "影の縁に沿う細い光",
                "強い重力で道を曲げられた光が",
                "ブラックホールを巡って届きます",
            )
        )
    if (s in 41.0..117.0)
        add(
            Hotspot(
                "hole.disk",
                spot(f, 9.0, .0, .0, f.lift, false, 28.2).at,
                5.0,
                0xFFBD78,
                2,
                "降着円盤",
                "渦を巻く高温のガス",
                "ガスは回りながら内側へ進みます",
                "奥の光も曲がって影の上に見えます",
            )
        )
  }

  fun parts(): List<List<Swarm.Part>> {
    // 上映の途中で計算が重ならないよう、先に解いておく
    checkNotNull(table)
    val rng = Random(819)
    fun pick(range: ClosedRange<Double>, u: Double) =
        range.start + (range.endInclusive - range.start) * u
    val disk = WEAVES.flatMap { w ->
      List(w.count) { i ->
        // 内側ほど密に置く
        val width = pick(w.width, rng.nextDouble())
        val r = pick(w.reach, rng.nextDouble().pow(1.45)) + .45 * width
        val phase = 2 * PI * ((i + rng.nextDouble()) / w.count * 7 % 1)
        val span = pick(w.span, rng.nextDouble())
        val thick = rng.nextDouble(-1.0, 1.0)
        val grain = rng.nextDouble()
        Swarm.Part { flow(it.t * 60, w, r, phase, span, width, thick, grain) }
      }
    }
    val halo = List(HALO) { i -> Swarm.Part { halo(it.t * 60, i) } }
    val arc =
        List(ARC) { i ->
          val grain = rng.nextDouble()
          Swarm.Part { arc(it.t * 60, i, grain) }
        }
    val stars =
        List(STARS) {
          val y = rng.nextDouble(-1.0, 1.0)
          val a = rng.nextDouble(2 * PI)
          val k = sqrt(1 - y * y)
          val p = Vector3f((k * cos(a)).toFloat(), y.toFloat(), (k * sin(a)).toFloat())
          val grain = rng.nextDouble()
          Swarm.Part { star(it.t * 60, p, grain) }
        }
    // 出そろうまで約4秒かかるので、先に要る星から並べる
    return (stars + arc + halo + disk.shuffled(rng)).map(::listOf)
  }

  /** 回るガスの筋。両端と幅を、それぞれ曲がった光の道すじで投影する。 */
  private fun flow(
      s: Double,
      w: Weave,
      r: Double,
      phase: Double,
      span: Double,
      width: Double,
      thick: Double,
      grain: Double,
  ): Swarm.Pose? {
    if (s < 27 || s > DARK) return null
    val f = frame(s)
    // ケプラー回転。内側ほど速い
    val q = phase + 5.6 * r.pow(-1.5) * s
    val phi = f.turn(r, q, w.again)
    // 厚みの分だけ、筋ごとに面を横切る時刻がずれる。上下の弧は少しずつ入れ替わり、一度に消えない
    val tilt = f.lift + PUFF * thick
    val lift = if (tilt < 0) min(-THIN, tilt) else max(THIN, tilt)
    val far = -sin(phi)
    val turning = if (far > 0 || w.again) max(f.open, ramp(abs(tilt), .003, .016)) else 1.0
    if (turning <= 0) return null
    // 奥のものほど先に描かれるので、手前の帯は影も裏側の弧も覆う
    val radius = (if (w.again) 29.7 else 28.2 + .9 * far) - .3 * w.white + .12 * grain
    fun end(reach: Double) =
        spot(f, r, q + reach, f.turn(r, q + reach, w.again), lift, w.again, radius).at
    val center = spot(f, r, q, phi, lift, w.again, radius).at
    var (a, b) = end(-span) to end(span)
    // 急に曲がる所では、弦が弧から離れないところまで縮める
    val soft = w.width.endInclusive > .6
    val bow = if (soft) 2.2 * BOW else BOW
    val off = Vector3f(a).add(b).div(2f).distance(center) / max(.05f, a.distance(b))
    var bent = 1.0
    if (off > bow) {
      bent = max(.18, sqrt(bow / off))
      a = end(-span * bent)
      b = end(span * bent)
      val left = Vector3f(a).add(b).div(2f).distance(center) / max(.05f, a.distance(b))
      if (left > 3 * bow) return null
    }
    val middle = Vector3f(a).add(b).div(2f)
    val floor = aboveFloor(middle)
    if (floor <= 0) return null
    val inside = spot(f, max(4.9, r - .7 * width), q, phi, lift, w.again, radius)
    val outside = spot(f, r + .7 * width, q, phi, lift, w.again, radius)
    val along = Vector3f(b).sub(a)
    val length = along.length()
    val across = Vector3f(outside.at).sub(inside.at)
    val thin = across.cross(along.div(max(length, 1e-6f))).length().toDouble()
    val fine = min(1.0, f.window / .5)
    val wide = max(thin * 1.15, .045 * fine)

    // 視線方向の速さで、近づく側は明るく青白く、遠ざかる側は暗く赤く見える
    val x = (inside.x + outside.x) / 2
    val shift = sqrt(1 - 3 / r) / (1 - r.pow(-1.5) * x * cos(lift))
    val heat =
        1.76 *
            (5.2 / r).pow(.68) *
            shift.pow(.86) *
            (if (w.again) .9 else 1.0) *
            (.88 + .24 * grain) *
            (1 + 1.1 * f.blue)
    val gone = 1 - ramp(r, 9.5, 19.8)
    val rise = ramp(s, 28 + .75 * (r - 5), 42 + .9 * (r - 5))
    val light =
        w.alpha *
            rise *
            gone.pow(1.15) *
            floor *
            turning *
            (.4 + .6 * Show.clamp(shift)) *
            (.7 + .3 * grain) *
            (1 + .5 * f.blue) *
            // 上の弧が円盤へ折り返す所には、筋が重なって集まる。明るくなりすぎないよう抑える
            (if (soft && far > 0 && !w.again) .75 + .25 * ramp(far, .05, .55) else 1.0) *
            // 内側のふちは、板の形が並んで見えないように淡く始める
            (if (soft) .35 + .65 * ramp(r, 5.4, 7.4) else 1.0)
    val color = mixColor(HEAT(heat), 0xFFFFFF, w.white * Show.clamp(heat - .5))
    val last = 1 - ramp(s, DARK - 2.2, DARK)
    // 像の折り返しでは筋が短くなる。細いまま縮めるとすき間が羽根のように見えるので、淡い筋だけは幅を残して埋める
    if (inside.at.distance(outside.at) > 5 * width * f.unit) return null
    if (soft) {
      val glow = light * last * (.10 + .90 * bent.pow(1.6))
      val half = Vector3f(b).sub(a).mul(.66f)
      var size = wide * 1.25
      // 弧に沿う筋の先は、折り目で三角に並ぶ。折り目に近いほど、円盤に沿う向きへ寝かせて一続きに見せる
      val fold = if (far > 0 && !w.again) 1 - ramp(far, .22, .84) else .0
      if (fold > 0) {
        val out = Vector3f(outside.at).sub(inside.at)
        val scale = out.length() / (1.4 * width)
        out.normalize()
        if (out.dot(half) < 0) out.negate()
        val reach = scale * min(1.1, .8 * (r - 4.9)) * .9
        val across = Vector3f(half).cross(out).length()
        half.lerp(out.mul(reach.toFloat()), fold.toFloat())
        size += fold * (1.1 * across + .10 * reach - size)
      }
      return ray(
          Vector3f(middle).sub(half),
          Vector3f(middle).add(half),
          size,
          color,
          // 向きが急に変わる所の短い板は、三角のかけらに見える。細く淡くして、まわりの長い筋に埋もれさせる
          if (fold > 0) max(glow, fold * .8 * light * last) else glow,
          1.7 + 4.5 * (1 - bent) * (1 - fold) + 4.0 * ramp(r, 9.0, 17.0) + 3.0 * fold,
      )
    }
    // 短く切れた筋は木の葉に見えるので、縮めた分だけ薄くする
    return ray(a, b, wide, color, light * last * bent * bent, SLIM)
  }

  /** 光子リング。影のすぐ外を何周もしてから届いた光。 */
  private fun halo(s: Double, i: Int): Swarm.Pose? {
    if (s < 12 || s > DARK) return null
    val f = frame(s)
    val soft = i % 3 == 2
    val a = 2 * PI * (i / 3 + i % 3 / 3.0) / (HALO / 3)
    val span = if (soft) .2 else .085
    val b = EDGE * if (soft) 1.03 else 1.008
    fun at(t: Double) = f.image(b, cos(t), sin(t), 29.3 - if (soft) .0 else .1)
    val (p, q) = at(a - span) to at(a + span)
    val floor = aboveFloor(Vector3f(p).add(q).div(2f))
    if (floor <= 0) return null
    val beam = .5 + .5 * cos(a)
    val lit =
        ramp(s, 12.0, 20.0) * (.35 + .65 * ramp(s, 36.0, 56.0)) * (1 - ramp(s, DARK - 1.6, DARK))
    val fine = min(1.0, min(f.now / .12, f.window / .4))
    val color = mixColor(mixColor(0xFFC890, 0xFFFBF0, beam), 0xCFE8FF, f.blue)
    return if (soft)
        ray(
            p,
            q,
            .42 * fine,
            mixColor(color, mixColor(0xFF9A48, 0x3F86FF, f.blue), .7),
            .13 * lit * (.4 + .6 * beam) * floor,
            4.0,
        )
    else ray(p, q, .085 * fine, color, .95 * lit * (.45 + .55 * beam) * floor)
  }

  /** 真後ろを横切る明るい星の光が、弧から輪になり、また弧へほどける。 */
  private fun arc(s: Double, i: Int, grain: Double): Swarm.Pose? {
    if (s < 6 || s > 44) return null
    val f = frame(s)
    if (f.start <= 0) return null
    val off = (s - 20) * .0052
    val a = 2 * PI * (i + .5 * (i % 2)) / ARC
    val size = .012
    val beta = off * cos(a - 2.4)
    val miss = off * sin(a - 2.4)
    val ring = f.start * RING
    val theta = (beta + sqrt(beta * beta + 4 * ring * ring)) / 2
    val light =
        exp(-miss * miss / (2 * size * size)) * ramp(s, 6.0, 11.0) * (1 - ramp(s, 33.0, 43.0))
    val thin = i % 2 == 0
    val span = if (thin) .075 else .12
    fun at(t: Double) = f.point(theta + (grain - .5) * .004, cos(t), sin(t), 29.0)
    return ray(
        at(a - span),
        at(a + span),
        if (thin) .07 else .3,
        if (thin) 0xE8F3FF else 0x86B6FF,
        light * if (thin) .95 else .3,
        4.0,
    )
  }

  /** 星表にない微かな星。輪の近くでは弧に引き伸ばされる。 */
  private fun star(s: Double, p: Vector3f, grain: Double): Swarm.Pose? {
    if (s > DARK) return null
    val f = frame(s)
    val seen = lens(p, s)
    val at = Vector3f(seen).mul(29.8f)
    val floor = aboveFloor(at)
    if (floor <= 0) return null
    val fine = min(1.0, f.window / .5)
    val side = (.045 + .06 * grain * grain) * fine
    val beta = max(.004, acos(p.dot(f.ahead).toDouble().coerceIn(-1.0, 1.0)))
    val theta = acos(seen.dot(f.ahead).toDouble().coerceIn(-1.0, 1.0))
    val stretch =
        if (f.start <= 0) 1.0 else min(14.0, sin(theta) / sin(beta) / f.boost.coerceAtLeast(1.0))
    val light =
        ramp(s, .5, 3.0) *
            (.35 + .6 * grain) *
            veil(seen, s) *
            floor *
            (1 - ramp(s, DARK - 3, DARK - .5))
    val color = mixColor(mixColor(0xFFE2C0, 0xBCD6FF, (grain * 7) % 1), 0xCFE8FF, f.blue)
    if (stretch < 1.6) return dot(at, side, color, light)
    val around = Vector3f(seen).cross(f.ahead)
    if (around.lengthSquared() < 1e-8f) return null
    around.normalize().mul((side * stretch * .8).toFloat())
    return ray(Vector3f(at).sub(around), Vector3f(at).add(around), side, color, light)
  }
}
