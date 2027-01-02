package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 膨らんだ赤い星と、そのガスを吸い取る小さな重い星。長さは2つの星の間を1とし、赤い星の中心を原点、相手を x=1 に置く（z が軌道の軸）。
 *
 * 赤い星の形は、2つの重力と遠心力の釣り合う面（ロシュ・ローブ）を解いて求める。ガスの流れは、内側のラグランジュ点からこぼれた粒の道すじを、同じ力で解いたもの。見る場所の近さは、頭上に広がって見えるよう選んである。
 */
internal object Binary {
  /** 赤い星と相手の星の重さ（合わせて1）と、2つの重心。 */
  private const val LIGHT = .286
  private const val HEAVY = 1 - LIGHT
  private const val PIVOT = HEAVY

  /** 円盤の縁の半径。 */
  private const val RIM = .205

  /** ジェットが噴き上がる時刻。曲の山場と合わせる。 */
  const val NOVA = 124.0

  // ---- 重力

  private fun potential(x: Double, y: Double, z: Double): Double {
    val a = sqrt(x * x + y * y + z * z)
    val b = sqrt((x - 1) * (x - 1) + y * y + z * z)
    val c = x - PIVOT
    return -LIGHT / a - HEAVY / b - .5 * (c * c + y * y)
  }

  /** 2つの星の引力が釣り合う、内側のラグランジュ点。 */
  private val GATE =
      (1..900).map { it / 1000.0 }.filter { it in .2..(.8) }.maxBy { potential(it, .0, .0) }

  private const val ANGLES = 90

  /** 相手の星の向きから角度を測った、赤い星の半径。 */
  private val shape =
      DoubleArray(ANGLES + 1) { i ->
        val a = PI * i / ANGLES
        val level = potential(GATE, .0, .0)
        var r = .05
        while (r < GATE - 1e-4 && potential(r * cos(a), .0, r * sin(a)) < level) r += 5e-4
        r
      }

  private fun radius(a: Double): Double {
    val x = (a / PI * ANGLES).coerceIn(.0, ANGLES - .001)
    val i = x.toInt()
    return shape[i] + (shape[i + 1] - shape[i]) * (x - i)
  }

  /** 赤い星の表面の点。[a] は相手の向きからの角度、[t] はそのまわりの角度。 */
  private fun skin(a: Double, t: Double): Vector3d {
    val r = radius(a)
    return Vector3d(r * cos(a), r * sin(a) * cos(t), r * sin(a) * sin(t))
  }

  private fun normal(a: Double, t: Double): Vector3d {
    val low = max(1e-3, a - .02)
    val high = min(PI - 1e-3, a + .02)
    val along = skin(high, t).sub(skin(low, t))
    val round = Vector3d(.0, -sin(t), cos(t))
    return along.cross(round).normalize().let { if (it.dot(skin(a, t)) < 0) it.negate() else it }
  }

  /** こぼれたガスの道すじ。円盤の縁に届くまで。 */
  private val fall: List<Vector3d> = run {
    val p = Vector3d(GATE + .004, .0, .0)
    val v = Vector3d(.06, .0, .0)
    val path = arrayListOf(Vector3d(p))
    val h = .002
    while (path.size < 4000) {
      fun slope(axis: Int): Double {
        val d = 1e-4
        fun at(e: Double) =
            potential(p.x + if (axis == 0) e else .0, p.y + if (axis == 1) e else .0, .0)
        return -(at(d) - at(-d)) / (2 * d)
      }
      // 回る座標で見ると、動く向きに対して横へ曲がる
      v.add((slope(0) + 2 * v.y) * h, (slope(1) - 2 * v.x) * h, .0)
      p.add(Vector3d(v).mul(h))
      path += Vector3d(p)
      if (p.distance(1.0, .0, .0) < RIM * .96) break
    }
    // 長さが等しくなるように取り直す
    val run = DoubleArray(path.size)
    for (i in 1 until path.size) run[i] = run[i - 1] + path[i].distance(path[i - 1])
    List(FALL + 1) { k ->
      val want = run.last() * k / FALL
      path[run.indexOfFirst { it >= want - 1e-12 }]
    }
  }

  private const val FALL = 60

  /** ガスの流れの、割合 [u]（0〜1）の点。 */
  private fun stream(u: Double): Vector3d {
    val x = (u.coerceIn(.0, 1.0) * FALL).coerceAtMost(FALL - .001)
    val i = x.toInt()
    return Vector3d(fall[i]).lerp(fall[i + 1], x - i)
  }

  /** 流れが円盤に突き当たる角度。 */
  private val IMPACT = fall.last().let { kotlin.math.atan2(it.y, it.x - 1) }

  // ---- 見る場所

