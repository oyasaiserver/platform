package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector3f

/** 板1枚の、ひとつの場面での役。[from]〜[to] 秒の間だけ [pose] を尋ねる。 */
internal class Role(
    val from: Double,
    val to: Double,
    val pose: (Double) -> Swarm.Pose?,
)

/**
 * 場面ごとの役を、同じ板へ順に割り当てる。[acts] は時刻の順に並べ、前の場面が終わってから次を始める。
 *
 * 役の間に [REST] 秒より長く何も出さないので、前の場所から次の場所へ滑って見えることはない。
 */
internal fun relay(vararg acts: List<Role>): List<Swarm.Part> =
    List(acts.maxOf { it.size }) { i ->
      val roles = acts.mapNotNull { it.getOrNull(i) }
      require(roles.zipWithNext().all { (a, b) -> b.from - a.to > REST }) { "役の間が短すぎます" }
      Swarm.Part { scene ->
        val s = scene.t * 60
        roles.firstOrNull { s >= it.from && s <= it.to }?.pose?.invoke(s)
      }
    }

/** 1枚の姿を送る間隔（[Swarm.STEP]）より長い間。 */
internal const val REST = .55

/** 向き [ahead] を中心にした、天球の上の座標。中心からの隔たりがそのまま角度（ラジアン）になり、端でも形がゆがまない。 */
internal class Spot(ahead: Vector3f) {
  val ahead: Vector3f = Vector3f(ahead).normalize()
  val right: Vector3f = Vector3f(this.ahead).cross(0f, 1f, 0f).normalize()
  val up: Vector3f = Vector3f(right).cross(this.ahead)

  /** 見る人から見て右へ [x]、上へ [y] の点。 */
  fun at(x: Double, y: Double, radius: Double): Vector3f {
    val far = hypot(x, y)
    val k = if (far < 1e-9) 1.0 else sin(far) / far
    return Vector3f(ahead)
        .mul(cos(far).toFloat())
        .add(Vector3f(right).mul((x * k).toFloat()))
        .add(Vector3f(up).mul((y * k).toFloat()))
        .mul(radius.toFloat())
  }
}

/** 床の少し下までの全天に、[count] 個の向きをむらなく、不揃いに散らす。 */
internal fun domeful(rng: Random, count: Int, lowest: Double = -.10): List<Vector3f> {
  val chosen = ArrayList<Vector3f>(count)
  repeat(count) {
    chosen +=
        List(8) {
              val y = rng.nextDouble(lowest, 1.0)
              val a = rng.nextDouble(2 * PI)
              val r = sqrt(1 - y * y)
              Vector3f((r * cos(a)).toFloat(), y.toFloat(), (r * sin(a)).toFloat())
            }
            .maxBy { p -> chosen.minOfOrNull { it.distanceSquared(p) } ?: 0f }
  }
  return chosen
}

/** 薄くなりすぎる前に消す、にじんだ楕円。 */
internal fun haze(
    at: Vector3f,
    along: Vector3f,
    length: Double,
    width: Double,
    turn: Double,
    color: Int,
    light: Double,
) = if (light < Swarm.FAINTEST) null else glow(at, along, length, width, turn, color, light)

/** 薄くなりすぎる前に消す、両端の細い光。 */
internal fun streak(
    a: Vector3f,
    b: Vector3f,
    width: Double,
    color: Int,
    light: Double,
    slim: Double = 5.0,
) = if (light < Swarm.FAINTEST) null else ray(a, b, width, color, light, slim)

/**
 * 角のない丸い光の [i] 枚目（全 [count] 枚）。外側の大きく淡い板から順に置き、芯ほど濃い。
 *
 * [heart] は、いちばん内側の板の大きさの割合。弱めるときは、全部を薄くせずに外側から消していく。
 */
internal fun orb(
    at: Vector3f,
    i: Int,
    count: Int,
    size: Double,
    core: Int,
    rim: Int,
    light: Double,
    heart: Double = .11,
): Swarm.Pose? {
  // 同じ大きさの3枚を30度ずつ回して重ね、四角に見えないようにする
  val u = max(.0, 1 - (i / 3) / (count / 3 - 1.0))
  if (light < .15 + .75 * u) return null
  val wide = size * (heart + (1 - heart) * u.pow(1.7))
  val color = Projector.dim(mixColor(core, rim, sqrt(u)), .22 + .78 * (1 - u))
  return glow(
      Vector3f(at).mul((1 - .0005 * i).toFloat()),
      LEVEL_X,
      wide,
      wide,
      i % 3 * PI / 6 + i / 3 * .37,
      color,
      .12 + .46 * (1 - u).pow(4),
  )
}
