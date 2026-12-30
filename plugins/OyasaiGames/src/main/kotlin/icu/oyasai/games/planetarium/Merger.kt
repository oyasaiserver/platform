package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random
import org.joml.Vector3d

/**
 * 天の川銀河とアンドロメダ銀河の衝突。長さは天の川の円盤の半径、重力定数と天の川の質量を1とする。
 *
 * 中心どうしの重力で2つの銀河を動かし、その引力の中で星を1つずつ動かす（星どうしの引力は無視する）。潮汐の尾は、この計算から出てくる。
 * 位置や速さは観測値に合わせたものではなく、見えやすい配置を選んだ一例。
 */
internal class Merger(private val stars: Int, private val clouds: Int) {
  /** 銀河の円盤の中の1点。[arm] は腕の上にいるほど1に近い。 */
  class Seed(val andromeda: Boolean, val radius: Double, val turn: Double, val arm: Double)

  private class Galaxy(val mass: Double, val size: Double, val lean: Double, val swing: Double) {
    val at = Vector3d()
    val v = Vector3d()

    /** 円盤の上の点を、傾けた向きへ移す。 */
    fun place(r: Double, a: Double, h: Double) =
        Vector3d(r * cos(a), r * sin(a), h).rotateX(lean).rotateZ(swing)

    /** 半径 [r] を回る速さ。 */
    fun speed(r: Double) = r * sqrt(mass) / (r * r + SOFT * SOFT).pow(.75)
  }

  val seeds: List<Seed>
  private val tracks: FloatArray
  private val hearts = FloatArray(FRAMES * 6)
  private val count: Int
  private val flows = FloatArray(FLOWS * clouds * 5)

  init {
    val random = Random(4_500)
    val made = ArrayList<Seed>()
    repeat(stars) { made += seed(random, it % 9 < 5, .24) }
    // 雲は、同じ半径の少し離れた2点で追う。その2点の間隔が、引き伸ばされた長さになる
    repeat(clouds) {
      val s = seed(random, it % 9 < 5, .22)
      made += s
      made += Seed(s.andromeda, s.radius, s.turn + GRIP, s.arm)
    }
    seeds = made
    count = made.size
    tracks = FloatArray(FRAMES * count * 3)
    run(random)
    flow()
  }

  private fun seed(random: Random, andromeda: Boolean, spread: Double): Seed {
    val r = .10 + .92 * random.nextDouble().pow(.62)
    val loose = random.nextDouble() < .33
    val off = (random.nextDouble() + random.nextDouble() - 1) * spread * 2.4
    val arm =
        random.nextInt(2) * PI + ln(r / .1) / tan(Math.toRadians(if (andromeda) 15.0 else 18.0))
    return if (loose) Seed(andromeda, r, random.nextDouble(2 * PI), .0)
    else Seed(andromeda, r, arm + off, exp(-off * off / (spread * spread)))
  }

