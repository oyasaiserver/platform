package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 西暦1054年に現れた超新星と、そのあとに残ったかに星雲。
 *
 * 星の位置は本物の赤経・赤緯で、太陽はその年の7月の位置から動かす。星の昇る向きも、昼の空で太陽から離れて見えることも、計算どおりになる。
 *
 * 明るさの変わる速さ、星雲の大きさ、爆発の前後の色は、見えるように変えた演出。
 */
internal object GuestStar {
  /** かに星雲の向き。おうしの角の先、ζ星のすぐそば。 */
  val place: Vector3f = Sky.equatorial(83.633, 22.015)

  /** 客星が輝き出す時刻、昼の青空になりきる時刻、青空が終わる時刻、星雲が開く時刻。 */
  const val IGNITION = 17.0
  const val NOON = 66.0
  const val EVENING = 96.0
  const val BLOOM = 124.0

  /** 青空の板を出しておく間。 */
  private val VAULT = 41.5..111.0

  /** 太陽の黄経（2000年の分点、度）。季節が進むと客星から離れ、昇る前の東の地平線の下へ戻っていく。 */
  private val SUN = Curve(.0 to 120.0, 63.0 to 120.0, 94.0 to 138.0, 110.0 to 196.0, 165.0 to 230.0)

  /** 客星の明るさ。 */
  private val SHINE =
      Curve(
          IGNITION to .0,
          20.5 to 1.18,
          24.0 to 1.0,
          94.0 to 1.0,
          104.0 to .62,
          112.0 to .32,
          121.0 to .16,
          126.0 to .0,
      )

  /** 星雲の見かけの大きさ（ラジアン）。近づきながら、広がってもいる。 */
  private val SPREAD =
      Curve(
          117.0 to .004,
          121.0 to .020,
          BLOOM to .055,
          128.0 to .190,
          135.0 to .400,
          143.0 to .560,
          151.0 to .610,
          159.0 to .030,
          165.0 to .018,
      )

  /** 星雲へ近づく道のり。1で着く。 */
  private val TRAVEL = Curve(108.0 to .0, 126.0 to .45, 146.0 to .90, 151.0 to .93, 161.0 to .0)

  fun stars(s: Double) =
      1 - ramp(s, 44.0, 55.0) + ramp(s, 101.0, 109.0) - ramp(s, 111.0, 118.0) +
          ramp(s, 153.0, 161.0)

  /** 天の川は不透明な板で、奥の光を隠す。客星が輝き出す前に消す。 */
  fun sky(s: Double) = 1 - ramp(s, 8.0, IGNITION - 1)

  /** 山なみの後ろの星を隠す。 */
  fun veil(p: Vector3f, s: Double): Double {
    if (s !in VAULT) return 1.0
    val around = (Math.toDegrees(atan2(p.x.toDouble(), -p.z.toDouble())) + 360) % 360
    val top = max(height(0, around), height(1, around))
    return if (Math.toDegrees(asin(p.y.toDouble().coerceIn(-1.0, 1.0))) < top) .0 else 1.0
  }

  fun spread(s: Double) = SPREAD(s)

  /** 昼の青さ（0〜1）。 */
  fun day(s: Double) = ramp(s, 50.0, NOON - 1) - ramp(s, EVENING, 106.0)

