package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 球状星団。[center]（太陽から、光年）のまわりに [count] 個の明るい星を立体に置く。
 *
 * 星の散らばりはプラマー分布、明るさは赤色巨星が多数を占める年老いた星団に合わせて乱数で決める。種は固定なので、いつも同じ星団になる。1つ1つは実在の星ではない。
 */
class Cluster(val center: Vector3f, private val count: Int) {
  /** 星1つ。[offset] は星団の中心から（光年）、[magnitude] は絶対等級。 */
  class Member(val offset: Vector3d, val magnitude: Double, val color: Int)

  val members: List<Member> by lazy {
    val random = Random(SEED)
    List(count) {
      val offset = Vector3d(direction(random)).mul(radius(random))
      when {
        // 青白い水平分枝の星
        random.nextDouble() < .2 ->
            Member(offset, random.nextDouble(.0, 1.6), if (random.nextBoolean()) ICE else BLUE)
        // 青色はぐれ星
        random.nextDouble() < .05 -> Member(offset, random.nextDouble(.8, 2.4), BLUE)
        else -> {
          val magnitude = max(-2.6, 2.4 + log10(1 - random.nextDouble()) / .31)
          Member(offset, magnitude, giant(magnitude))
        }
      }
    }
  }

  private fun direction(random: Random): Vector3f {
    val z = random.nextDouble(-1.0, 1.0)
    val turn = random.nextDouble(2 * PI)
    val r = sqrt(1 - z * z)
    return Vector3f((r * cos(turn)).toFloat(), (r * sin(turn)).toFloat(), z.toFloat())
  }

  /** プラマー分布の、中心からの距離。 */
  private fun radius(random: Random): Double {
    while (true) {
      val r = CORE / sqrt(random.nextDouble(1e-6, 1.0).pow(-2 / 3.0) - 1)
      if (r < EDGE) return r
    }
  }

  /** 星ごとに組にした板。 */
  fun parts(): List<List<Swarm.Part>> {
    val halos = (0 until HALOS).map { k -> Swarm.Part { halo(it, k) } }
    // 大きく見える星は、重ねる板で角を落とし、にじみと細い光条を足す
    return listOf(halos) +
        members
            .sortedBy { it.magnitude }
            .mapIndexed { k, m ->
              val layers = if (k < SPARKLING) 8 else if (k < ROUND) 3 else 1
              val largest = if (layers > 1) Float.MAX_VALUE else PLAIN
              List(layers) { layer -> Swarm.Part { star(it, m, layer, largest) } }
            }
  }

  /** 星1つを作る板の [layer] 枚目。[largest] は、これより大きくしない一辺。 */
  private fun star(scene: Show.Scene, m: Member, layer: Int, largest: Float): Swarm.Pose? {
    val from = scene.position
    val to = Vector3d(center).add(m.offset).sub(from)
    val away = to.length()
    if (away > FAR) return null
    val p = scene.rotation.transform(to.div(max(away, 1e-6)).get(Vector3f()))
    if (Projector.isBelowFloor(p.y * RADIUS, 1f)) return null
    val magnitude = m.magnitude + 5 * log10(max(away, .05) / TEN_PARSECS)
    // 遠くから近づく間は、粒の集まりだと分かるように暗い星も見せる
    val far = 3 * Show.clamp(log10(max(1.0, away / 90)))
    val alpha = Show.clamp((scene.limitingMagnitude + far - magnitude) / 1.2)
    val side = min(largest, Math.toRadians(size(magnitude)).toFloat() * RADIUS)
    val light = (1.05 - .1 * (magnitude - far)).coerceIn(.45, 1.0)
    fun pose(depth: Float, w: Float, h: Float, turn: Float, rgb: Int, alpha: Double): Swarm.Pose {
      val facing = Sky.facing(p, LEVEL).rotateZ(turn)
      val at = Vector3f(p).mul(RADIUS + depth)
      return Swarm.Pose(Projector.plateAt(at, facing, w, h), Swarm.argb(rgb, alpha))
    }
    val eighth = (PI / 4).toFloat()
    // 光条とにじみは、明るく見えている間だけ
    val glare = alpha * Show.clamp((-1.2 - magnitude) / 2)
    // 明るい星ほど芯を白く、まわりのにじみに色を残す
    val white = .4 * Show.clamp((.5 - magnitude) / 4)
    val core = Projector.dim(mix(m.color, 0xFFFFFF, white), light)
    return when (layer) {
      0 ->
          if (side < PLAIN) pose(0f, side, side, 0f, core, alpha)
          else pose(0f, side * .86f, side * .86f, 0f, core, alpha)
      // 小さく見える間は1枚で足りる。大きければ、飛び出す角を半透明にして丸く見せる
      1 ->
          if (side < PLAIN) null else pose(.02f, side * .88f, side * .88f, eighth, core, .8 * alpha)
      // ふちをぼかして、板の角を目立たなくする
      2 ->
          if (side < PLAIN) null
          else pose(.05f, side * 1.25f, side * 1.25f, eighth / 2, m.color, .3 * alpha)
      // 30度ずつ回した3枚を重ねて、丸くにじませる
      3,
      4,
      5 ->
          pose(.02f * layer, side * 2.3f, side * 2.3f, eighth * layer * 2 / 3, m.color, .08 * glare)
      else -> {
        val cut = Cut.needle(side * 7.0, side * .3)
        val facing = Sky.facing(p, LEVEL).rotateZ(if (layer == 6) 0f else 2 * eighth)
        Swarm.Pose(
            cut.at(Vector3f(p).mul(RADIUS + .03f), facing),
            Swarm.argb(mix(m.color, 0xFFFFFF, .4), .55 * glare),
        )
      }
    }
  }

