package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector2d
import org.joml.Vector3d
import org.joml.Vector3f

/** 空に浮かぶものの置き方。見る人から見た [right] と [up] の面に、半径 [size] で広げる。 */
internal class Place(val center: Vector3d, val size: Double, toRight: Vector3d? = null) {
  val ahead: Vector3d = Vector3d(center).normalize()
  val right: Vector3d =
      (toRight ?: Vector3d(ahead).cross(.0, 1.0, .0)).let {
        Vector3d(it).sub(Vector3d(ahead).mul(it.dot(ahead))).normalize()
      }
  val up: Vector3d = Vector3d(right).cross(ahead)

  /** 面の上の向き。 */
  fun way(x: Double, y: Double): Vector3d = Vector3d(right).mul(x).add(Vector3d(up).mul(y))

  /** 面の上の点。[lift] だけ見る人へ近づける。 */
  fun at(x: Double, y: Double, lift: Double = .0): Vector3d =
      way(x, y).mul(size).add(center).sub(Vector3d(ahead).mul(lift))

  /** 面に沿わせた、両端の細い光。 */
  fun needle(
      at: Vector3d,
      along: Vector3d,
      length: Double,
      width: Double,
      argb: Int,
  ) =
      Swarm.Pose(
          Cut.needle(length, width).at(Vector3f(at), Sky.facing(Vector3f(ahead), Vector3f(along))),
          argb,
      )

  /** 面に沿わせた、にじんだ楕円の1枚。 */
  fun oval(
      at: Vector3d,
      along: Vector3d,
      length: Double,
      width: Double,
      turn: Double,
      argb: Int,
  ) =
      Swarm.Pose(
          Cut.ellipse(length, width, turn)
              .at(Vector3f(at), Sky.facing(Vector3f(ahead), Vector3f(along))),
          argb,
      )
}

/** 同じ時刻の板で使い回す計算。 */
internal class Shared<T>(private val make: (Double) -> T) {
  @Volatile private var last: Pair<Double, T>? = null

  operator fun invoke(s: Double): T =
      (last?.takeIf { it.first == s } ?: (s to make(s)).also { last = it }).second
}

/** なめらかな乱れ（-1〜1）。同じ所はいつも同じ値になる。 */
internal class Noise(seed: Int) {
  private val values = Random(seed).let { rng -> DoubleArray(4096) { rng.nextDouble(-1.0, 1.0) } }

  private fun corner(x: Int, y: Int, z: Int) =
      values[(x * 73_856_093 xor y * 19_349_663 xor z * 83_492_791) and 4095]

  operator fun invoke(x: Double, y: Double, z: Double = .0): Double {
    val (i, j, k) = Triple(floor(x).toInt(), floor(y).toInt(), floor(z).toInt())
    fun soft(v: Double) = v * v * (3 - 2 * v)
    val (u, v, w) = Triple(soft(x - i), soft(y - j), soft(z - k))
    fun mix(a: Double, b: Double, f: Double) = a + (b - a) * f
    fun layer(c: Int) =
        mix(
            mix(corner(i, j, c), corner(i + 1, j, c), u),
            mix(corner(i, j + 1, c), corner(i + 1, j + 1, c), u),
            v,
        )
    return mix(layer(k), layer(k + 1), w)
  }

  /** 大きな乱れに、細かい乱れを重ねる。 */
  fun rough(x: Double, y: Double, z: Double, octaves: Int): Double {
    var (sum, size, scale) = Triple(.0, .5, 1.0)
    repeat(octaves) {
      sum += size * this(x * scale + 7 * it, y * scale - 3 * it, z * scale + 5 * it)
      size *= .55
      scale *= 2.1
    }
    return sum
  }
}

/**
 * [pick] で散らした点を [count] 個。いくつか引いた中から、ほかの点といちばん離れたものを選ぶ。
 *
 * 並びは不揃いのまま、穴や固まりができない。面の下地に使う。
 */
internal fun spread(count: Int, pick: () -> Vector3d): List<Vector3d> {
  val chosen = ArrayList<Vector3d>(count)
  repeat(count) {
    chosen += List(9) { pick() }.maxBy { p -> chosen.minOfOrNull { it.distanceSquared(p) } ?: .0 }
  }
  return chosen
}

/** 色を保ったまま薄くすると奥の板が割れて見えるので、面は濃さを変えず、色を空の黒まで落として消す。 */
internal const val UNSEEN = .012

/**
 * 球や岩の面。不透明な下地、淡く重ねた面、輪郭に沿わせた光の順に、手前へ重ねる。
 *
 * 板は見る人から見た面に貼りついたまま動かず、模様のほうが色として流れる。
 *
 * [outline] は、向き（ラジアン）ごとの輪郭までの長さ。円なら1。
 */