  /** 赤い星が昇るあいだの、空の傾き。 */
  private val rising =
      Curve(2.0 to -1.40, 8.0 to -1.24, 18.0 to -.86, 32.0 to -.36, 46.0 to -.06, 56.0 to .0)

  /** 軌道をめぐる角度。 */
  private val orbit = Curve(40.0 to .0, 70.0 to .10, 100.0 to .42, 130.0 to .80, 168.0 to 1.15)

  /** 頭上の流れまでの高さ。だんだん近づき、最後に引く。 */
  private val height =
      Curve(.0 to .54, 40.0 to .50, 72.0 to .40, 100.0 to .37, 122.0 to .43, 168.0 to .52)

  private class Frame(val s: Double) {
    private val lean = rising(s)
    private val turn = orbit(s)
    private val high = height(s)
    val on = ramp(s, 2.0, 6.0) * (1 - ramp(s, 160.0, 167.0))

    /** 2つの星の間の点を、見る場所からの位置（x が東、y が上、z が南）へ。 */
    fun world(p: Vector3d): Vector3d {
      val q = Vector3d(p.y, p.z, -(p.x - MIDDLE))
      return q.rotateY(turn).add(.0, high, .0).rotateX(-lean)
    }

    /** 見る場所の、2つの星の間での位置。 */
    val eye: Vector3d =
        Vector3d(.0, -high, .0).rotateY(-turn).let { Vector3d(MIDDLE - it.z, it.x, it.y) }

    fun see(p: Vector3d): Seen {
      val d = world(p)
      val far = max(1e-6, d.length())
      val r = 23.0 + 6.3 * far / (far + .6)
      return Seen(Vector3f(d.mul(r / far)), far, r / far)
    }

    val giant = world(Vector3d())
    val small = world(Vector3d(1.0, .0, .0))
  }

  private class Seen(val at: Vector3f, val far: Double, val k: Double) {
    val floor = aboveFloor(at)
    /** 大きな星は地平線で切れるので、もやに沈むようにゆるやかに消す。 */
    val low = ramp(at.y.toDouble(), -.2, 6.0)
  }

  /** 真上に来る点。 */
  private const val MIDDLE = .50

  @Volatile private var last: Frame? = null

  private fun frame(s: Double): Frame = last?.takeIf { it.s == s } ?: Frame(s).also { last = it }

  /** 赤い星と円盤に隠れる星を消す。 */
  fun veil(p: Vector3f, s: Double): Double {
    val f = frame(s)
    var seen = 1.0
    for (k in 0..5) {
      val x = GATE * k / 5.5
      val size = if (k == 0) .29 else if (k < 3) .27 - .03 * k else .20 - .04 * (k - 2)
      seen = min(seen, clear(p, f.world(Vector3d(x, .0, .0)), size))
    }
    return min(seen, .15 + .85 * clear(p, f.small, .16))
  }

  private fun clear(p: Vector3f, at: Vector3d, size: Double): Double {
    val far = at.length()
    val away = acos(((p.x * at.x + p.y * at.y + p.z * at.z) / far).coerceIn(-1.0, 1.0))
    val edge = asin(min(1.0, size / far))
    return ramp(away, edge * 1.0, edge * 1.12)
  }

  fun targets(s: Double) = buildList {
    val f = frame(s)
    if (f.on < .5) return@buildList
    val giant = f.see(Vector3d())
    if (giant.low > .5)
        add(
            Hotspot(
                "binary.giant",
                giant.at,
                9.0,
                0xFF996A,
                0,
                "赤色巨星",
                "ロシュ・ローブを満たした星",
                "星がふくらみ、自分の側にガスを",
                "保てる範囲いっぱいに広がっています",
            )
        )
    if (s >= 54)
        add(
            Hotspot(
                "binary.stream",
                f.see(stream(.28)).at,
                4.8,
                0xFFD18D,
                2,
                "L1 の炎の滝",
                "連星の間を渡るガス",
                "二つの星の間の通り道、L1 を越え",
                "赤色巨星のガスが流れ出します",
            )
        )
    if (s >= 66)
        add(
            Hotspot(
                "binary.disk",
                f.see(Vector3d(1.0, .0, .0)).at,
                7.0,
                0xB1DEFF,
                4,
                "白色矮星の降着円盤",
                "小さな星を囲むガスの渦",
                "流れ込んだガスが円盤を作り",
                "内側ほど速く回っています",
            )
        )
  }

  fun parts(): List<List<Swarm.Part>> {
    val random = Random(2_026)
    val all =
        glare() +
            companion() +
            dusk(random) +
            body(random) +
            corona(random) +
            falls(random) +
            disk(random) +
            splash(random) +
            nova(random)
    return all.map { f -> listOf(Swarm.Part { scene -> f(frame(scene.t * 60)) }) }
  }