  private fun run(random: Random) {
    val milky = Galaxy(1.0, 1.0, .42, .3)
    val other = Galaxy(1.25, 1.18, -.55, 2.2)
    // 最接近の位置と速さから過去へさかのぼり、出発点を決める
    val both = listOf(milky, other)
    val total = milky.mass + other.mass
    fun set(rx: Double, ry: Double, vx: Double, vy: Double) {
      milky.at.set(-rx * other.mass / total, -ry * other.mass / total, .0)
      other.at.set(rx * milky.mass / total, ry * milky.mass / total, .0)
      milky.v.set(-vx * other.mass / total, -vy * other.mass / total, .0)
      other.v.set(vx * milky.mass / total, vy * milky.mass / total, .0)
    }
    fun pull(): Vector3d {
      val d = Vector3d(other.at).sub(milky.at)
      return d.mul(1 / (d.lengthSquared() + SOFT * SOFT * 2).pow(1.5))
    }
    fun drift(dt: Double, drag: Double) {
      val f = pull()
      milky.v.add(Vector3d(f).mul(other.mass * dt))
      other.v.sub(Vector3d(f).mul(milky.mass * dt))
      if (drag > 0) {
        // ダークマターの海をかき分ける摩擦。近いほど強く効き、やがてひとつに落ち着く
        val gap = other.at.distance(milky.at)
        val k = min(1.0, drag * dt / (1 + (gap / .9).pow(3)))
        val rel = Vector3d(other.v).sub(milky.v).mul(k)
        milky.v.add(Vector3d(rel).mul(other.mass / total))
        other.v.sub(Vector3d(rel).mul(milky.mass / total))
      }
      both.forEach { it.at.add(Vector3d(it.v).mul(dt)) }
    }
    val fast = sqrt(2 * total / CLOSEST) * .93
    set(.0, -CLOSEST, fast, .0)
    val dt = STEP
    repeat((-START / dt).toInt()) { drift(-dt, .0) }

    val at = Array(count) { Vector3d() }
    val v = Array(count) { Vector3d() }
    val height = DoubleArray(count) { random.nextDouble(-.02, .02) }
    val every = (FRAME / dt).toInt()
    var step = 0
    val release = ((RELEASE - START) / dt).toInt()
    for (frame in 0 until FRAMES) {
      both.forEachIndexed { g, it ->
        val k = frame * 6 + g * 3
        hearts[k] = it.at.x.toFloat()
        hearts[k + 1] = it.at.y.toFloat()
        hearts[k + 2] = it.at.z.toFloat()
      }
      if (step <= release) {
        // 出会う前の渦は、形を保ったまま回す
        val now = START + step * dt
        for ((i, s) in seeds.withIndex()) {
          val g = if (s.andromeda) other else milky
          val a = s.turn - PATTERN * (now - RELEASE)
          at[i].set(g.place(s.radius * g.size, -a, height[i])).add(g.at)
          val speed = g.speed(s.radius * g.size)
          v[i].set(g.place(speed * 1.0, -a + PI / 2, .0)).add(g.v)
        }
      }
      for (i in 0 until count) {
        val k = (frame * count + i) * 3
        tracks[k] = at[i].x.toFloat()
        tracks[k + 1] = at[i].y.toFloat()
        tracks[k + 2] = at[i].z.toFloat()
      }
      repeat(every) {
        if (step >= release) {
          for (i in 0 until count) {
            var (x, y, z) = Triple(.0, .0, .0)
            for (g in both) {
              val (dx, dy, dz) = Triple(g.at.x - at[i].x, g.at.y - at[i].y, g.at.z - at[i].z)
              val near = dx * dx + dy * dy + dz * dz + SOFT * SOFT
              val f = g.mass / (near * sqrt(near))
              x += dx * f
              y += dy * f
              z += dz * f
            }
            v[i].add(x * dt, y * dt, z * dt)
            at[i].add(v[i].x * dt, v[i].y * dt, v[i].z * dt)
          }
        }
        // 2度目に出会うころには、暗黒物質の衣どうしが混ざり合い、強く効く
        drift(dt, DRAG + (LATE_DRAG - DRAG) * ramp(START + step * dt, 3.5, 4.5))
        step++
      }
    }
  }

  private fun blend(from: FloatArray, stride: Int, i: Int, t: Double, to: Vector3d): Vector3d {
    val x = ((t - START) / FRAME).coerceIn(.0, FRAMES - 1.001)
    val k = x.toInt()
    val u = x - k
    val (a, b) = (k * stride + i) * 3 to ((k + 1) * stride + i) * 3
    return to.set(
        from[a] + (from[b] - from[a]) * u,
        from[a + 1] + (from[b + 1] - from[a + 1]) * u,
        from[a + 2] + (from[b + 2] - from[a + 2]) * u,
    )
  }

  /** [i] 番目の点の、時刻 [t] の位置。 */
  fun star(i: Int, t: Double, to: Vector3d = Vector3d()) = blend(tracks, count, i, t, to)

  /** 雲のまわりの様子。[crowd] は混みぐあい、[flow] は細長く連なっている度合い（どちらも0〜1）、[along] はその向き。 */
  class Stream(val crowd: Double, val flow: Double, val along: Vector3d)