  /** 遠くから見た、星に分かれる前の光の塊。回した四角を重ねて丸くにじませる。 */
  private fun halo(scene: Show.Scene, k: Int): Swarm.Pose? {
    val to = Vector3d(center).sub(scene.position)
    val away = to.length()
    if (away < 60) return null
    val p = scene.rotation.transform(to.div(away).get(Vector3f()))
    if (Projector.isBelowFloor(p.y * RADIUS, 2f)) return null
    val ring = k / TURNS
    val reach = listOf(.45, 1.0, 1.9)[ring]
    // 肉眼では点に近いので、離れている間は見つけられる大きさにする
    val angle = max(Math.toDegrees(asin((CORE * reach / away).coerceAtMost(1.0))), .42 * reach)
    val total = TOTAL + 5 * log10(away / TEN_PARSECS)
    val seen = Show.clamp((8.5 - total) / 7)
    // 近づいて星に分かれたら消える
    val whole = Show.clamp((away - 60) / 240)
    val side = (Math.toRadians(2 * angle) * RADIUS).toFloat()
    val facing = Sky.facing(p, LEVEL).rotateZ((PI / 2 * (k % TURNS) / TURNS).toFloat())
    val at = Vector3f(p).mul(RADIUS + .1f + .03f * k)
    val alpha = seen * whole * listOf(.30, .17, .10)[ring]
    val gate = Show.clamp((scene.limitingMagnitude - 3) / 2)
    return Swarm.Pose(Projector.plateAt(at, facing, side, side), Swarm.argb(WARM, alpha * gate))
  }

  companion object {
    private const val SEED = 13
    private const val RADIUS = Projector.STAR

    /** プラマー分布の広がりと、星を置く範囲（光年）。M13 の、光の半分が収まる半径に合わせる。 */
    private const val CORE = 10.9
    private const val EDGE = 72.0

    /** これより遠い間は、星に分けて描かない（光年）。 */
    private const val FAR = 3000.0
    private const val TEN_PARSECS = 32.616

    /** 星団全体の絶対等級。 */
    private const val TOTAL = -8.6
    private const val ROUND = 1200
    private const val SPARKLING = 90

    /** 一辺がこれより小さければ、四角い板1枚でも点に見える。 */
    private const val PLAIN = .14f
    private const val TURNS = 3
    private const val HALOS = 3 * TURNS

    private const val ICE = 0xDDE9FF
    private const val BLUE = 0x9DC2FF
    private const val WARM = 0xFFE2B8
    private val LEVEL = Vector3f(0f, 1f, 0f)

    /** 見かけの等級から、板の一辺（度）。暗い星は点に、明るい星ほど大きく。 */
    fun size(magnitude: Double) =
        (.17 + .05 * (2.2 - magnitude).coerceAtLeast(0.0).pow(1.45)).coerceIn(.17, 1.5)

    /** 赤色巨星の色。明るいものほど赤い。 */
    private fun giant(magnitude: Double) =
        mix(0xFFEAC4, 0xFF9E4E, Show.clamp((2.4 - magnitude) / 5))

    private fun mix(a: Int, b: Int, k: Double): Int {
      fun part(shift: Int): Int {
        val (from, to) = (a shr shift and 255) to (b shr shift and 255)
        return (from + (to - from) * k).toInt() shl shift
      }
      return part(16) or part(8) or part(0)
    }
  }
}