  // ---- 夕焼け

  private const val DUSK = 900

  private val AFTERGLOW =
      Palette(
          -.02 to 0xFFA050,
          .08 to 0xFF6A40,
          .20 to 0xD03E60,
          .36 to 0x7E3088,
          .56 to 0x3A2474,
          .80 to 0x140E3A,
      )

  /** 地平線を取り巻く、異世界の薄明。高さだけで色を決め、横に長い光を重ねる。 */
  private fun dusk(random: Random): List<(Frame) -> Swarm.Pose?> =
      List(DUSK) { i ->
        val h = -.03 + .86 * ((i + .5) / DUSK).pow(1.35)
        val a = i * 2.399963
        val g = random.nextDouble()
        val at =
            Vector3f((cos(h) * sin(a)).toFloat(), sin(h).toFloat(), (cos(h) * cos(a)).toFloat())
        val level = Vector3f(cos(a).toFloat(), 0f, -sin(a).toFloat())
        val p = Vector3f(at).mul((29.7 + .4 * g).toFloat())
        fun(f: Frame): Swarm.Pose? {
          val s = f.s
          val toward = .5 + .5 * cos(a - f.sunside())
          val left =
              (if (i % 2 == 0) .34 else .0) +
                  (if (i % 2 == 0) .66 else 1.0) * (1 - ramp(s, 34.0, 74.0))
          val light = ramp(s, .4, 2.5) * (1 - ramp(s, 158.0, 166.0)) * (.42 + .70 * toward) * left
          val color = Projector.dim(AFTERGLOW(h), Show.clamp(light * 1.05))
          val alpha = .14
          if (light < .10) return null
          return Swarm.Pose(
              Cut.needle(24.0 + 12 * g, 2.4 + 2.2 * h + g).at(p, Sky.facing(p, level)),
              Swarm.argb(color, alpha * ramp(light, .08, .25) * aboveFloor(p)),
          )
        }
      }

  /** 赤い星のある方角。 */
  private fun Frame.sunside() = kotlin.math.atan2(giant.x, giant.z)

  // ---- 赤い星

  private const val SKIN = 2700
  private const val CORE = 460
  private const val BEAK = 34

  private val FIRE =
      Palette(
          .0 to 0x2A0404,
          .18 to 0x6A1006,
          .36 to 0xB8280A,
          .54 to 0xEC5416,
          .70 to 0xFF8A34,
          .86 to 0xFFC070,
          1.05 to 0xFFECC4,
      )

  /** 湧き上がる細胞のむら（およそ -1〜1）。 */
  private fun cells(p: Vector3d, s: Double): Double {
    val (x, y, z) = Triple(p.x * 13, p.y * 13, p.z * 13)
    val a = sin(1.3 * x + 1.7 * sin(.9 * y + .23 * s) + .11 * s)
    val b = sin(1.5 * y + 1.9 * sin(1.1 * z - .19 * s) + 2.0)
    val c = sin(1.4 * z + 1.8 * sin(1.2 * x + .17 * s) + 4.0)
    return (a + b + c) / 2.4 + .35 * sin(2.7 * x - 2.2 * y + 2.9 * z + .4 * s)
  }

