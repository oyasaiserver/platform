package icu.oyasai.games.planetarium

import java.util.concurrent.atomic.AtomicReferenceArray
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Matrix3d
import org.joml.Vector2d
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 宇宙船から見た天体。天体の中心を原点、半径を1、自転軸を z とする空間の点を、客席から見た向きへ移す。
 *
 * 平らな面ではなく向きへ直接移すので、天体が空いっぱいに広がっても輪郭は円のまま歪まない。[eye] は宇宙船の位置。
 */
internal class Sight(val eye: Vector3d, private val turn: Matrix3d) {
  val distance = eye.length()

  /** 天体の見かけの半径（ラジアン）。 */
  val disc = asin(min(1.0, 1 / distance))

  /** 天体の中心の向き。 */
  val ahead: Vector3d = look(Vector3d())
  private val right =
      Vector3d(ahead).cross(if (kotlin.math.abs(ahead.y) > .99) NORTH else UP).normalize()
  private val top = Vector3d(right).cross(ahead)

  /** 天体の空間の点 [p] が見える向き。 */
  fun look(p: Vector3d): Vector3d = turn.transform(Vector3d(p).sub(eye)).normalize()

  fun toSky(v: Vector3d): Vector3d = turn.transform(Vector3d(v))

  fun toBody(v: Vector3d): Vector3d = turn.transformTranspose(Vector3d(v))

  /** 見かけの円盤の上の点の向き。[x]・[y] は、縁で長さが1になる。 */
  fun spot(x: Double, y: Double): Vector3d {
    val q = sqrt(x * x + y * y)
    if (q < 1e-9) return Vector3d(ahead)
    val a = q * disc
    return Vector3d(ahead)
        .mul(cos(a))
        .add(Vector3d(right).mul(x / q * sin(a)))
        .add(Vector3d(top).mul(y / q * sin(a)))
  }

  /** 向き [d] への視線が最初に当たる地表の点。縁のすぐ外なら、縁の点で代える。 */
  fun ground(d: Vector3d): Vector3d {
    val v = toBody(d)
    val along = -eye.dot(v)
    val deep = max(.0, along * along - distance * distance + 1)
    return v.mul(along - sqrt(deep)).add(eye).normalize()
  }

  /** 地表の点 [n] を、どれだけ正面から見ているか（0で縁、負なら裏側）。 */
  fun facing(n: Vector3d) = Vector3d(eye).sub(n).normalize().dot(n)

  /** 同じ宇宙船から見た、中心 [center]・半径 [size] の別の天体。 */
  fun other(center: Vector3d, size: Double) = Sight(Vector3d(eye).sub(center).div(size), turn)

  companion object {
    private val UP = Vector3d(.0, 1.0, .0)
    private val NORTH = Vector3d(.0, .0, -1.0)
    private val POLE = Vector3d(.0, .0, 1.0)

    /** [eye] から見た天体を、空の [center] の向きに、軸を真上から [roll]（ラジアン）傾けて置く。 */
    fun toward(eye: Vector3d, center: Vector3f, roll: Double): Sight {
      fun frame(ahead: Vector3d, up: Vector3d): Matrix3d {
        val right = Vector3d(ahead).cross(up).normalize()
        return Matrix3d(ahead, right, Vector3d(right).cross(ahead))
      }
      val ahead = Vector3d(center).normalize()
      val sky = frame(ahead, Vector3d(UP).rotateAxis(roll, ahead.x, ahead.y, ahead.z))
      val body = frame(Vector3d(eye).negate().normalize(), POLE)
      return Sight(eye, sky.mul(body.transpose()))
    }

    /** 方位角 [azimuth] と緯度 [latitude]（度）の方向へ [distance] 離れた位置。 */
    fun from(distance: Double, azimuth: Double, latitude: Double): Vector3d {
      val (a, b) = Math.toRadians(azimuth) to Math.toRadians(latitude)
      return Vector3d(cos(a) * cos(b), sin(a) * cos(b), sin(b)).mul(distance)
    }
  }
}

/** 時刻ごとに1度だけ [make] で作り、しばらく使い回す。先の時刻も尋ねるので、直近のいくつかを残す。 */
internal class Memo<T>(private val make: (Double) -> T) {
  private val kept = AtomicReferenceArray<Pair<Double, T>>(SIZE)

  operator fun invoke(s: Double): T {
    val k = Math.floorMod(s.hashCode() * 31 + (s * 20).toInt(), SIZE)
    return kept[k]?.takeIf { it.first == s }?.second ?: make(s).also { kept[k] = s to it }
  }

  private companion object {
    const val SIZE = 64
  }
}