  /** ある時刻の空。同じ時刻の板で使い回す。 */
  class Frame(val s: Double, scene: Show.Scene) {
    private val turn = scene.rotation
    val star = Vector3d(turn.transform(Vector3f(place))).normalize()
    val right: Vector3d =
        Vector3d(star).cross(Vector3d(turn.transform(Vector3f(0f, 0f, 1f)))).normalize()
    val up: Vector3d = Vector3d(right).cross(star)
    val sun: Vector3d = run {
      val a = Math.toRadians(SUN(s))
      val tilt = Math.toRadians(23.44)
      val p =
          Vector3f(cos(a).toFloat(), (sin(a) * cos(tilt)).toFloat(), (sin(a) * sin(tilt)).toFloat())
      Vector3d(turn.transform(p)).normalize()
    }
    private val level = Vector3d(sun.x, .0, sun.z).normalize()
    val day = day(s)
    val dawn = 1.5 * (ramp(s, 42.0, 62.0) - ramp(s, 97.0, 110.0))
    val open = s in VAULT
    val shine = SHINE(s)
    val spread = SPREAD(s)
    val nebula = s in 117.0..165.0
    val travel = TRAVEL(s)
    val soon = TRAVEL(s + .4)

    /** 少しずつ向きを変えて、星雲の奥行きを見せる。 */
    private val lean = .34 * sin(.055 * (s - 141))
    private val sway = .10 * sin(.08 * (s - 130))

    /** 青空の、向き [d] の色。太陽に近い地平線から明るくなり、昼は太陽のまわりがまぶしい。 */
    fun vault(d: Vector3d): Int {
      if (!open) return NIGHT
      val high = max(.0, d.y)
      val near = .5 + .5 * d.dot(level)
      val early = mixColor(BACK(high), GLOW(high), near.pow(1.6))
      val light = ramp(dawn - .55 * (.75 * high + .7 * (1 - near)), .0, .75)
      val away = acos(d.dot(sun).coerceIn(-1.0, 1.0))
      val glare = .42 * day * exp(-away / .42)
      return tone(mixColor(mixColor(early, BLUE(high), day), 0xFFF6E0, glare), light)
    }

    /** 星から角度 [a] だけ離れた、まわりの向き [t] の点。 */
    fun around(a: Double, t: Double) =
        Vector3d(star)
            .mul(cos(a))
            .add(Vector3d(right).mul(sin(a) * cos(t)))
            .add(Vector3d(up).mul(sin(a) * sin(t)))

    /** 星雲の中の点の向き。中心が原点で、縁までがおよそ1。 */
    fun see(p: Vector3d): Vector3d {
      val q = Vector3d(p).rotateY(lean).rotateX(sway).mul(spread)
      return Vector3d(star)
          .mul(1 - .8 * q.z)
          .add(Vector3d(right).mul(q.x))
          .add(Vector3d(up).mul(q.y))
          .normalize()
    }
  }

  private val BLUE =
      Palette(.0 to 0xCFE2EE, .10 to 0xA6CBEA, .30 to 0x6CA4DF, .62 to 0x3F7BCB, 1.0 to 0x2D62B6)
  private val GLOW =
      Palette(
          .0 to 0xFFB866,
          .07 to 0xF39A66,
          .18 to 0xC97682,
          .36 to 0x7A5A93,
          .65 to 0x38437F,
          1.0 to 0x1E2B5C,
      )
  private val BACK = Palette(.0 to 0x5B567F, .20 to 0x454B7E, .55 to 0x28356A, 1.0 to 0x1E2B5C)

  @Volatile private var last: Pair<Show.Scene, Frame>? = null

  private fun frame(scene: Show.Scene): Frame =
      last?.takeIf { it.first === scene }?.second
          ?: Frame(scene.t * 60, scene).also { last = scene to it }