  private fun body(random: Random): List<(Frame) -> Swarm.Pose?> {
    fun place(i: Int, n: Int): Pair<Double, Double> {
      // 相手に向いたとがった先を、いくらか細かく
      val y = 1 - 2 * (i + .5) / n
      val a = acos(y).let { it - .36 * sin(it) }
      return a to i * 2.399963 + random.nextDouble(-.2, .2)
    }
    // 奥の星を隠す、濃い下地
    val core =
        List(CORE) { i ->
          val (a, t) = place(i, CORE)
          val p = skin(a, t)
          val n = normal(a, t)
          val inner = Vector3d(p).sub(Vector3d(n).mul(.016 + .010 * (1 - ramp(a, .1, .5))))
          val size = .076 * (.46 + .54 * ramp(a, .1, .75))
          val around = Vector3d(n).cross(1.0, .1, .0).normalize()
          // とがった先では、まわりへはみ出さないよう先の向きに沿わせる
          val along =
              Vector3d(n)
                  .cross(around)
                  .mul(1 - ramp(a, .25, .8))
                  .add(around.mul(ramp(a, .25, .8)))
                  .normalize()
          val slender = .8 - .35 * (1 - ramp(a, .1, .6))
          fun(f: Frame): Swarm.Pose? {
            val view = Vector3d(f.eye).sub(p).normalize()
            val mu = view.dot(n)
            if (mu < -.05) return null
            // 縁の板は輪郭に沿わせ、内側へ寄せる
            val rim = Vector3d(n).cross(view).normalize()
            if (rim.dot(along) < 0) rim.negate()
            val way = Vector3d(along).mul(mu).add(rim.mul(1 - mu)).normalize()
            return patch(
                f,
                inner,
                n,
                way,
                size,
                size * slender,
                FIRE(.16 + .38 * max(.12 * (1 - ramp(a, .3, .8)), mu).pow(.7)),
                .72,
                1.03f,
            )
          }
        }
    // とがった先は、芯に沿った濃い光で埋める
    val beak =
        List(BEAK) { i ->
          val a = .02 + .52 * (1 - (i + .5) / BEAK)
          val r = radius(a)
          val x = Vector3d(r * cos(a) - .004, .0, .0)
          val wide = r * sin(a)
          fun(f: Frame): Swarm.Pose? {
            val v = f.see(x)
            val on = f.on * v.low
            if (on <= .05) return null
            // 芯に直角な横木を積み、輪郭からはみ出さずに奥を隠す
            val side = Vector3d(f.eye).sub(x).cross(1.0, .0, .0).normalize().mul(wide * .90)
            return ray(
                f.see(Vector3d(x).sub(side)).at.mul(1.08f),
                f.see(Vector3d(x).add(side)).at.mul(1.08f),
                (.018 + .30 * wide) * v.k,
                FIRE(.44 + .04 * i / BEAK),
                .60 * on,
                2.2,
            )
          }
        }
    val surface =
        List(SKIN) { i ->
          val (a, t) = place(i, SKIN)
          val p = skin(a, t)
          val n = normal(a, t)
          val g = random.nextDouble()
          val fine = i % 5 < 2
          val long =
              (if (fine) .034 + .034 * g else .034 + .024 * g) * (.42 + .58 * ramp(a, .1, .8))
          val wide =
              (if (fine) .0022 + .0022 * g else .0050 + .0040 * g) * (.6 + .4 * ramp(a, .1, .8))
          fun(f: Frame): Swarm.Pose? {
            val s = f.s
            val view = Vector3d(f.eye).sub(p).normalize()
            val mu = view.dot(n)
            if (mu < .015) return null
            // むらの等高線に沿わせると、細胞を縁取って渦を巻く筋になる。細胞の真ん中では短くする
            val d = .004
            fun rise(x: Double, y: Double, z: Double) =
                cells(Vector3d(p).add(x, y, z), s) - cells(Vector3d(p).sub(x, y, z), s)
            val slope = Vector3d(rise(d, .0, .0), rise(.0, d, .0), rise(.0, .0, d)).div(2 * d)
            val along = Vector3d(n).cross(slope)
            val steep = ramp(along.length(), 1.0, 9.0)
            along.normalize()
            val rim = Vector3d(n).cross(view).normalize()
            if (rim.dot(along) < 0) rim.negate()
            val edge = (1 - mu).pow(1.3)
            val way = Vector3d(along).mul(1 - edge).add(rim.mul(edge)).normalize()
            val boil = cells(p, s)
            val wave = .5 + .5 * sin(2.2 * s + 40 * along.dot(p) + 9 * g)
            // 青白い相手の星に照らされる側
            val lit = max(.0, Vector3d(1.0, .0, .0).sub(p).normalize().dot(n))
            val burst = bell(s, NOVA + 1.5, 4.0)
            val heat =
                .10 +
                    .44 * mu.pow(.6) +
                    .27 * boil * mu.pow(.3) +
                    (if (fine) .10 * wave else .0) +
                    lit * (.05 + .28 * burst)
            val color = mixColor(FIRE(heat), 0xE8F0FF, .30 * lit * burst)
            return patch(
                f,
                p,
                n,
                way,
                long * (.45 + .55 * mu) * (.28 + .72 * steep),
                wide,
                color,
                (if (fine) .26 + .30 * wave else .26 + .14 * g),
                slim = 6.0,
            )
          }
        }
    return core + beak + surface
  }