/** これより薄くなる光は出さない。暗い板に変わる手前で、余裕をもって消す。 */
internal const val THIN = .13

/**
 * 向き [at] に、[along] に沿って置いた光。[length]・[width] は見かけの大きさ（ラジアン）、[far] は客席の中央からの遠さ。
 *
 * [soft] なら両端を細くし、そうでなければ四角い帯にする。
 */
internal fun stroke(
    at: Vector3d,
    along: Vector3d,
    length: Double,
    width: Double,
    far: Double,
    color: Int,
    alpha: Double,
    soft: Boolean = true,
): Swarm.Pose? {
  if (alpha < THIN) return null
  val w = max(.022, width * far)
  val l = max(1.3 * w, length * far)
  val p = Vector3f(at).normalize(far.toFloat())
  val cut = if (soft) Cut.needle(l, w) else Cut.ellipse(l * ROOT, w * ROOT, .0)
  return Swarm.Pose(cut.at(p, Sky.facing(p, Vector3f(along))), Swarm.argb(color, alpha))
}

private val ROOT = sqrt(2.0)

/**
 * 見かけの2辺が [u] と [v]（向きの差）の平行四辺形。中心は向き [at]。
 *
 * 斜めから見た面を、隣とぴったり辺を合わせて敷ける。輪の端でもぎざぎざにならない。
 */
internal fun tile(
    at: Vector3d,
    u: Vector3d,
    v: Vector3d,
    far: Double,
    color: Int,
    alpha: Double,
): Swarm.Pose? {
  // 長いほうの辺を基準にする。短いほうに合わせると、変形の分け方が急に変わって、動く途中の形が乱れる
  val (base, other) = if (2 * u.length() < v.length()) v to u else u to v
  val long = base.length()
  if (long < 1e-7) return null
  val x = Vector3d(base).div(long)
  val y = Vector3d(at).negate().normalize().cross(x)
  val sign = if (other.dot(y) < 0) -1 else 1
  val p = Vector3f(at).normalize(far.toFloat())
  val cut =
      Cut.slant(
          max(.022, long * far),
          sign * other.dot(x) * far,
          max(.022, sign * other.dot(y) * far),
      )
  return Swarm.Pose(cut.at(p, Sky.facing(p, Vector3f(x))), Swarm.argb(color, alpha))
}

/**
 * 点 [count] 個を、[pick] で引いた候補の中から、ほかといちばん離れたものを選んで散らす。
 *
 * 並びは不揃いのまま、穴や固まりができない。
 */
internal fun strew(rng: Random, count: Int, tries: Int = 8, pick: () -> Vector2d): List<Vector2d> {
  val chosen = ArrayList<Vector2d>(count)
  repeat(count) {
    chosen +=
        List(tries) { pick() }.maxBy { p -> chosen.minOfOrNull { it.distanceSquared(p) } ?: .0 }
  }
  return chosen
}

/** 見かけの円盤の、半径 [edge] までのどこか。 */
internal fun anywhere(rng: Random, edge: Double): Vector2d {
  val a = rng.nextDouble(2 * PI)
  return Vector2d(cos(a), sin(a)).mul(edge * sqrt(rng.nextDouble()))
}

/**
 * 隙間のない球の面。奥の不透明な下地、緯線に沿う帯、輪郭に沿う帯の順に重ねる。
 *
 * 板は見かけの円盤に留めておき、そこに見える地表の色だけを変える。自転しても穴や重なりの継ぎ目ができない。
 *
 * 現れるときも消えるときも、濃さは変えずに [paint] の色を空の暗さへ近づける。薄くすると、奥の暗い板がひび割れのようにのぞくため。
 */
