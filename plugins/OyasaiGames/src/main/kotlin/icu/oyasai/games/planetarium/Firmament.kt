package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random
import org.bukkit.util.Transformation
import org.joml.Vector3d
import org.joml.Vector3f

/** 空いっぱいを覆う面と、滑らかなむら。昼の青空・閃光・塵の闇に使う。 */
internal object Firmament {
  /** 面の下の端の高さ（度）。透ける板は床も突き抜けて見えるので、地平線のすぐ下で止める。 */
  private const val LOW = -.6

  /**
   * 隙間のない天井。不透明な板を敷き詰めた上に、向きを散らした半透明の楕円を [washes] 回重ね、隣との色の段差を目立たなくする。
   *
   * 板は動かさず、[paint] が向きごとの色だけを決める。出さないなら null。濃さを変えないので、明るくなる間も消える間もひび割れない。
   *
   * [cell] は板1枚の大きさ（度）、[far] は客席の中央からの遠さ。
   */
  fun <T> dome(
      rng: Random,
      far: Double,
      cell: Double,
      washes: Int,
      paint: (T, Vector3d) -> Int?,
  ): List<(T) -> Swarm.Pose?> {
    val parts = ArrayList<(T) -> Swarm.Pose?>()
    fun add(at: Vector3d, pose: Transformation, alpha: Int) {
      parts += { t -> paint(t, at)?.let { Swarm.Pose(pose, alpha shl 24 or (it and 0xFFFFFF)) } }
    }
    val rings = ceil((90 - LOW) / cell).toInt()
    val step = (90 - LOW) / rings
    for (k in 0 until rings) {
      val (low, high) = LOW + step * k to LOW + step * (k + 1)
      val around = max(6, ceil(360 * cos(Math.toRadians(low)) / cell).toInt())
      for (i in 0 until around) {
        val azimuth = 360 * (i + .37 * k) / around
        val at = toward(azimuth, (low + high) / 2)
        val across =
            toward(azimuth + 90, .0).mul(2.1 * tan(PI / around) * cos(Math.toRadians(max(.0, low))))
        val rise = toward(azimuth, high).sub(toward(azimuth, low)).mul(1.05)
        add(at, checkNotNull(tile(at, across, rise, far - .01 * ((i + k) % 5), 0, 1.0)).at, 255)
        repeat(washes) { layer ->
          val spot =
              toward(
                  azimuth + 360 * rng.nextDouble(-.6, .6) / around,
                  ((low + high) / 2 + step * rng.nextDouble(-.6, .6)).coerceIn(.95 * cell, 89.0),
              )
          val wide = Math.toRadians(cell) * rng.nextDouble(1.7, 2.3)
          val slim = wide * rng.nextDouble(.7, .95)
          val depth = far - .3 - .2 * layer - rng.nextDouble(.15)
          val pose = puff(spot, toward(rng.nextDouble(360.0), .0), wide, slim, .0, depth, 0, 1.0)
          add(spot, checkNotNull(pose).at, 96)
        }
      }
    }
    return parts
  }

  /** 方位と高さ（度）の向き。 */
  fun toward(azimuth: Double, altitude: Double) = Vector3d(Sky.horizontal(azimuth, altitude))

  /** 向き [from] から [to] へ、大円に沿って角度 [angle]（ラジアン）進んだ向き。[aside] は、その道から横へそれる角度。 */
  fun along(from: Vector3d, to: Vector3d, angle: Double, aside: Double = .0): Vector3d {
    val ahead = Vector3d(to).sub(Vector3d(from).mul(to.dot(from))).normalize()
    val side = Vector3d(from).cross(ahead)
    return Vector3d(from)
        .mul(cos(angle))
        .add(ahead.mul(kotlin.math.sin(angle)))
        .mul(cos(aside))
        .add(side.mul(kotlin.math.sin(aside)))
  }

  /** 格子の点ごとに決めた乱数を滑らかにつないだ、0〜1のむら。同じ場所ではいつも同じ値になる。 */
  fun grain(x: Double, y: Double, z: Double): Double {
    val (i, j, k) = Triple(floor(x).toInt(), floor(y).toInt(), floor(z).toInt())
    fun ease(u: Double) = u * u * (3 - 2 * u)
    val (u, v, w) = Triple(ease(x - i), ease(y - j), ease(z - k))
    fun mix(a: Double, b: Double, f: Double) = a + (b - a) * f
    fun row(b: Int, c: Int) = mix(lattice(i, j + b, k + c), lattice(i + 1, j + b, k + c), u)
    return mix(mix(row(0, 0), row(1, 0), v), mix(row(0, 1), row(1, 1), v), w)
  }

  /** 大きなむらに、細かいむらを重ねたもの。 */
  fun cloud(x: Double, y: Double, z: Double) =
      .62 * grain(x, y, z) +
          .27 * grain(2.1 * x + 7, 2.1 * y, 2.1 * z) +
          .11 * grain(4.3 * x, 4.3 * y + 3, 4.3 * z)

  private fun lattice(i: Int, j: Int, k: Int): Double {
    var h = i * 374_761_393 + j * 668_265_263 + k * 1_274_126_177
    h = (h xor (h ushr 13)) * 1_103_515_245
    return ((h xor (h ushr 16)) and 0xFFFF) / 65_535.0
  }
}

/** にじんだ楕円の1枚。大きさは見かけの角度（ラジアン）。薄くなりすぎる光は出さない。 */
internal fun puff(
    at: Vector3d,
    along: Vector3d,
    length: Double,
    width: Double,
    turn: Double,
    far: Double,
    color: Int,
    alpha: Double,
): Swarm.Pose? {
  if (alpha < THIN) return null
  val p = Vector3f(at).normalize(far.toFloat())
  return glow(p, Vector3f(along), length * far, width * far, turn, color, alpha)
}

/** 平均0・だいたい -1〜1 に収まる、真ん中に寄った乱数。 */
internal fun Random.middling() = (nextDouble() + nextDouble() + nextDouble() - 1.5) / 1.5

/** 向きの決まらない、長さ1の乱数。 */
internal fun Random.anyway(): Vector3d {
  val (y, a) = nextDouble(-1.0, 1.0) to nextDouble(2 * PI)
  val k = sqrt(1 - y * y)
  return Vector3d(k * cos(a), y, k * kotlin.math.sin(a))
}