internal class Sphere(
    private val rng: Random,
    private val beds: Int,
    private val soft: Int,
    private val rims: Int,
    private val outline: (Double) -> Double = { 1.0 },
) {
  /** 面の点の色。x は右、y は上、z は手前（輪郭で0）。塗らなければ null。 */
  fun interface Paint {
    fun at(s: Double, x: Double, y: Double, z: Double, grain: Double): Int?
  }

  private fun edge(x: Double, y: Double) = hypot(x, y) / outline(atan2(y, x))

  private fun anywhere(): Vector3d {
    val a = rng.nextDouble(2 * PI)
    return Vector3d(cos(a), sin(a), .0).mul(.965 * sqrt(rng.nextDouble()))
  }

  /** 1つめは奥のものを隠す下地で、2つめはその上の面と輪郭。 */
  fun parts(place: (Double) -> Place?, paint: Paint): Pair<List<Swarm.Part>, List<Swarm.Part>> {
    val spots = spread(beds, ::anywhere) + spread(soft, ::anywhere)
    val skin = spots.mapIndexed { i, q -> skin(q, i < beds, place, paint) }
    return skin.take(beds) to skin.drop(beds) + List(rims) { rim(it, place, paint) }
  }

  private fun skin(
      q: Vector3d,
      bed: Boolean,
      place: (Double) -> Place?,
      paint: Paint,
  ): Swarm.Part {
    val reach = outline(atan2(q.y, q.x))
    val d = q.length()
    val z = sqrt(1 - d * d)
    val (x, y) = q.x * reach to q.y * reach
    val turn = rng.nextDouble(PI)
    // 輪郭の近くほど、輪郭に沿って寝かせた細い板にする
    val lean = atan2(q.x, -q.y)
    val share = min(2.6, sqrt(260.0 / if (bed) beds else soft))
    var length = share * if (bed) rng.nextDouble(.40, .54) else rng.nextDouble(.19, .35)
    var width = length * rng.nextDouble(.72, 1.0)
    val room = 1.0 - d
    if (width > 1.9 * room) width = max(.05, 1.9 * room)
    fun out(): Boolean =
        (0..7).any { k ->
          val t = k * PI / 4
          val (u, v) = length / 2 * cos(t) to width / 2 * sin(t)
          edge(x + u * cos(lean) - v * sin(lean), y + u * sin(lean) + v * cos(lean)) > .985
        }
    while (length > .04 && out()) {
      length *= .92
      width = min(width, length)
    }
    val (grain, lift) = rng.nextDouble() to (if (bed) .0 else .30) + rng.nextDouble(.0, .16)
    val alpha = if (bed) rng.nextDouble(.62, .78) else rng.nextDouble(.17, .31)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val p = place(s) ?: return@Part null
      val color = paint.at(s, q.x, q.y, z, grain) ?: return@Part null
      // 暗い所では、下地と同じ黒を重ねない
      if (!bed && faint(color)) return@Part null
      p.oval(
          p.at(x, y, lift * p.size / 4),
          p.way(cos(lean), sin(lean)),
          length * p.size,
          width * p.size,
          turn,
          Swarm.argb(color, alpha),
      )
    }
  }

  private fun rim(i: Int, place: (Double) -> Place?, paint: Paint): Swarm.Part {
    val outer = i % 2 == 0
    val at = if (outer) rng.nextDouble(.962, .986) else rng.nextDouble(.84, .955)
    val width = if (outer) rng.nextDouble(.022, .036) else min(.15, 1.8 * (1 - at))
    val angle = 2 * PI * (i + rng.nextDouble(-1.0, 1.0)) / rims
    val reach = min(rng.nextDouble(.12, .22), .95 * sqrt(1 - at * at))
    fun point(a: Double) = Vector2d(cos(a), sin(a)).mul(at * outline(a))
    val (a, b) = point(angle - reach) to point(angle + reach)
    val (x, y) = (a.x + b.x) / 2 to (a.y + b.y) / 2
    val along = Vector2d(b).sub(a)
    val (grain, lift) = rng.nextDouble() to (if (outer) .50 else .40) + rng.nextDouble(.0, .08)
    val z = sqrt(1 - at * at)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val p = place(s) ?: return@Part null
      val color = paint.at(s, at * cos(angle), at * sin(angle), z, grain) ?: return@Part null
      p.needle(
          p.at(x, y, lift * p.size / 4),
          p.way(along.x, along.y),
          along.length() * p.size * 1.15,
          width * p.size,
          Swarm.argb(color, if (outer) .62 else .50),
      )
    }
  }

  companion object {
    fun faint(color: Int) =
        max(color shr 16 and 255, max(color shr 8 and 255, color and 255)) < 255 * UNSEEN * 2
  }
}

/** [second] の板を、[at] 秒から [first] の板に引き継がせる。前後で、補間が前の姿とつながらないだけの間を空ける。 */
internal fun relay(
    first: List<Swarm.Part>,
    second: List<Swarm.Part>,
    at: Double,
): List<Swarm.Part> =
    List(max(first.size, second.size)) { i ->
      val (a, b) = first.getOrNull(i) to second.getOrNull(i)
      Swarm.Part { scene ->
        val s = scene.t * 60
        if (s < at - .5) a?.pose(scene) else if (s > at + .5) b?.pose(scene) else null
      }
    }

/** 角のない、明るい円。奥に四角を回して重ね、縁を輪郭に沿わせた光でそろえる。 */
internal fun disc(
    rng: Random,
    place: (Double) -> Place?,
    color: (Double) -> Int,
): List<Swarm.Part> {
  val core =
      List(12) {
        val turn = (it + rng.nextDouble()) * PI / 24
        Swarm.Part { scene ->
          val s = scene.t * 60
          place(s)?.let { p ->
            val wide = 1.90 * p.size
            p.oval(p.at(.0, .0), p.right, wide, wide, turn, Swarm.argb(color(s), .8))
          }
        }
      }
  return core + Sphere(rng, 0, 0, 44).parts(place) { s, _, _, _, _ -> color(s) }.second
}
