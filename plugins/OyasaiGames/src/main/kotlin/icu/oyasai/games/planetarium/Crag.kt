package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector3d

/** なめらかな3次元のむら。同じ [seed] なら、いつも同じ形になる。 */
internal class Mottle(seed: Int) {
  private val table = Random(seed).let { rng -> DoubleArray(SIZE) { rng.nextDouble(-1.0, 1.0) } }

  private fun lattice(x: Int, y: Int, z: Int): Double {
    var h = x * 374_761_393 + y * 668_265_263 + z * 1_274_126_177
    h = (h xor (h ushr 13)) * 1_103_515_245
    return table[(h xor (h ushr 16)) and SIZE - 1]
  }

  /** 点 ([x], [y], [z]) でのむら（-1〜1）。 */
  operator fun invoke(x: Double, y: Double, z: Double): Double {
    val (i, j, k) = Triple(floor(x).toInt(), floor(y).toInt(), floor(z).toInt())
    fun ease(u: Double) = u * u * (3 - 2 * u)
    val (u, v, w) = Triple(ease(x - i), ease(y - j), ease(z - k))
    fun mix(a: Double, b: Double, f: Double) = a + (b - a) * f
    fun side(c: Int) =
        mix(
            mix(lattice(i, j, c), lattice(i + 1, j, c), u),
            mix(lattice(i, j + 1, c), lattice(i + 1, j + 1, c), u),
            v,
        )
    return mix(side(k), side(k + 1), w)
  }

  /** 細かいむらを [octaves] 段重ねたもの。 */
  fun rough(p: Vector3d, scale: Double, octaves: Int): Double {
    var (sum, size, weight) = Triple(.0, scale, 1.0)
    repeat(octaves) {
      sum += weight * invoke(p.x * size + 7.3 * it, p.y * size - 3.1 * it, p.z * size + 1.7 * it)
      size *= 2.07
      weight *= .5
    }
    return sum
  }

  private companion object {
    const val SIZE = 4096
  }
}

/**
 * でこぼこした塊の表面を覆う面の1つ。[at] は中心からの位置、[u]・[v] は面に沿う2辺、[tint] は色のむら（0〜1）。
 *
 * [inner] は、表の面のすき間を奥で塞ぐ下地。
 */
internal class Facet(
    val at: Vector3d,
    val normal: Vector3d,
    val u: Vector3d,
    val v: Vector3d,
    val tint: Double,
    val inner: Boolean,
)

/**
 * 表面を [count] 枚の面で覆った塊。[radius] は、向きごとの中心からの遠さ（およそ1）。
 *
 * 面は表面に沿って傾く。面の多い塊では、4枚に1枚をひと回り内側の下地にして、回ってもすき間から向こうが見えないようにする。 面の少ない塊の下地は、大きな板になってはみ出すので敷かない。
 */
internal fun crag(
    rng: Random,
    count: Int,
    cover: Double = 1.0,
    radius: (Vector3d) -> Double,
): List<Facet> {
  val under = if (count < 100) 0 else count / 4
  return shell(rng, under, .95, true) { .88 * radius(it) } +
      shell(rng, count - under, cover, false, radius)
}

private fun shell(
    rng: Random,
    count: Int,
    cover: Double,
    inner: Boolean,
    radius: (Vector3d) -> Double,
): List<Facet> {
  // 候補の中から離れた向きを選び、そろった並びにしない
  val chosen = ArrayList<Vector3d>(count)
  repeat(count) {
    chosen +=
        List(10) {
              val z = rng.nextDouble(-1.0, 1.0)
              val a = rng.nextDouble(2 * PI)
              Vector3d(cos(a) * sqrt(1 - z * z), sin(a) * sqrt(1 - z * z), z)
            }
            .maxBy { p -> chosen.minOfOrNull { it.distanceSquared(p) } ?: .0 }
  }
  val side = cover * 1.75 * sqrt(4 * PI / count)
  return chosen.map { d ->
    val pole = if (kotlin.math.abs(d.z) < .9) Vector3d(.0, .0, 1.0) else Vector3d(1.0, .0, .0)
    val x = Vector3d(pole).cross(d).normalize()
    val y = Vector3d(d).cross(x)
    fun surface(q: Vector3d) = q.normalize().let { Vector3d(it).mul(radius(it)) }
    // 面より細かい凹凸は均して、1枚だけが浮き上がらないようにする
    val step = .7 * side
    fun near(ax: Double, ay: Double) =
        surface(Vector3d(d).add(Vector3d(x).mul(ax * step)).add(Vector3d(y).mul(ay * step)))
    val along = near(1.0, .0).sub(near(-1.0, .0))
    val across = near(.0, 1.0).sub(near(.0, -1.0))
    val normal = Vector3d(along).cross(across).normalize()
    val turn = rng.nextDouble(2 * PI)
    val u = Vector3d(along).normalize()
    val v = Vector3d(normal).cross(u)
    val long = side * rng.nextDouble(.95, 1.3)
    val short = side * rng.nextDouble(.8, 1.05)
    // 直角にそろえず、割れた氷のように傾ける
    val skew = rng.nextDouble(-.45, .45)
    Facet(
        surface(Vector3d(d)),
        normal,
        Vector3d(u).mul(cos(turn)).add(Vector3d(v).mul(sin(turn))).mul(long),
        Vector3d(u)
            .mul(skew * cos(turn) - sin(turn))
            .add(Vector3d(v).mul(skew * sin(turn) + cos(turn)))
            .mul(short),
        if (inner) .3 else rng.nextDouble(),
        inner,
    )
  }
}