  /** 面 [n] に貼りついた、[way] へ伸びる光。斜めから見えるぶんだけ、幅が縮む。 */
  private fun patch(
      f: Frame,
      p: Vector3d,
      n: Vector3d,
      way: Vector3d,
      long: Double,
      wide: Double,
      color: Int,
      light: Double,
      back: Float = 1f,
      slim: Double = 1.9,
  ): Swarm.Pose? {
    val v = f.see(p)
    if (f.on * v.low <= .02) return null
    val half = Vector3d(way).mul(long)
    val from = f.see(Vector3d(p).sub(half)).at
    val to = f.see(Vector3d(p).add(half)).at
    // 地平線の近くでは水平に寝かせる。縦のまま消すと、下の縁がぎざぎざに欠けて見える
    val lie = (.06 + .94 * ramp(v.at.y.toDouble(), 1.0, 9.0)).toFloat()
    val lean = Vector3f(to).sub(from)
    val full = lean.length()
    val level = Vector3f(v.at.z, 0f, -v.at.x).normalize()
    if (level.dot(lean) < 0) level.negate()
    lean.y *= lie
    val view = Vector3d(f.eye).sub(p).normalize()
    // 下地は、寝かせて縮んだぶんを横へ伸ばして、すき間を作らない。輪郭の近くは、はみ出すので伸ばさない
    if (back > 1f) {
      val front = ramp(view.dot(n), .55, .9) * ramp(v.at.y.toDouble(), 1.0, 4.0)
      lean.add(level.mul((1 - lie) * .6f * full * front.toFloat()))
    }
    lean.div(2f)
    from.set(v.at).sub(lean)
    to.set(v.at).add(lean)
    val across = Vector3d(n).cross(way)
    val seen = sqrt(max(.0, 1 - across.dot(view).pow(2)))
    val size = max(.05, 2.6 * wide * seen * v.k)
    return ray(from.mul(back), to.mul(back), size, color, light * f.on * v.low, slim)
  }

  private fun corona(random: Random): List<(Frame) -> Swarm.Pose?> {
    // 星を包む、暗い赤のにじみ
    val haze =
        List(26) { k ->
          val share = 1 - k / 26.0
          fun(f: Frame): Swarm.Pose? {
            val v = f.see(Vector3d(.05, .0, .0))
            val along = f.see(Vector3d(.3, .0, .0)).at.sub(v.at)
            val size = min(40.0, (.62 + .44 * share) * v.k)
            val light = f.on * ramp(v.at.y.toDouble(), 3.0, 14.0)
            if (light <= .05) return null
            val out = Vector3f(v.at).normalize().mul(29.6f)
            return glow(
                out,
                along,
                size * 1.12,
                size,
                k * 2.4,
                Projector.dim(0xA0280E, .10 + .55 * (1 - share).pow(1.6)),
                .115 * light,
            )
          }
        }
    // 縁から立ちのぼる炎。弧を描いて表面へ戻る
    val flames =
        List(130) { i ->
          val a = acos(random.nextDouble(-1.0, .92))
          val t = i * 2.399963
          val p = skin(a, t)
          val n = normal(a, t)
          val side = Vector3d(n).cross(sin(3.0 * i), cos(5.0 * i), sin(7.0 * i)).normalize()
          val g = random.nextDouble()
          val high = .010 + .040 * g * g * g + .010 * g
          val beat = random.nextDouble()
          fun(f: Frame): Swarm.Pose? {
            val view = Vector3d(f.eye).sub(p).normalize()
            val mu = view.dot(n)
            // 横から見える所だけ
            val edge = 1 - ramp(abs(mu), .10, .42)
            val u = (beat + f.s / (5 + 5 * g)) % 1
            val light = edge * sin(PI * u) * .42
            if (light < .06 || mu < -.32) return null
            val foot = Vector3d(p).add(Vector3d(side).mul(-high * .7))
            val top =
                Vector3d(p)
                    .add(Vector3d(n).mul(high * (.2 + .9 * u)))
                    .add(Vector3d(side).mul(high * (.7 + .8 * u)))
            val v = f.see(p)
            if (v.low * f.on < .02) return null
            return ray(
                f.see(foot).at,
                f.see(top).at,
                .0045 * v.k,
                mixColor(0xFF9A50, 0xD02A18, u),
                light * v.low * f.on,
                8.0,
            )
          }
        }
    return haze + flames
  }

  // ---- 炎の滝

  private const val STREAMS = 900

  private val flowing = { s: Double -> ramp(s, 40.0, 56.0) }