internal class Globe(
    /** 太陽の向き（天体の空間）。明暗の境目では、帯を短くしてぎざぎざを抑える。 */
    private val sun: Vector3d,
    private val sight: (Double) -> Sight?,
    /** 客席の中央からの遠さ。奥の下地がここで、表の帯ほど手前に置く。 */
    private val far: (Double) -> Double,
    /** 月のような小さな球。帯を明暗の境目に沿わせ、奥に丸い下地を足す。 */
    private val small: Boolean = false,
    /** 小さな球の帯を沿わせる、天体の空間の軸。太陽がほぼ真後ろへ来る天体では、明暗の境目の向きが急に回るので、これで決める。 */
    private val axis: Vector3d? = null,
    /** 表の帯から奥の下地までの遠さ。浅くすると、端の席から見ても下地が輪郭からはみ出さない。下地の広がりも少し狭める。 */
    private val deep: Double = DEEP,
    /** 時刻、地表の点、正面から見ている度合い、1枚ごとのむら（0〜1）から色を決める。出さないなら null。 */
    private val paint: (Double, Vector3d, Double, Double) -> Int?,
) {
  /** 下地は同じ tick に送る1組にし、表の帯は1枚ずつ散らして、更新の負荷を分ける。 */
  fun parts(rng: Random, beds: Int, bands: Int, rims: Int): List<List<Swarm.Part>> {
    // 円盤の広さに対して、いつも同じだけ重なる大きさにする
    val wide = sqrt(PI / beds)
    val under =
        strew(rng, beds) { anywhere(rng, .90) }
            .map { patch(rng, it, 2.5 * wide, 1.7 * wide, 1.0, -deep, .12, soft = false) }
    val fine = sqrt(PI / bands)
    val over =
        strew(rng, bands) { anywhere(rng, .965) }
            .mapIndexed { i, at ->
              val first = i < bands / 2
              patch(
                  rng,
                  at,
                  fine * rng.nextDouble(4.2, 6.8),
                  fine * rng.nextDouble(.85, 1.3),
                  if (first) .8 else rng.nextDouble(.35, .6),
                  if (first) .2 else .4,
                  .16,
                  soft = true,
              )
            }
    val edges = List(rims) { rim(rng, it, rims) }
    val hearts = if (small) List(HEARTS) { heart(it) } else emptyList()
    return listOf(hearts + under) + (edges + over).map { listOf(it) }
  }

  /** 小さな球の奥に敷く、隙間ふさぎの丸い下地。 */
  private fun heart(i: Int) = Swarm.Part { scene ->
    val s = scene.t * 60
    val f = sight(s) ?: return@Part null
    val n = f.ground(f.ahead)
    val color = paint(s, n, f.facing(n), .5) ?: return@Part null
    val wide = 2 * .94 * f.disc * far(s)
    val p = Vector3f(f.ahead).mul((far(s) + deep + .1).toFloat())
    glow(p, LEVEL_X, wide, wide, PI / 2 * i / HEARTS, color, 1.0)
  }

  private fun patch(
      rng: Random,
      at: Vector2d,
      length: Double,
      width: Double,
      alpha: Double,
      near: Double,
      spread: Double,
      soft: Boolean,
  ): Swarm.Part {
    val (grain, lift) = rng.nextDouble() to near + rng.nextDouble(spread)
    val reach = at.length()
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val f = sight(s) ?: return@Part null
      val d = f.spot(at.x, at.y)
      val n = f.ground(d)
      val color = paint(s, n, f.facing(n), if (soft) grain else .5) ?: return@Part null
      val along = if (small) dusk(f, d) else level(f, d, n)
      val across = Vector3d(d).cross(along)
      // 極の近くでは緯線が急に曲がるので、短くする
      val round = sqrt(n.x * n.x + n.y * n.y)
      val dusk =
          if (soft && !small) .65 + .35 * ramp(kotlin.math.abs(n.dot(sun)), .08, .42) else 1.0
      var l = min(length * dusk, .9 * round + .6 * width) * f.disc
      var w = width * f.disc
      // 角が輪郭から出ないところまで縮める
      val limit = cos((if (soft || deep == DEEP) .992 else .95) * f.disc)
      fun inside(x: Double, y: Double) =
          Vector3d(d)
              .add(Vector3d(along).mul(x * l / 2))
              .add(Vector3d(across).mul(y * w / 2))
              .normalize()
              .dot(f.ahead) >= limit
      fun fits() =
          if (soft) inside(1.0, .0) && inside(-1.0, .0) && inside(.0, 1.0) && inside(.0, -1.0)
          else inside(1.0, 1.0) && inside(1.0, -1.0) && inside(-1.0, 1.0) && inside(-1.0, -1.0)
      // 真ん中に近い板は、調べるまでもなく収まる
      var tries = if (reach + sqrt(length * length + width * width) / 2 < .97) 20 else 0
      while (tries++ < 20 && !fits()) {
        l *= .85
        w *= if (soft) .93 else .88
      }
      stroke(d, along, l, w, far(s) - lift, color, alpha, soft)
    }
  }

  /** 輪郭を、角のない円にそろえる。半分はいちばん外の細い列に使う。 */
  private fun rim(rng: Random, i: Int, count: Int): Swarm.Part {
    val row = if (i < count / 2) 0 else 1 + i % 2
    val rows = if (row == 0) count / 2 else count / 4
    val at = listOf(.983, .945, .88)[row]
    val width = listOf(.030, .075, .13)[row]
    val angle = 2 * PI * (i + rng.nextDouble(-.4, .4)) / rows * (if (row == 0) 1.0 else .5)
    val length = 2 * PI / rows * rng.nextDouble(1.9, 2.6)
    val (grain, lift) = .5 to .14 + rng.nextDouble(.06)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val f = sight(s) ?: return@Part null
      val d = f.spot(at * cos(angle), at * sin(angle))
      val n = f.ground(d)
      val color = paint(s, n, f.facing(n), grain) ?: return@Part null
      val along = Vector3d(f.ahead).cross(d)
      stroke(
          d,
          along,
          min(length, .5) * f.disc,
          width * f.disc,
          far(s) - lift,
          color,
          if (at > .97) .9 else .7,
          false,
      )
    }
  }

  /** 向き [d] での、明暗の境目に沿う向き。 */
  private fun dusk(f: Sight, d: Vector3d): Vector3d {
    axis?.let {
      val up = f.toSky(it)
      return up.sub(Vector3d(d).mul(up.dot(d))).normalize()
    }
    val along = f.toSky(sun).cross(d)
    return if (along.lengthSquared() < 1e-6) Vector3d(f.ahead).cross(d) else along.normalize()
  }

  companion object {
    private const val HEARTS = 12
    private const val DEEP = 1.2

    /** 向き [d] に見える地表の点 [n] での、緯線の見える向き。 */
    fun level(f: Sight, d: Vector3d, n: Vector3d): Vector3d {
      val east = f.toSky(Vector3d(-n.y, n.x, .0))
      val flat = east.sub(Vector3d(d).mul(east.dot(d)))
      if (flat.lengthSquared() < 1e-9)
          return Vector3d(d).cross(f.ahead).add(1e-6, .0, .0).normalize()
      return flat.normalize()
    }
  }
}