  // 奥から、青空・太陽・山なみ・雲・星雲・客星の順に並べる
  private const val DOME = 29.2
  private const val DISC = 28.4
  private const val HILLS = 26.9
  private const val MIST = 27.6
  private const val THREAD = 26.6
  private const val STAR = 25.4

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_054)
    val day =
        Firmament.dome<Frame>(rng, DOME, 5.2, 2) { f, d -> if (f.open) f.vault(d) else null } +
            hills() +
            ground() +
            clouds(rng)
    val night = (nebula(rng) + field(rng)).shuffled(rng)
    // 青空の板は、消えてから10秒以上たって星雲の板になる
    val shared =
        List(max(day.size, night.size)) { i ->
          val (a, b) = day.getOrNull(i) to night.getOrNull(i)
          fun(f: Frame) = if (f.s < 111.2) a?.invoke(f) ?: early(b, f) else b?.invoke(f)
        }
    fun part(f: (Frame) -> Swarm.Pose?) = Swarm.Part { f(frame(it)) }
    return listOf(sun(rng).map(::part), star(rng).map(::part)) + shared.map { listOf(part(it)) }
  }

  /** 青空の役を終えた板だけを、次の役へ渡す。 */
  private fun early(next: ((Frame) -> Swarm.Pose?)?, f: Frame) =
      if (f.s in VAULT || f.s < 100) null else next?.invoke(f)

  // ---- 昼の空

  private fun sun(rng: Random): List<(Frame) -> Swarm.Pose?> =
      List(150) { i ->
        val step = i / 6
        val grow = 1 - step / 24.0
        val turn = PI / 2 * (i % 6 + step * .37 + rng.nextDouble(.1)) / 6
        fun(f: Frame): Swarm.Pose? {
          if (!f.open || f.day < .25 || f.sun.y < -.06) return null
          // 床の下まで広がると、透けて見えてしまう
          val half =
              min(.014 + .36 * grow.pow(1.8) * ramp(f.day, .3, 1.0), max(.02, asin(f.sun.y) + .025))
          // 縁の色を、そこの空の色とそろえる
          val rim = f.vault(Firmament.along(f.sun, Vector3d(f.sun.z, .0, -f.sun.x), half))
          val color = mixColor(rim, 0xFFFBEA, 1.15 * exp(-(half / .085).pow(.9)))
          val on = ramp(f.day, .25, .55)
          val wide = 2 * half * (.5 + .5 * on)
          return puff(
              f.sun,
              WEST,
              wide,
              wide,
              turn,
              DISC - .004 * i,
              mixColor(rim, color, on),
              if (grow < .1) .7 else .18,
          )
        }
      }

  private val WEST = Vector3d(-1.0, .0, .0)

  /** 都を囲む山なみ。奥は青くかすみ、手前は濃い。上の辺を隣とつなげ、ぎざぎざを見せない。 */
  private fun hills(): List<(Frame) -> Swarm.Pose?> =
      listOf(0, 1).flatMap { row ->
        val count = 180
        List(count) { i ->
          val (a, b) = 360.0 * i / count to 360.0 * (i + 1) / count
          val (left, right) =
              Firmament.toward(a, height(row, a)) to Firmament.toward(b, height(row, b))
          val low = Firmament.toward((a + b) / 2, if (row == 0) .3 else -.9)
          val top = Vector3d(left).add(right).mul(.5)
          val across = Vector3d(right).sub(left).mul(1.06)
          val pose =
              checkNotNull(
                      tile(
                          Vector3d(top).add(low).mul(.5),
                          across,
                          Vector3d(top).sub(low),
                          HILLS - .5 * row,
                          0,
                          1.0,
                      )
                  )
                  .at
          val face = Firmament.toward((a + b) / 2, 1.0)
          fun(f: Frame): Swarm.Pose? {
            if (!f.open) return null
            // 明け方は黒い影絵、昼は霞んだ山の色
            val haze =
                mixColor(
                    if (row == 0) 0x4F7684 else 0x2C4A42,
                    f.vault(face),
                    if (row == 0) .42 else .12,
                )
            val color = mixColor(mixColor(NIGHT, f.vault(face), .16 - .10 * row), haze, f.day)
            return Swarm.Pose(pose, 255 shl 24 or color)
          }
        }
      }

  /** 足もとの暗がり。山のすそを、平らな地平線でそろえる。 */
  private fun ground(): List<(Frame) -> Swarm.Pose?> =
      List(90) { i ->
        val (at, side) = Firmament.toward(4.0 * i, -1.0) to Firmament.toward(4.0 * i + 90, .0)
        val high = Firmament.toward(4.0 * i, .5).sub(Firmament.toward(4.0 * i, -2.5))
        val pose = checkNotNull(tile(at, side.mul(.0715), high, HILLS - 1.2, 0, 1.0))
        fun(f: Frame) = if (f.open) Swarm.Pose(pose.at, 255 shl 24 or NIGHT) else null
      }

  /** 方位 [azimuth]（度）での、山の上の端の高さ（度）。 */
  private fun height(row: Int, azimuth: Double): Double {
    val a = Math.toRadians(azimuth)
    val rough = Firmament.cloud(3.1 * cos(a) + 9 * row, 3.1 * sin(a), 2.0)
    val fine = Firmament.grain(17 * cos(a), 17 * sin(a), 5.0 + row)
    return if (row == 0) 2.2 + 9.5 * rough + .7 * fine else .6 + 6.0 * rough + .8 * fine
  }

  /** 低い空にたなびく薄い雲。朝は紅く、昼は白い。 */
  private fun clouds(rng: Random): List<(Frame) -> Swarm.Pose?> =
      List(34) {
            val (azimuth, altitude) = rng.nextDouble(360.0) to 11 + 24 * rng.nextDouble().pow(1.4)
            val reach = rng.nextDouble(5.0, 13.0)
            List(9) {
              val x = reach * rng.middling()
              val y = altitude + .09 * reach * rng.middling() + .04 * x
              val (long, thick) = reach * rng.nextDouble(.35, .9) to rng.nextDouble(.45, 1.5)
              val (alpha, rank) = rng.nextDouble(.15, .30) to rng.nextDouble()
              fun(f: Frame): Swarm.Pose? {
                val on = ramp(f.dawn, .3 + .4 * rank, .8 + .4 * rank)
                if (!f.open || on <= 0) return null
                val a = azimuth + x + .10 * (f.s - 70)
                val at = Firmament.toward(a, y)
                val along = Firmament.toward(a + 1, y + .04).sub(Firmament.toward(a - 1, y - .04))
                val behind = f.vault(at)
                val near = .5 + .5 * Vector3d(at.x, .0, at.z).normalize().dot(f.sun)
                val color = mixColor(mixColor(0x8A6A88, 0xFFB08A, near), 0xFFFFFF, f.day)
                return stroke(
                    at,
                    along,
                    Math.toRadians(long),
                    Math.toRadians(thick),
                    HILLS + .7,
                    mixColor(behind, color, .75 * on),
                    alpha,
                )
              }
            }
          }
          .flatten()

  // ---- 客星

  private fun star(rng: Random): List<(Frame) -> Swarm.Pose?> {
    val body =
        List(72) { i ->
          val step = i / 6
          val grow = 1 - step / 11.0
          val turn = PI / 2 * (i % 6 + step * .41 + rng.nextDouble(.1)) / 6
          fun(f: Frame): Swarm.Pose? {
            val light = f.shine
            // 外側のにじみから先に消えていく
            if (light < .04 + .30 * grow) return null
            val pulse = 1 + .035 * sin(2.3 * f.s) + .02 * sin(5.1 * f.s + 1)
            val reach = (.200 - .105 * f.day) * min(1.0, light).pow(.7) * pulse
            val half = .0055 + reach * grow.pow(1.9)
            val behind = f.vault(f.star)
            val hue = mixColor(HOT, 0xFFD9A0, ramp(f.s, 98.0, 112.0))
            val color =
                if (grow < .2) mixColor(0xFFFFFF, hue, 1.5 * grow)
                else mixColor(hue, behind, ((grow - .2) / .8).pow(if (f.day > .5) .62 else .40))
            return puff(
                f.star,
                WEST,
                2 * half,
                2 * half,
                turn,
                STAR - .005 * i,
                color,
                if (grow < .2) .8 else .17,
            )
          }
        }
    // 長さも太さも不揃いな、淡い光の筋
    val rays =
        List(54) {
          val t = rng.nextDouble(2 * PI)
          val (long, wide) = .05 + .20 * rng.nextDouble().pow(2.0) to rng.nextDouble(.0020, .0062)
          val (alpha, wave) = rng.nextDouble(.14, .30) to rng.nextDouble(2 * PI)
          fun(f: Frame): Swarm.Pose? {
            if (f.shine < .2) return null
            val live = .75 + .25 * sin(1.7 * f.s + wave) * cos(.9 * f.s + 2 * wave)
            val tip = long * live * min(1.1, f.shine) * (1 - .35 * f.day)
            val (a, b) = f.around(-.1 * tip, t) to f.around(tip, t)
            val along = Vector3d(b).sub(a)
            val color = mixColor(0xDCEBFF, f.vault(f.star), .25 - .15 * f.day)
            return stroke(
                f.around(.45 * tip, t),
                along,
                along.length(),
                wide,
                STAR - .1,
                color,
                alpha * ramp(f.shine, .2, .6),
            )
          }
        }
    return rays + body
  }

  private const val HOT = 0xA8CCFF

  // ---- 近づく間に流れる星

  private fun field(rng: Random): List<(Frame) -> Swarm.Pose?> =
      List(560) { i ->
        val t = rng.nextDouble(2 * PI)
        val wide = acos(1 - .95 * rng.nextDouble())
        // 半分近くは星雲より遠く、最後まで背景に残る
        val depth = if (i % 9 < 4) rng.nextDouble(1.1, 4.0) else rng.nextDouble(.06, 1.0)
        val aside = tan(min(1.45, wide)) * depth
        val size = .0036 + .0095 * rng.nextDouble().pow(5)
        val color = Projector.tint(rng.nextDouble(-.4, 1.6))
        val (rank, light) = rng.nextDouble() to rng.nextDouble(.45, 1.0)
        val turn = rng.nextDouble(PI)
        fun(f: Frame): Swarm.Pose? {
          if (f.s < 108) return null
          val on =
              ramp(f.s, 110 + 5 * rank, 112 + 5 * rank) *
                  (1 - ramp(f.s, 153 + 5 * rank, 155 + 5 * rank))
          val left = depth - f.travel
          if (left < .012 || on * light < THIN) return null
          val a = atan2(aside, left)
          val d = f.around(a, t)
          val floor = aboveFloor(Vector3f(d).mul(STAR.toFloat()))
          if (floor < .3) return null
          val b = atan2(aside, max(.002, depth - f.soon))
          val run = abs(b - a) * .5
          return if (run > 1.5 * size)
              stroke(
                  d,
                  Vector3d(f.around(a + .01, t)).sub(d),
                  size + run,
                  size * .8,
                  THREAD + .9,
                  color,
                  on * light * floor,
              )
          else puff(d, WEST, size, size, turn, THREAD + .9, color, on * light * floor)
        }
      }

  // ---- かに星雲

  /** 星雲の形。長いほうへ伸びた、つぶれた卵形。 */
  private fun shell(p: Vector3d) = Vector3d(p.x, .70 * p.y, .80 * p.z).rotateZ(-.62)

  private fun nebula(rng: Random) = mist(rng) + strands(rng) + heart()

  /** 小さいうちは板を減らす。同じ所に集めると、重なりが角張って見える。 */
  private fun crowd(f: Frame) = .05 + .95 * ramp(f.spread, .015, .26)

  /** 生まれたばかりの白い熱さ。広がるにつれて冷める。 */
  private fun heat(f: Frame) = if (f.s > 148) .0 else exp(-f.spread / .07)

  /** 磁場を走る電子の、青白い霧。中ほどが明るく、縁は空へ溶ける。 */
  private fun mist(rng: Random): List<(Frame) -> Swarm.Pose?> =
      List(940) { i ->
        val u = i / 940.0
        // 奥ほど外側の、暗く大きな板
        val reach = .98 * (1 - u).pow(.68)
        val p = rng.anyway().mul(reach * (.55 + .45 * rng.nextDouble()))
        val n = Firmament.cloud(2.6 * p.x + 4, 2.6 * p.y, 2.6 * p.z)
        val at = shell(p)
        val glow = (1 - p.length() / 1.04).coerceAtLeast(.0).pow(1.05) * (.70 + .58 * n)
        // 真ん中ほどなだらかに明るくし、1枚ずつの形を見せない
        val shine = .88 * (1 - exp(-1.5 * glow))
        val color = mixColor(0x34569C, 0xC6DEF8, 1.30 * shine - .18)
        val (long, thin) = rng.nextDouble(.22, .46) * (1 - .10 * u) to rng.nextDouble(.45, .85)
        val (turn, way) = rng.nextDouble(PI) to rng.nextDouble(-.7, .7) - .62
        val (alpha, rank) = rng.nextDouble(.131, .150) to rng.nextDouble()
        fun(f: Frame): Swarm.Pose? {
          if (!f.nebula || rank > crowd(f)) return null
          val d = f.see(at)
          val along = Vector3d(f.right).mul(cos(way)).add(Vector3d(f.up).mul(sin(way)))
          val size = long * max(.006, f.spread)
          val tint = tone(mixColor(color, 0xF4F8FF, heat(f)), .03 + .86 * shine + .5 * heat(f))
          return puff(d, along, size, size * thin, turn, MIST - .5 * u, tint, alpha)
        }
      }

  private class Bead(
      val a: Vector3d,
      val b: Vector3d,
      val width: Double,
      val light: Double,
      val color: Int,
  )

  /**
   * 赤い糸。ガスの流れに沿って1本ずつ曲がりながら伸び、太くなり細くなり、途中で消える。
   *
   * 殻を巡る糸と、殻から中心へ垂れる糸があり、垂れた先は緑がかる。
   */
  private fun strands(rng: Random): List<(Frame) -> Swarm.Pose?> {
    val beads = ArrayList<Bead>()
    while (beads.size < 2250) {
      val inward = rng.nextDouble() < .30
      var p = rng.anyway().mul(if (inward) rng.nextDouble(.72, .95) else rng.nextDouble(.50, .97))
      val seed = rng.nextDouble(100.0)
      val (strong, girth) =
          .14 + .86 * rng.nextDouble().pow(2.1) to .005 + .017 * rng.nextDouble().pow(2.0)
      val steps = rng.nextInt(5, 13)
      val step = rng.nextDouble(.026, .046)
      var way = flow(p)
      if (rng.nextBoolean()) way.negate()
      for (k in 0 until steps) {
        val out = Vector3d(p).normalize()
        val drift = flow(p).mul(if (way.dot(flow(p)) < 0) -1.0 else 1.0)
        way = Vector3d(way).mul(.55).add(drift.mul(.45))
        // 殻に沿わせるか、中心へ落とす
        way.sub(Vector3d(out).mul(way.dot(out) * .30))
        if (inward) way.sub(Vector3d(out).mul(.75))
        way.normalize()
        val q = Vector3d(p).add(Vector3d(way).mul(step * rng.nextDouble(.7, 1.3)))
        if (q.length() !in .16..1.02) break
        val u = (k + .5) / steps
        val rough = Firmament.grain(.42 * k + seed, seed, 3.0)
        val light =
            strong *
                (.35 + .95 * rough) *
                (1 - .55 * ramp(q.length(), .72, 1.0)) *
                sin(PI * (.12 + .82 * u)).pow(.6)
        // むらの谷では糸が途切れる
        if (rough > .24) {
          val green = Firmament.cloud(1.9 * q.x + 20, 1.9 * q.y, 1.9 * q.z)
          val warm = mixColor(0xC4262E, 0xFF8A4C, 1.4 * rough - .25)
          val cool = mixColor(0x4FAE94, 0xBFF0D0, rough)
          val tint =
              mixColor(
                  warm,
                  cool,
                  ramp(green + (if (inward) .22 * u else .0) - .25 * (q.length() - .5), .55, .68),
              )
          val width = girth * (.35 + 1.25 * rough) * (.45 + .75 * sin(PI * u))
          beads += Bead(Vector3d(p), q, width, light, tint)
        }
        p = q
      }
    }
    val fine = beads.map { b ->
      val (from, to) = shell(b.a) to shell(b.b)
      val (rank, lift) = rng.nextDouble() to rng.nextDouble(.3)
      val grain = rng.nextDouble(2.0, 3.0)
      fun(f: Frame): Swarm.Pose? {
        if (!f.nebula || rank > crowd(f)) return null
        val (x, y) = f.see(from) to f.see(to)
        val along = Vector3d(y).sub(x)
        val at = Vector3d(x).add(y).normalize()
        val front = .5 + .5 * (from.z + to.z) / 1.6
        val color = mixColor(b.color, 0xFFF2DC, .85 * heat(f))
        return stroke(
            at,
            along,
            along.length() * grain,
            // 太短いひし形が並ぶと、数珠に見える
            min(b.width * f.spread, .17 * along.length() * grain),
            THREAD - .5 * front - lift,
            tone(color, .50 + .62 * b.light),
            (.16 + .60 * b.light) * (.72 + .28 * front),
        )
      }
    }
    // 糸のまわりににじむ、暗い赤の下地
    val beds =
        // 霧の明るい所に重ねると、暗いしみに見える
        beads
            .filter { hypot(it.a.x, it.a.y) > .58 }
            .shuffled(rng)
            .take(560)
            .map { b ->
              val (from, to) = shell(b.a) to shell(b.b)
              val (fat, rank) = rng.nextDouble(.06, .15) to rng.nextDouble()
              val long = rng.nextDouble(4.0, 8.0)
              fun(f: Frame): Swarm.Pose? {
                if (!f.nebula || rank > crowd(f)) return null
                val (x, y) = f.see(from) to f.see(to)
                val along = Vector3d(y).sub(x)
                val color = tone(mixColor(b.color, 0xFFF2DC, .6 * heat(f)), .13 + .22 * b.light)
                return stroke(
                    Vector3d(x).add(y).normalize(),
                    along,
                    along.length() * long,
                    fat * f.spread,
                    THREAD + .4,
                    color,
                    .15,
                )
              }
            }
    return fine + beds
  }

  /** 殻の上の、ガスの流れる向き。近くの糸どうしが、同じ調子でうねる。 */
  private fun flow(p: Vector3d): Vector3d {
    fun n(k: Double) = Firmament.cloud(2.3 * p.x + k, 2.3 * p.y + 2 * k, 2.3 * p.z) - .5
    return Vector3d(n(3.0), n(17.0), n(41.0)).normalize()
  }

  /** 真ん中に残った、つぶれた星。赤い糸の手前に置く、小さな青白い光。 */
  private fun heart(): List<(Frame) -> Swarm.Pose?> {
    return List(18) { i ->
      val grow = 1 - (i / 6) / 2.0
      fun(f: Frame): Swarm.Pose? {
        if (!f.nebula) return null
        val wide =
            (.0042 + .012 * grow) * (.5 + .5 * ramp(f.spread, .01, .2)) * (1 + .1 * sin(3 * f.s))
        val color = mixColor(0xFFFFFF, 0x86A8D8, grow)
        return puff(
            f.star,
            WEST,
            wide,
            wide,
            PI / 12 * (i % 6) + i / 6,
            STAR - .01 * i,
            color,
            if (grow < .1) .9 else .20,
        )
      }
    }
  }
}