  private fun falls(random: Random): List<(Frame) -> Swarm.Pose?> =
      List(STREAMS) { i ->
        val lane = random.nextDouble(2 * PI)
        val out = sqrt(random.nextDouble())
        val beat = random.nextDouble()
        val g = random.nextDouble()
        val kind = if (i % 5 < 2) 0 else if (i % 5 < 4) 1 else 2
        val pace = 1 / (9.0 + 3.0 * g)
        val long = listOf(.24, .24, .17)[kind] * (.7 + .6 * g)
        /** 表面からとがった先へ集まり（u<0）、こぼれて落ちていく。 */
        fun at(u: Double, s: Double): Vector3d {
          if (u < 0) {
            val a = .02 + .62 * (-u / LIP).pow(1.25)
            return skin(a, lane + .5 * u).mul(1.012)
          }
          val p = stream(u)
          val next = stream(u + .02).sub(p)
          if (next.lengthSquared() < 1e-12) next.set(stream(1.0).sub(stream(.97)))
          val side = Vector3d(next).normalize().cross(.0, .0, 1.0)
          // 落ちるほど細く締まり、少しずつほどけた筋が外へ舞う
          val wide =
              .014 +
                  .046 *
                      sin(PI * min(1.0, u.coerceAtLeast(.0) * .9 + .1)).pow(1.1) *
                      (1 + if (kind == 2) .45 else .0)
          val w = lane + 1.5 * u + .25 * s
          return p.add(side.mul(out * wide * cos(w))).add(.0, .0, out * wide * sin(w))
        }
        fun(f: Frame): Swarm.Pose? {
          val s = f.s
          val lit = flowing(s) * f.on
          if (lit <= .02) return null
          // 先が円盤へ届くまで、滝は少しずつ伸びていく
          val front = 1.15 * ramp(s, 43.0, 62.0)
          val x = (beat + s * pace) % 1
          val u = -LIP + (1 + LIP) * x.pow(.92)
          if (u > front) return null
          val middle = f.see(at(u, s))
          val from = f.see(at(u - long * .5, s)).at
          val to = f.see(at(min(1.0, u + long * .5), s)).at
          val wide = listOf(.026, .0052, .0022)[kind] * (.7 + .6 * g) * middle.k
          val hot = ramp(u, -.1, 1.0)
          val color =
              when (kind) {
                0 -> mixColor(0xB02A10, 0xF87A2C, hot * (1.2 - .7 * out))
                1 -> mixColor(0xF05A24, 0xFFD894, (.25 + .75 * hot) * (1.1 - .7 * out))
                else -> mixColor(0xFFB060, 0xFFF4DC, hot)
              }
          val ends = ramp(x, .0, .14) * (1 - ramp(x, .93, 1.0))
          val flicker = .82 + .18 * sin(3.1 * s + 20 * g)
          val light =
              lit * ends * flicker * middle.floor * listOf(.17, .42, .80)[kind] * (.65 + .35 * hot)
          if (light < .06) return null
          return ray(from, to, max(.045, wide), color, light, if (kind == 0) 7.0 else 18.0)
        }
      }

  private const val LIP = .38

  // ---- 円盤

  private val HEAT =
      Palette(
          .10 to 0x4A1006,
          .30 to 0xA83008,
          .48 to 0xF07020,
          .64 to 0xFFB45C,
          .78 to 0xFFECC8,
          .90 to 0xDCEBFF,
          1.10 to 0x9CC4FF,
      )

  private fun disk(random: Random): List<(Frame) -> Swarm.Pose?> =
      List(1350) { i ->
        val kind = if (i % 7 < 3) 0 else if (i % 7 < 5) 1 else 2
        val r = .012 + (RIM * 1.04 - .012) * random.nextDouble().pow(.72)
        val phase = i * 2.399963
        val span = .22 + .24 * random.nextDouble()
        val g = random.nextDouble()
        val z = (random.nextDouble() - .5) * .012 * (.3 + r / RIM)
        val wide = listOf(.022, .010, .0026)[kind] * (.95 + .4 * r / RIM) * (.7 + .6 * g)
        // 内側ほど速く回る
        val speed = min(1.5, .52 * (.10 / r).pow(1.5))
        fun(f: Frame): Swarm.Pose? {
          val s = f.s
          val on = f.on * ramp(s, 48 + 60 * (RIM - r), 62 + 60 * (RIM - r))
          if (on <= .02) return null
          val turn = phase - speed * s
          // 流れこむガスが残す、2本の渦の筋
          val arm = .5 + .5 * cos(2 * (turn - IMPACT) - 3.4 * ln(r / RIM))
          fun at(b: Double) =
              Vector3d(1 + r * (1 + .10 * b) * cos(turn - b), r * (1 + .10 * b) * sin(turn - b), z)
          val v = f.see(at(.0))
          val near = turn - IMPACT
          val struck = exp(-((1 - cos(near)) * 5)) * ramp(r, RIM * .6, RIM)
          val glowing =
              .16 + .86 * max(.0, 1 - r / RIM).pow(.70) + .16 * arm + .28 * struck + .06 * (g - .5)
          val edge = 1 - ramp(r, RIM * .80, RIM * 1.05)
          val fire = 1 + .35 * bell(s, NOVA, 5.0)
          val light =
              on *
                  v.floor *
                  fire *
                  listOf(.20 + .26 * (1 - ramp(r, .05, .11)), .26, .60)[kind] *
                  (.45 + .55 * edge) *
                  (.75 + .25 * arm)
          if (light < .06) return null
          return ray(
              f.see(at(-span)).at,
              f.see(at(span)).at,
              max(.035, 2.0 * wide * v.k * f.tilt()),
              HEAT(glowing),
              light,
              if (kind == 2) 7.0 else 3.0,
          )
        }
      }