/** 逆光の縁に残る、三日月のような細い光。[toward] は太陽の向き（天体の空間）、[light] は強さ。 */
internal fun crescent(
    rng: Random,
    count: Int,
    sight: (Double) -> Sight?,
    toward: Vector3d,
    far: Double,
    color: Int,
    light: (Double) -> Double,
) =
    List(count) { i ->
      val haze = i % 3 == 0
      val angle = 2 * PI * (i + rng.nextDouble()) / count
      val length = 2 * PI / count * rng.nextDouble(3.0, 6.0)
      val at = if (haze) rng.nextDouble(.984, .996) else rng.nextDouble(.986, .991)
      val width = if (haze) .022 else rng.nextDouble(.008, .018)
      val lift = rng.nextDouble(.1)
      Swarm.Part { scene ->
        val s = scene.t * 60
        val strong = light(s)
        if (strong < .02) return@Part null
        val f = sight(s) ?: return@Part null
        val d = f.spot(at * cos(angle), at * sin(angle))
        val sun = f.toSky(toward)
        val flat = sun.sub(Vector3d(f.ahead).mul(sun.dot(f.ahead))).normalize()
        val out = Vector3d(d).sub(Vector3d(f.ahead).mul(d.dot(f.ahead))).normalize()
        val near = ramp(out.dot(flat), -.15, .95)
        if (near < .03) return@Part null
        val along = Vector3d(f.ahead).cross(d)
        stroke(
            d,
            along,
            length * f.disc,
            width * f.disc * (.5 + .7 * near),
            far - lift - (if (haze) .0 else .1),
            tone(color, strong * near * (if (haze) .4 else 1.1)),
            if (haze) .3 else .75,
        )
      }
    }

/** 明るい星のにじみ。濃さではなく大きさと枚数で弱める。[place] は向きと強さ（0〜1）。 */
internal fun halo(
    rng: Random,
    count: Int,
    size: Double,
    color: Int,
    far: Double,
    place: (Double) -> Pair<Vector3d, Double>?,
) =
    List(count) { i ->
      // 同じ大きさの6枚で向きを等しく分け、角をならした円を1段とする
      val step = i / 6
      val turn = PI / 2 * (i % 6 + step * .37 + rng.nextDouble(.1)) / 6
      val grow = 1 - step / (count / 6 - 1.0)
      Swarm.Part { scene ->
        val (at, light) = place(scene.t * 60) ?: return@Part null
        // 外側の淡い光から先に消えていく
        if (light < .12 + .75 * grow) return@Part null
        val p = Vector3f(at).normalize((far - .004 * i).toFloat())
        val wide = size * (.09 + .91 * grow.pow(1.7)) * (.45 + .55 * light)
        val tint =
            if (grow < .25) mixColor(0xFFFFFF, color, 3 * grow)
            else mixColor(color, 0x08070A, ((grow - .25) / .75).pow(.38))
        glow(p, LEVEL_X, wide, wide, turn, tint, if (grow < .25) .6 else .16)
      }
    }