  fun stream(i: Int, t: Double): Stream {
    val x = ((t - FLOW_START) / FLOW_STEP).coerceIn(.0, FLOWS - 1.001)
    val k = x.toInt()
    val u = x - k
    fun at(j: Int) =
        flows[(k * clouds + i) * 5 + j] * (1 - u) + flows[((k + 1) * clouds + i) * 5 + j] * u
    return Stream(at(0), at(1), Vector3d(at(2), at(3), at(4)))
  }

  /** 雲ごとに、近くの雲の散らばりがいちばん長い向きを求める。 */
  private fun flow() {
    val at = Array(clouds) { Vector3d() }
    val d = Vector3d()
    for (f in 0 until FLOWS) {
      val t = FLOW_START + f * FLOW_STEP
      for (i in 0 until clouds) star(stars + 2 * i, t, at[i])
      for (i in 0 until clouds) {
        var near = .0
        val m = DoubleArray(6)
        for (j in 0 until clouds) {
          at[j].sub(at[i], d)
          val far = d.lengthSquared() / (REACH * REACH)
          if (far > 1 || i == j) continue
          val w = 1 - far
          near += w
          m[0] += w * d.x * d.x
          m[1] += w * d.y * d.y
          m[2] += w * d.z * d.z
          m[3] += w * d.x * d.y
          m[4] += w * d.y * d.z
          m[5] += w * d.z * d.x
        }
        val k = (f * clouds + i) * 5
        // 前の時刻の向きから始めて、いちばん長い軸へ寄せる
        val axis =
            if (f == 0) Vector3d(1.0, .7, .3)
            else
                flows.let {
                  Vector3d(
                      it[k - clouds * 5 + 2].toDouble(),
                      it[k - clouds * 5 + 3].toDouble(),
                      it[k - clouds * 5 + 4].toDouble(),
                  )
                }
        axis.add(.01, .013, .007).normalize()
        var long = .0
        if (near > 0) {
          repeat(10) {
            val (x, y, z) = Triple(axis.x, axis.y, axis.z)
            axis.set(
                m[0] * x + m[3] * y + m[5] * z,
                m[3] * x + m[1] * y + m[4] * z,
                m[5] * x + m[4] * y + m[2] * z,
            )
            long = axis.length()
            if (long > 0) axis.div(long) else axis.set(x, y, z)
          }
        }
        val all = m[0] + m[1] + m[2]
        flows[k] = ramp(near, 1.6, 5.0).toFloat()
        flows[k + 1] = (if (all > 0) ramp(long / all, .55, .88) else .0).toFloat()
        flows[k + 2] = axis.x.toFloat()
        flows[k + 3] = axis.y.toFloat()
        flows[k + 4] = axis.z.toFloat()
      }
    }
  }

  /** 銀河の中心の位置。 */
  fun heart(andromeda: Boolean, t: Double) =
      blend(hearts, 2, if (andromeda) 1 else 0, t, Vector3d())

  /** 銀河の中心どうしの隔たり。 */
  fun gap(t: Double) = heart(true, t).distance(heart(false, t))

  companion object {
    /** 最接近を0とした、計算の始まりと終わり。 */
    const val START = -5.0
    const val END = 15.0
    private const val FRAME = .125
    private const val STEP = .0125
    private const val FRAMES = ((END - START) / FRAME).toInt() + 1

    /** ここから先は、星を1つずつ動かす。 */
    private const val RELEASE = -1.6
    private const val PATTERN = .55
    private const val SOFT = .22
    private const val CLOSEST = 1.05
    private const val DRAG = .35
    private const val LATE_DRAG = 1.2

    /** 雲のまわりを調べる範囲と、その間隔。 */
    private const val REACH = .32
    private const val FLOW_START = -2.0
    private const val FLOW_STEP = .25
    private const val FLOWS = 54

    /** 雲を追う2点の、最初の角度の差。 */
    private const val GRIP = .13
  }
}