  /** 円盤を斜めから見るときの、幅の縮み。 */
  private fun Frame.tilt(): Double {
    val d = Vector3d(eye).sub(1.0, .0, .0)
    return .35 + .65 * abs(d.z) / d.length()
  }

  /** 円盤の中心の、小さく重い星。 */
  private fun companion(): List<(Frame) -> Swarm.Pose?> =
      List(LAYERS) { k ->
        fun(f: Frame): Swarm.Pose? {
          val v = f.see(Vector3d(1.0, .0, .0))
          val burst = bell(f.s, NOVA + .6, 2.4)
          val pulse = 1 + .05 * sin(2.7 * f.s)
          return sparkle(
              v.at.mul(.985f),
              k,
              (.24 + .34 * burst) * pulse,
              0xB4D2FF,
              f.on * v.floor,
              12.0 + 8 * burst,
          )
        }
      }

  /** 流れが円盤にぶつかる所の火花。 */
  private fun splash(random: Random): List<(Frame) -> Swarm.Pose?> {
    val spot = fall.last()
    val inward = Vector3d(stream(1.0)).sub(stream(.95)).normalize()
    val lit = { s: Double -> ramp(s, 60.0, 66.0) }
    val star =
        List(LAYERS) { k ->
          fun(f: Frame): Swarm.Pose? {
            val v = f.see(spot)
            val flicker = .85 + .15 * sin(7 * f.s) * sin(4.3 * f.s)
            return sparkle(
                v.at.mul(.984f),
                k,
                .20 * flicker,
                0xFFD8A0,
                f.on * lit(f.s) * v.floor,
                7.0,
            )
          }
        }
    val sparks =
        List(120) { i ->
          val way =
              Vector3d(
                      random.nextDouble(-1.0, 1.0),
                      random.nextDouble(-1.0, 1.0),
                      random.nextDouble(-1.0, 1.0),
                  )
                  .normalize()
                  .sub(Vector3d(inward).mul(.4))
          val g = random.nextDouble()
          val beat = random.nextDouble()
          fun(f: Frame): Swarm.Pose? {
            val u = (beat + f.s / (1.6 + 1.6 * g)) % 1
            val far = (.015 + .085 * g) * u.pow(.7)
            val v = f.see(Vector3d(spot).add(Vector3d(way).mul(far)))
            val light = f.on * lit(f.s) * v.floor * ramp(u, .0, .12) * (1 - ramp(u, .4, 1.0)) * .9
            if (light < .08) return null
            val to = f.see(Vector3d(spot).add(Vector3d(way).mul(far + .010 + .014 * (1 - u)))).at
            return ray(
                v.at.mul(.986f),
                to.mul(.986f),
                .06 + .05 * g,
                mixColor(0xFFF4DC, 0xFF7A2C, u),
                light,
                5.0,
            )
          }
        }
    return star + sparks
  }

  /** 昇ってくる前、地平線の下から射す光の筋。 */
  private fun glare(): List<(Frame) -> Swarm.Pose?> =
      List(54) { i ->
        val t = PI * (i + .5) / 54
        val g = (i * .618034) % 1
        fun(f: Frame): Swarm.Pose? {
          val s = f.s
          val on = ramp(s, 1.0, 4.0) * (1 - ramp(s, 24.0, 38.0))
          if (on < .05) return null
          val side = f.sunside()
          fun at(d: Double): Vector3f {
            val (x, y) = d * cos(t) to d * sin(t)
            return Vector3f(
                    (sin(side - x) * cos(y)).toFloat(),
                    sin(y).toFloat(),
                    (cos(side - x) * cos(y)).toFloat(),
                )
                .mul(29.2f)
          }
          val breath = .7 + .3 * sin(.8 * s + 9 * g)
          return ray(
              at(.10),
              at(.55 + .55 * g),
              1.0 + 2.0 * g,
              mixColor(0xE85A38, 0x7A2A60, g),
              .14 * on * breath,
              5.0,
          )
        }
      }

  // ---- 新星

  private val blazing = { s: Double ->
    ramp(s, NOVA - 1.0, NOVA + 2.5) * (1 - ramp(s, 142.0, 154.0))
  }

  private fun nova(random: Random): List<(Frame) -> Swarm.Pose?> {
    // 両極から噴き上がるジェット。芯のまわりを、細い筋がねじれながら昇る
    val jets =
        List(2 * 90) { i ->
          val way = if (i % 2 == 0) 1.0 else -1.0
          val j = i / 2
          val g = random.nextDouble()
          val lane = random.nextDouble(2 * PI)
          val kind = if (j < 18) 0 else if (j < 40) 1 else 2
          fun(f: Frame): Swarm.Pose? {
            val s = f.s
            val on = blazing(s) * f.on
            if (on <= .02) return null
            val reach = .95 * ramp(s, NOVA - 1.0, NOVA + 5.0)
            fun at(d: Double, wide: Double): Vector3d {
              val w = lane + 15 * d - 3.0 * s
              val open = wide * (.10 + d)
              return Vector3d(1 + open * cos(w), open * sin(w), way * d)
            }
            val u = if (kind == 0) (j % 9 + .5) / 9 else (g + s / (2.6 + 2 * g)) % 1
            val d = reach * u
            val long = if (kind == 0) reach / 9 * .95 else .05 + .05 * g
            val wide = listOf(.0, .045, .06)[kind]
            val v = f.see(at(d, wide))
            val fade = (1 - ramp(u, .45, 1.0)) * ramp(u, -.02, .06)
            val beat = .85 + .15 * sin(5 * s - 12 * d)
            val light = on * v.floor * fade * beat * listOf(.62, .15, .60)[kind]
            if (light < .06) return null
            val size = listOf(.0065 + .010 * u, .026 + .03 * u, .0045)[kind] * v.k
            val color = mixColor(listOf(0xF4F9FF, 0x4C78F0, 0xB8D6FF)[kind], 0x8C6CF0, .7 * u)
            return ray(
                f.see(at(max(.0, d - long), wide)).at.mul(.987f),
                f.see(at(d + long, wide)).at.mul(.987f),
                max(.05, size),
                color,
                light,
                if (kind == 1) 4.0 else 9.0,
            )
          }
        }
    // 夜空へ広がる光の輪
    val rings =
        List(3 * 80) { i ->
          val j = i / 80
          val a = 2 * PI * (i % 80) / 80
          val g = random.nextDouble()
          fun(f: Frame): Swarm.Pose? {
            val age = f.s - NOVA - 2.6 * j
            if (age < .0 || age > 13) return null
            val r = .10 + 1.25 * (1 - exp(-.16 * age))
            val v = f.see(Vector3d(1.0, .0, .0))
            val ahead = Vector3f(v.at).normalize()
            val x = Vector3f(0f, 1f, 0f).cross(ahead).normalize()
            val y = Vector3f(ahead).cross(x)
            fun at(t: Double): Vector3f {
              val b = r * (1 + .018 * sin(3 * t + j) + .008 * sin(7 * t + 2 * j))
              return Vector3f(ahead)
                  .mul(cos(b).toFloat())
                  .add(Vector3f(x).mul((sin(b) * cos(t)).toFloat()))
                  .add(Vector3f(y).mul((sin(b) * sin(t)).toFloat()))
                  .mul(28.6f)
            }
            val (p, q) = at(a - .13) to at(a + .13)
            val light =
                ramp(age, .0, .8) * (1 - ramp(age, 4.0, 13.0)) * (.55 - .12 * j) * (.6 + .4 * g)
            val floor = aboveFloor(Vector3f(p).add(q).div(2f))
            if (light * floor < .06) return null
            return ray(
                p,
                q,
                .09 + .22 * r * g,
                mixColor(0xE0EEFF, 0x9070E8, ramp(age, .5, 9.0)),
                light * floor * f.on,
                7.0,
            )
          }
        }
    // 弾けた瞬間の光条
    val rays =
        List(130) { i ->
          val a = i * 2.399963
          val g = random.nextDouble()
          fun(f: Frame): Swarm.Pose? {
            val age = f.s - NOVA
            if (age < -.1 || age > 5) return null
            val v = f.see(Vector3d(1.0, .0, .0))
            val ahead = Vector3f(v.at).normalize()
            val x = Vector3f(0f, 1f, 0f).cross(ahead).normalize()
            val y = Vector3f(ahead).cross(x)
            fun at(b: Double) =
                Vector3f(ahead)
                    .mul(cos(b).toFloat())
                    .add(Vector3f(x).mul((sin(b) * cos(a)).toFloat()))
                    .add(Vector3f(y).mul((sin(b) * sin(a)).toFloat()))
                    .mul(28.8f)
            val from = .03 + .25 * g
            val to = from + (.2 + .7 * g) * ramp(age, -.1, 1.6)
            val light = ramp(age, -.1, .7) * (1 - ramp(age, 1.2, 4.8)) * (.42 - .22 * g)
            val p = at(from)
            val q = at(to)
            val floor = aboveFloor(Vector3f(p).add(q).div(2f))
            if (light * floor < .06) return null
            return ray(p, q, .10 + .34 * g, mixColor(0xDCE9FF, 0x5C7CE8, g), light * floor, 16.0)
          }
        }
    return jets + rings + rays
  }
}
