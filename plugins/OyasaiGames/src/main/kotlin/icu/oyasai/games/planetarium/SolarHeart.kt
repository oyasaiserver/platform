package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector2d
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 太陽の中心で生まれた光が、跳ね返されながら表面へ登り、紅炎の下をくぐって地球へ届く。最後に、遅れて着いた嵐がオーロラになる。
 *
 * 中心核の暗さは、光の粒を見せるための演出。光の道すじも一例で、同じ1粒がそのまま出てくるという意味ではない。
 */
internal object SolarHeart {
  /** 表面を突き破る時刻。曲の主題が始まる所と合わせる。 */
  const val BREAK = 80.5

  /** 先頭の何組を、細かく送る速い光にするか。跳ね返る光の折れ目を丸めないため。 */
  const val SWIFT = 1

  private val south = Spot(Sky.horizontal(180.0, 46.0))

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(8_020)
    val first = relay(photon(rng))
    val shared =
        relay(
            fusion(rng) + strays(rng) + plasma(rng),
            (limb(rng) + arch(rng) + loops(rng) + corona(rng)).shuffled(rng),
            curtains(rng),
        )
    val shell = relay(interior(rng), face(rng))
    val late = relay(granules(rng).shuffled(rng), wind(rng))
    val burst = relay(burst(rng), disk())
    return listOf(first, burst) + (shell + shared + late).map(::listOf)
  }

  /** 星表の星の濃さ。太陽の中では消し、外へ出ると戻す。 */
  fun stars(s: Double) = 1 - ramp(s, 3.2, 6.5) + ramp(s, 81.0, 85.0)

  // ---- 太陽の中

  /** 登る速さにつれて、まわりが下へ流れた量。 */
  private val climb =
      Curve(.0 to .0, 20.0 to .5, 36.0 to 2.0, 60.0 to 6.0, 74.0 to 10.0, 84.0 to 14.0)

  /** 内側から順の、深い闇・放射層・対流層の色。 */
  private val DEPTH =
      Palette(
          4.0 to 0x0A0716,
          24.0 to 0x120A1C,
          40.0 to 0x2A0D12,
          56.0 to 0x4A1808,
          70.0 to 0x6E2A08,
          80.0 to 0x7A3408,
      )
  private val PLUME =
      Palette(
          4.0 to 0x181236,
          24.0 to 0x2A1838,
          40.0 to 0x5E1E16,
          56.0 to 0xA83C10,
          70.0 to 0xD8701C,
          80.0 to 0xE88C28,
      )

  /** なめらかなむら（0〜1）。[v] へ流れる。 */
  private fun billow(p: Vector3f, v: Double): Double {
    val (x, y, z) = Triple(p.x * 2.6, p.y * 2.6 + v, p.z * 2.6)
    val a = sin(1.3 * x + 1.5 * sin(.9 * y + .4) + 1.0)
    val b = sin(1.2 * y + 1.4 * sin(1.2 * z) + 2.2)
    val c = sin(1.5 * z + 1.3 * sin(1.1 * x + .7 * y) + 4.0)
    return Show.clamp(.5 + (a + b + c) / 4.4)
  }

  /** 真上から開いていく、突き破った穴の大きさ（天頂からの角度）。 */
  private val hole = Curve(79.8 to .0, 81.0 to .5, 82.4 to 1.15, 83.8 to 1.85)

  /** 全天を包む、熱いガスの下地。置き場所を変えず、色だけをゆっくり変える。 */
  private fun interior(rng: Random) =
      domeful(rng, 720).map { p ->
        val at = Vector3f(p).mul(rng.nextDouble(29.0, 29.8).toFloat())
        val (long, wide) = rng.nextDouble(10.0, 15.0) to rng.nextDouble(7.0, 10.0)
        val (turn, late) = rng.nextDouble(PI) to rng.nextDouble()
        val zenith = kotlin.math.acos(p.y.toDouble().coerceIn(-1.0, 1.0))
        Role(2.0, 83.9) { s ->
          val open = if (s < 79.8) 1.0 else ramp(zenith - hole(s), .0, .45)
          val on = ramp(s, 2.5 + 2 * late, 6.0 + 2 * late) * open * (.45 + .55 * aboveFloor(at))
          if (open < .04) return@Role null
          val n = billow(p, .35 * climb(s))
          val gas = mixColor(DEPTH(s), PLUME(s), n.pow(1.6) * (.45 + .4 * ramp(s, 40.0, 60.0)))
          // 粒状斑の下地。すき間から暗い色がのぞかないよう、同じ明るさにそろえる
          val color = mixColor(gas, 0xD9851F, ramp(s, 62.0, 76.0))
          haze(at, LEVEL_X, long, wide, turn, Projector.dim(color, on), .24)
        }
      }

  /** まわりを埋める、プラズマの粒。熱で震えながら、登るにつれて下へ流れ去る。 */
  private fun plasma(rng: Random) =
      List(1200) { i ->
        val (x, z) = rng.nextDouble(-1.7, 1.7) to rng.nextDouble(-1.7, 1.7)
        val (phase, g) = rng.nextDouble() to rng.nextDouble()
        val (w1, w2) = rng.nextDouble(.7, 1.5) to rng.nextDouble(.7, 1.5)
        val (p1, p2) = rng.nextDouble(2 * PI) to rng.nextDouble(2 * PI)
        val lean = rng.nextDouble(-1.0, 1.0)
        val soft = i % 4 == 0
        Role(3.0, 79.8) { s ->
          val u = (phase + .075 * climb(s) + .004 * s) % 1
          val p =
              Vector3d(
                  x + .09 * sin(w1 * s + p1),
                  1.55 - 1.75 * u + .06 * sin(w2 * s + p2),
                  z + .09 * cos(w1 * s + p2),
              )
          val far = p.length()
          if (far < .22) return@Role null
          val r = 24.0 + 1.8 * min(2.2, far)
          val k = r / far
          val at = Vector3f(Vector3d(p).mul(k))
          // 登りが速いほど、流れる向きへ長く伸びる
          val rush = .012 + .05 * ramp(s, 36.0, 74.0)
          val way = Vector3d(.020 * cos(w1 * s + p1), rush, .020 * lean).mul(k * (1 + g))
          val ends = ramp(u, .02, .14) * (1 - ramp(u, .80, .97))
          val on = ramp(s, 4.0 + 5 * g, 7.0 + 5 * g) * (1 - ramp(s, 64.0 + 12 * g, 67.0 + 12 * g))
          val heat = .55 + .45 * sin(w2 * s * .8 + p1)
          val cold = mixColor(0x4A5CC8, 0x9C88E8, g)
          val hot = mixColor(0xE85A20, 0xFFB860, g)
          val color = mixColor(cold, hot, ramp(s, 20.0 + 8 * g, 40.0 + 8 * g))
          val light = ends * on * aboveFloor(at) * if (soft) .19 else .30 + .34 * heat * g
          val size = (if (soft) .060 else .014 + .009 * g) * k
          streak(
              Vector3f(at).sub(Vector3f(way)),
              Vector3f(at).add(Vector3f(way)),
              min(size, if (soft) 2.2 else .42),
              Projector.dim(color, if (soft) .45 else .68 + .32 * heat),
              light,
              if (soft) 1.6 else 4.6,
          )
        }
      }

  // ---- 光の粒

  /** 折れ線を跳ねていく光。[times] に [turns] の点へ着く。点は登るにつれて下へ流れる。 */
  private class Path(val times: DoubleArray, val turns: List<Vector2d>, val sink: Double) {
    val last
      get() = times.size - 2

    /** 折れ目 [k] の、時刻 [s] での位置。 */
    fun turn(k: Int, s: Double): Vector2d {
      val p = turns[k]
      return Vector2d(p.x, p.y - sink * (climb(s) - climb(times[k])))
    }

    fun leg(s: Double): Int {
      val i = times.binarySearch(s)
      return if (i >= 0) i else -i - 2
    }

    fun head(s: Double): Vector2d? {
      val k = leg(s)
      if (k !in 0..last) return null
      val u = (s - times[k]) / (times[k + 1] - times[k])
      return turn(k, s).lerp(turn(k + 1, s), u)
    }
  }

  private fun wander(
      rng: Random,
      from: Double,
      to: Double,
      beat: ClosedFloatingPointRange<Double>,
      center: Vector2d,
      spread: Vector2d,
  ): Path {
    val times = arrayListOf(from)
    while (times.last() < to) times += times.last() + rng.nextDouble(beat.start, beat.endInclusive)
    val turns = arrayListOf(Vector2d(center))
    while (turns.size < times.size) {
      val before = turns.last()
      // 近すぎる所へは跳ねない。核を出るまでは、狭い所で行き来する
      val room = .35 + .65 * ramp(times[turns.size], from + 8, from + 26)
      turns +=
          generateSequence {
                Vector2d(
                    center.x + spread.x * room * rng.nextDouble(-1.0, 1.0),
                    center.y + spread.y * room * rng.nextDouble(-1.0, 1.0),
                )
              }
              .first { it.distance(before) > .55 * room * spread.x }
    }
    return Path(times.toDoubleArray(), turns, .035)
  }

  /** 主役の光の粒の道すじ。最後は真上の表面へ向かう。 */
  private val hero: Path = run {
    val path = wander(Random(41), 8.0, 76.5, .42..(.90), Vector2d(.0, -.06), Vector2d(.52, .30))
    val times = path.times + doubleArrayOf(path.times.last() + .8, BREAK)
    Path(times, path.turns + listOf(Vector2d(.16, .46), Vector2d(.0, .76)), path.sink)
  }

  private const val TRAIL = 15
  private const val HEAD = 27

  /** 主役の光。頭・通った跡・跳ね返った所の火花。 */
  private fun photon(rng: Random): List<Role> {
    val from = hero.times.first()
    val head =
        List(HEAD) { i ->
          Role(from, BREAK) { s ->
            val q = hero.head(s) ?: return@Role null
            val pulse = 1 + .08 * sin(9 * s)
            // まわりが明るくなったら、暗く見える外側のにじみは出さない
            if (i < HEAD * .7 * ramp(s, 48.0, 66.0)) return@Role null
            orb(
                south.at(q.x, q.y, 24.4),
                i,
                HEAD,
                5.2 * pulse,
                0xFFFDF0,
                mixColor(0xC86A20, 0xFFF0C0, ramp(s, 48.0, 66.0)),
                ramp(s, from, from + .8),
            )
          }
        }
    val trail =
        List(TRAIL * 4) { i ->
          val (slot, layer) = i % TRAIL to i / TRAIL
          Role(from, BREAK + .5) { s ->
            val now = hero.leg(s).coerceAtMost(hero.last)
            val k = now - Math.floorMod(now - slot, TRAIL)
            if (k < 0) return@Role null
            val age = s - hero.times[k + 1]
            val live = 6.5
            if (age > live) return@Role null
            val tip = hero.head(s).takeIf { k == now } ?: hero.turn(k + 1, s)
            trace(hero.turn(k, s), tip, layer, max(.0, age) / live, 1.0)
          }
        }
    val sparks =
        List(4 * 9) { i ->
          val (slot, j) = i / 9 to i % 9
          val a = 2 * PI * (j + rng.nextDouble(-.4, .4)) / 9
          val g = rng.nextDouble()
          Role(from, BREAK) { s ->
            val now = hero.leg(s)
            val k = now - Math.floorMod(now - slot, 4)
            if (k < 1) return@Role null
            val age = (s - hero.times[k]) / 1.1
            if (age > 1) return@Role null
            val p = hero.turn(k, s)
            val way = Vector2d(cos(a + k), sin(a + k))
            val (near, far) = .012 + .075 * g * age to .04 + (.05 + .09 * g) * sqrt(age)
            streak(
                south.at(p.x + way.x * near, p.y + way.y * near, 24.6),
                south.at(p.x + way.x * far, p.y + way.y * far, 24.6),
                .16,
                mixColor(0xFFF2C8, 0xE0501C, age),
                .75 * (1 - age),
            )
          }
        }
    return head + trail + sparks
  }

  /** 通った跡の1本。[layer] 0と1は淡いにじみ、2と3は芯。古くなるほど赤く細い。 */
  private fun trace(a: Vector2d, b: Vector2d, layer: Int, age: Double, power: Double): Swarm.Pose? {
    if (a.distance(b) < .01) return null
    val color = mixColor(mixColor(0xFFE2A0, 0xFF8A30, min(1.0, 2.2 * age)), 0x8A2410, age)
    val fade = 1 - age
    val r = 25.1 - .05 * layer
    val (p, q) = south.at(a.x, a.y, r) to south.at(b.x, b.y, r)
    return when (layer) {
      0 -> streak(p, q, 2.3 * power, Projector.dim(color, .42), .17 * min(1.0, 1.6 * fade), 2.2)
      1 -> streak(p, q, 1.1 * power, Projector.dim(color, .68), .28 * min(1.0, 1.5 * fade), 3.0)
      2 -> streak(p, q, .48 * power, color, .60 * fade)
      else -> streak(p, q, .19 * power, mixColor(color, 0xFFFFFF, .6), .85 * fade * (1 - .8 * age))
    }
  }

  /** ほかにも無数に跳ねている、遠くの光。 */
  private fun strays(rng: Random): List<Role> =
      List(9) { n ->
            val from = 10.0 + 3.1 * n
            val side = if (n % 2 == 0) -1 else 1
            val path =
                wander(
                    rng,
                    from,
                    72.0 + rng.nextDouble(4.0),
                    1.1..2.3,
                    Vector2d(side * rng.nextDouble(.75, 1.9), rng.nextDouble(-.25, .55)),
                    Vector2d(.34, .24),
                )
            List(6 * 2) { i ->
              val (slot, layer) = i % 6 to i / 6
              Role(from, path.times.last()) { s ->
                val now = path.leg(s).coerceAtMost(path.last)
                val k = now - Math.floorMod(now - slot, 6)
                if (k < 0) return@Role null
                val age = s - path.times[k + 1]
                if (age > 5) return@Role null
                val tip = path.head(s).takeIf { k == now } ?: path.turn(k + 1, s)
                val end = 1 - ramp(s, path.times.last() - 3, path.times.last() - .5)
                val old = max(max(.0, age) / 5, 1 - end)
                trace(path.turn(k, s), tip, if (layer == 0) 1 else 2, .15 + .85 * old, .62)
              }
            }
          }
          .flatten()

  /** 中心核の核融合。粒が寄り集まり、光が生まれる。 */
  private fun fusion(rng: Random): List<Role> {
    val count = 12
    val sets = 7
    val events =
        List(40) { k ->
          val at =
              if (k == 0) Vector2d(.0, -.06)
              else Vector2d(rng.nextDouble(-1.9, 1.9), rng.nextDouble(-.55, .8))
          (8.0 + 1.02 * k + if (k > 24) 1.0 * (k - 24) else .0) to at
        }
    return List(sets * count) { i ->
      val (set, j) = i / count to i % count
      val a = PI / 2 * j + rng.nextDouble(-.5, .5)
      Role(6.0, 60.0) { s ->
        val k = events.indices.firstOrNull { it % sets == set && s < events[it].first + 2.0 }
        val (time, at) = events[k ?: return@Role null]
        val big = if (k == 0) 1.9 else .75
        val age = s - time
        if (age < -1.8) null
        else if (j < 4) {
          // 4つの粒が寄ってくる
          if (age > .1) return@Role null
          val d = .02 + .16 * big * ramp(-age, -.1, 1.8)
          val p = Vector2d(at.x + d * cos(a), at.y + d * sin(a))
          val e = d + .035 * big
          streak(
              south.at(p.x, p.y, 25.6),
              south.at(at.x + e * cos(a + .25), at.y + e * sin(a + .25), 25.6),
              .22,
              0xB8A8FF,
              .55 * ramp(age, -1.8, -1.0),
              3.0,
          )
        } else {
          val light = ramp(age, -.3, .2) * (1 - ramp(age, .3, 1.7))
          orb(south.at(at.x, at.y, 25.5), j - 4, count - 4, 2.6 * big, 0xFFFFFF, 0x6A58D0, light)
        }
      }
    }
  }

  // ---- 表面を突き破る

  /** 天井のように近づいてくる、表面までの高さ。粒状斑の大きさを1とする。 */
  private val ceiling =
      Curve(
          60.0 to 1.75,
          70.0 to 1.30,
          77.0 to .78,
          79.6 to .46,
          81.0 to .20,
          82.4 to .06,
          84.0 to .012,
      )

  private val GOLD =
      Palette(
          .0 to 0x8A3A0A,
          .18 to 0xC8660F,
          .42 to 0xF59B28,
          .70 to 0xFFC85A,
          1.0 to 0xFFEDB4,
      )

  private const val REACH = 7.5

  /** 粒状斑の区画の中心と、明るさの差・煮え立つ調子。大きさが不揃いになるよう散らす。 */
  private val cells: List<Vector2d>
  private val tones: List<Vector2d>

  init {
    val rng = Random(1_801)
    val seeds = ArrayList<Vector2d>()
    repeat(230) {
      fun pick(): Vector2d {
        val (a, r) = rng.nextDouble(2 * PI) to REACH * sqrt(rng.nextDouble())
        return Vector2d(r * cos(a), r * sin(a))
      }
      seeds += List(3) { pick() }.maxBy { p -> seeds.minOfOrNull { it.distance(p) } ?: .0 }
    }
    cells = seeds
    tones = seeds.map { Vector2d(rng.nextDouble(-.12, .14), rng.nextDouble(2 * PI)) }
  }

  /** 表面の点 [q] の熱さ（0〜1）。区画の真ん中ほど明るく、境目は細く暗い。 */
  private fun boil(q: Vector2d, s: Double): Double {
    // 区画の輪郭を、まっすぐな線にしない
    val x = q.x + .07 * sin(5.1 * q.y + .3 * s) + .03 * sin(13 * q.y + 1)
    val y = q.y + .07 * sin(4.7 * q.x - .2 * s) + .03 * sin(12 * q.x + 2)
    var (one, two) = 1e9 to 1e9
    var nearest = 0
    for (i in cells.indices) {
      val d = cells[i].distanceSquared(x, y)
      if (d < one) {
        two = one
        one = d
        nearest = i
      } else if (d < two) two = d
    }
    val inner = (sqrt(two) - sqrt(one)) / 2
    val tone = tones[nearest]
    val middle = ramp(inner, -.03, .24)
    return .06 +
        .74 * middle +
        tone.x +
        .06 * sin(.9 * s + tone.y) +
        .03 * sin(17 * x + 3 * sin(14 * y))
  }

  /**
   * 煮え立つ粒状斑の天井。
   *
   * 板は動かさず、近づいてくる表面の模様を色で写す。大きな板が目の前を横切らないので、角が見えない。
   */
  private fun granules(rng: Random) =
      domeful(rng, 2500, .0).map { p ->
        val at = Vector3f(p).mul(rng.nextDouble(27.4, 28.2).toFloat())
        val (long, wide) = rng.nextDouble(3.8, 5.2) to rng.nextDouble(2.8, 3.8)
        val (turn, late) = rng.nextDouble(PI) to rng.nextDouble()
        val fray = rng.nextDouble(-.10, .10)
        val zenith = kotlin.math.acos(p.y.toDouble().coerceIn(-1.0, 1.0))
        val way = Vector2d(p.x.toDouble(), p.z.toDouble()).normalize()
        Role(60.5, 84.0) { s ->
          val r = ceiling(s) * kotlin.math.tan(min(zenith, 1.50))
          val open = if (s < 79.8) 1.0 else zenith - hole(s) + fray
          if (open < .0) return@Role null
          val on = ramp(s, 61.0 + 6 * late, 65.0 + 6 * late)
          // 地平線の近くは細かすぎるので、ならした色へ溶かす
          val plain = ramp(r, 4.2, 6.6)
          val heat =
              if (plain >= 1) .42 else boil(Vector2d(way).mul(r), s) * (1 - plain) + .42 * plain
          val haze = ramp(s, 61.0, 77.0) * (1 - .35 * ramp(zenith, 1.1, 1.5))
          val rim = if (s < 79.0) .0 else ramp(s, 79.0, 80.2) * exp(-open / .30)
          val color = mixColor(mixColor(DEPTH(s), GOLD(heat), haze), 0xFFF8E0, .9 * rim)
          val light = .44 * on * (.35 + .65 * aboveFloor(at))
          if (s > 78.5 && open < .42) {
            // 裂け目の縁は、外へ飛び散る炎の筋になる
            val out =
                Vector3f(way.x.toFloat(), 0f, way.y.toFloat())
                    .mul(p.y)
                    .sub(0f, sqrt(1 - p.y * p.y), 0f)
            val reach = out.mul((1.6 + 1.6 * late).toFloat())
            streak(
                Vector3f(at).sub(reach),
                Vector3f(at).add(reach),
                .5 + 3.0 * open,
                color,
                light * (.55 + open),
                1.8,
            )
          } else haze(at, LEVEL_X, long, wide, turn, color, light)
        }
      }

  private const val GLARE = 48
  private const val RAYS = 130

  /** 突き破った瞬間の、まぶしい光。大きな板なので全部を同じ時に送る。 */
  private fun burst(rng: Random): List<Role> {
    val top = Spot(Sky.horizontal(180.0, 84.0))
    val glare =
        List(GLARE) { i ->
          Role(78.0, 84.6) { s ->
            val light = ramp(s, 78.6, 79.9) * (1 - ramp(s, 80.8, 82.8))
            orb(
                top.at(.0, .0, 28.4),
                i,
                GLARE,
                (14 + 62 * hole(s).coerceAtMost(.95)) * (.1 + .9 * light),
                0xFFFBEA,
                0xFFA838,
                light,
                .035,
            )
          }
        }
    val rays =
        List(RAYS) { i ->
          val a = 2 * PI * (i + rng.nextDouble(-.9, .9)) / RAYS
          val g = rng.nextDouble()
          val start = rng.nextDouble(.0, 1.3)
          Role(79.0, 84.9) { s ->
            val age = s - 79.9 - start
            val light = ramp(age, .0, .5) * (1 - ramp(age, .9 + g, 2.4 + g)) * (.22 + .40 * g * g)
            val near = .10 + .36 * max(.0, age) + .25 * g
            val far = near + .35 + .9 * g
            val (p, q) =
                top.at(near * cos(a), near * sin(a), 27.9) to
                    top.at(far * cos(a), far * sin(a), 27.9)
            streak(
                p,
                q,
                .16 + .5 * (1 - g),
                mixColor(0xFFF4D0, 0xFF9C38, g),
                light * aboveFloor(q),
                7.0,
            )
          }
        }
    return glare + rays
  }

  // ---- 太陽の外

  /** 太陽の半径と、見る場所から中心までの隔たり。 */
  private const val SUN = 6.0
  private val away =
      Curve(
          80.0 to 6.10,
          84.0 to 6.24,
          108.0 to 6.36,
          112.0 to 7.4,
          117.0 to 16.0,
          122.0 to 46.0,
          127.0 to 150.0,
      )
  private val height =
      Curve(
          80.0 to -66.0,
          85.0 to -61.0,
          108.0 to -59.5,
          113.0 to -38.0,
          119.0 to 12.0,
          127.0 to 25.0,
      )

  /** 紅炎の根元を、見る人の真下からどれだけ回した所に置くか。遠ざかるにつれて縁へ回し、輪郭の外に立たせる。 */
  private val lean = Curve(80.0 to 16.0, 106.0 to 17.0, 114.0 to 46.0, 121.0 to 80.0)

  private class Frame(val s: Double) {
    val far = away(s)
    val ahead = Vector3d(Sky.horizontal(180.0, height(s)))
    private val right = Vector3d(-1.0, .0, .0)
    private val up: Vector3d = Vector3d(right).cross(ahead)
    val center: Vector3d = Vector3d(ahead).mul(far)

    /** 太陽の見かけの半径。 */
    val size = asin(min(1.0, SUN / far))
    private val a = Math.toRadians(lean(s))
    private val out: Vector3d = Vector3d(ahead).negate()

    /** 太陽の上の、真下の点から [polar] 離れ、[around]（0が上、右回り）の向きの外向き。 */
    fun normal(polar: Double, around: Double): Vector3d =
        Vector3d(out)
            .mul(cos(polar))
            .add(Vector3d(up).mul(sin(polar) * cos(around)))
            .add(Vector3d(right).mul(sin(polar) * sin(around)))

    private val n = normal(a, .0)
    private val t: Vector3d = Vector3d(up).mul(cos(a)).sub(Vector3d(out).mul(sin(a)))

    /** 紅炎の根元を原点にした位置。右へ [e]、表面から上へ [h]、奥へ [d]。 */
    fun place(e: Double, h: Double, d: Double): Vector3d {
      val drop = sqrt(max(.0, SUN * SUN - e * e - d * d))
      return Vector3d(right)
          .mul(e)
          .add(Vector3d(n).mul(drop + h))
          .add(Vector3d(t).mul(d))
          .add(center)
    }

    /** 太陽の中心から [off] 離れ、[around] の向きへの視線。 */
    fun toward(off: Double, around: Double): Vector3d =
        Vector3d(ahead)
            .mul(cos(off))
            .add(Vector3d(up).mul(sin(off) * cos(around)))
            .add(Vector3d(right).mul(sin(off) * sin(around)))

    /** 縁に沿う向き。 */
    fun sideways(around: Double): Vector3d =
        Vector3d(right).mul(cos(around)).sub(Vector3d(up).mul(sin(around)))

    /** 紅炎の芯の、見える向き。 */
    val spine by lazy {
      List(25) { i -> SolarHeart.spine(i / 24.0, s).let { place(it.x, it.y, it.z) } }
          .map { Vector3f(it.normalize()) }
    }

    fun surface(polar: Double, around: Double, h: Double = .0): Vector3d =
        normal(polar, around).mul(SUN + h).add(center)

    /** 天球の上へ写す。遠いものほど奥に置く。 */
    fun see(p: Vector3d, back: Double = .0): Vector3f {
      val d = p.length()
      return Vector3f(Vector3d(p).mul((23.2 + 3.6 * d / (d + 2.2) + back) / d))
    }

    fun scale(p: Vector3d): Double {
      val d = p.length()
      return (23.2 + 3.6 * d / (d + 2.2)) / d
    }
  }

  @Volatile private var last: Frame? = null

  private fun frame(s: Double): Frame = last?.takeIf { it.s == s } ?: Frame(s).also { last = it }

  /** 太陽に隠れる星を消す。 */
  fun veil(p: Vector3f, s: Double): Double {
    if (s < 79.0 || s > 130.0) return 1.0
    val f = frame(s)
    val seen = ramp(Vector3d(p).angle(f.ahead), f.size, f.size + .04)
    if (seen == .0 || s > LEAVE) return seen
    // 紅炎の太い所でも、星が透けすぎないようにする
    val near = f.spine.minOf { it.distance(p) }
    return seen * ramp(near.toDouble(), .07, .13).coerceAtLeast(1 - ramp(s, 84.0, 90.0))
  }

  private const val LEAVE = 122.5

  private val SURFACE =
      Palette(
          .0 to 0x9A3408,
          .25 to 0xD8660E,
          .50 to 0xFF9C2C,
          .75 to 0xFFC860,
          1.0 to 0xFFEFC0,
      )

  /** 地平線へ沈む所の色。赤みを帯びて闇へ溶ける。 */
  private fun dusky(color: Int, low: Double) = Projector.dim(mixColor(0x7A2408, color, low), low)

  /** 手前に見える、太陽の縁。 */
  private fun limb(rng: Random): List<Role> {
    val still = Frame(96.0)
    val spots = ArrayList<Vector2d>()
    repeat(1250) {
      spots +=
          List(6) { Vector2d(rng.nextDouble(-1.25, 1.25), sqrt(rng.nextDouble())) }
              .maxBy { p -> spots.minOfOrNull { hypot(3 * (it.x - p.x), it.y - p.y) } ?: .0 }
    }
    val edge = spots.mapIndexed { i, spot ->
      // 見る向きを先に決め、視線が表面に当たる所へ置く
      val below = .002 + .34 * spot.y * spot.y
      val around = spot.x
      val view = still.toward(still.size - below, around)
      val b = view.dot(still.center)
      val far = b - sqrt(max(.0, b * b - still.far * still.far + SUN * SUN))
      val n = Vector3d(view).mul(far).sub(still.center).normalize()
      val polar = kotlin.math.acos(-n.dot(still.ahead).coerceIn(-1.0, 1.0))
      val near = still.scale(still.surface(polar, around))
      val (g, late) = rng.nextDouble() to rng.nextDouble()
      val bed = i % 4 != 0
      val long = if (bed) rng.nextDouble(3.0, 5.0) else rng.nextDouble(1.2, 3.0)
      val tall = .30 + 5.2 * spot.y * .34 * if (bed) 1.0 else .22
      val x = 30 * polar * sin(around)
      val y = 30 * polar * cos(around)
      Role(80.6, 118.0) { s ->
        val f = frame(s)
        val p = f.surface(polar, around)
        val mu = -Vector3d(p).normalize().dot(f.normal(polar, around))
        if (mu < .002) return@Role null
        val k = f.scale(p) / near
        val rough =
            .5 +
                .25 * sin(1.7 * x + 1.6 * sin(1.3 * y + .1 * s)) +
                .25 * sin(2.3 * y + 1.5 * sin(1.5 * x) + .2 * s)
        val heat = .16 + .30 * ramp(mu, .0, .16) + .34 * rough * ramp(mu, .0, .06) + .05 * (g - .5)
        val at = f.see(p, .5)
        val low = ramp(at.y.toDouble(), -3.6, 1.0)
        if (low < .04) return@Role null
        val side = Vector3f(f.sideways(around)).mul((long * k / 2).toFloat())
        val on =
            ramp(s, 80.7 + .6 * late, 81.6 + .6 * late) *
                (1 - ramp(s, 106 + 3 * late, 107.5 + 3 * late))
        streak(
            Vector3f(at).sub(side),
            Vector3f(at).add(side),
            tall * k * (.8 + .4 * g),
            dusky(SURFACE(heat), low),
            (if (bed) .60 else .40) * on,
            1.5,
        )
      }
    }
    // 縁の外へ立つ、短い炎。輪郭を線にせず、空へほどく
    val spicules =
        List(300) {
          val around = rng.nextDouble(-1.35, 1.35)
          val polar = Math.toRadians(rng.nextDouble(13.5, 18.5))
          val (g, beat) = rng.nextDouble() to rng.nextDouble()
          val side = rng.nextDouble(-.05, .05)
          Role(82.0, 116.0) { s ->
            val f = frame(s)
            val u = (beat + s / (5 + 5 * g)) % 1
            val tall = (.05 + .16 * g * g) * (.4 + .6 * sin(PI * u))
            val foot = f.surface(polar, around, -.01)
            val top = f.surface(polar + side * .2, around + side, tall)
            val a = f.see(foot, .45)
            val light =
                .42 * ramp(sin(PI * u), .1, .6) * ramp(s, 82.5, 84.5) * (1 - ramp(s, 112.0, 115.0))
            streak(
                a,
                f.see(top, .45),
                min(.20, .030 * f.scale(foot)),
                mixColor(0xFF8A34, 0xC02A18, g),
                light * aboveFloor(a),
                6.0,
            )
          }
        }
    return edge + spicules
  }

  /**
   * 遠ざかったときに見える、円い面。
   *
   * 見かけの円の中での置き場所を決めておき、円の大きさに合わせて伸び縮みさせる。どの大きさでも隙間ができない。
   */
  private fun face(rng: Random): List<Role> {
    val spots = ArrayList<Vector2d>()
    repeat(700) {
      fun pick(): Vector2d {
        val (a, d) = rng.nextDouble(2 * PI) to .985 * sqrt(rng.nextDouble())
        return Vector2d(d * cos(a), d * sin(a))
      }
      spots += List(6) { pick() }.maxBy { p -> spots.minOfOrNull { it.distance(p) } ?: .0 }
    }
    return spots.mapIndexed { i, spot ->
      val d = spot.length()
      val inner = d < .80
      // 縁の板は、輪郭に沿わせて細くする
      val long = if (inner) rng.nextDouble(.20, .30) else rng.nextDouble(.24, .36)
      val wide = if (inner) rng.nextDouble(.14, .22) else min(.18, 1.6 * (1 - d) + .012)
      val turn = if (inner) rng.nextDouble(PI) else .0
      val (g, late) = rng.nextDouble() to rng.nextDouble()
      val mu = sqrt(1 - d * d)
      Role(103.0, LEAVE + 4) { s ->
        val f = frame(s)
        // 縮みきる前に外側から消して、中心の光点に溶け込ませる
        if (f.size < .050 + .048 * d) return@Role null
        val disc = Spot(Vector3f(f.ahead))
        val r = 27.0 - .0015 * i
        val at = disc.at(spot.x * f.size, spot.y * f.size, r)
        val low = ramp(at.y.toDouble(), -3.6, 3.0)
        val light = .56 * ramp(s, 103 + 2 * late, 104.5 + 2 * late)
        if (light < Swarm.FAINTEST || low < .04) return@Role null
        val rough =
            .5 +
                .25 * sin(9 * spot.x + 1.7 * sin(8 * spot.y + .1 * s)) +
                .25 * sin(11 * spot.y + 1.6 * sin(10 * spot.x))
        val heat = .20 + .34 * mu.pow(.6) + .24 * rough * mu + .06 * (g - .5)
        val along =
            Vector3f(disc.right).mul(-spot.y.toFloat()).add(Vector3f(disc.up).mul(spot.x.toFloat()))
        val k = r * f.size
        glow(at, along, 1.25 * long * k, 1.25 * wide * k, turn, dusky(SURFACE(heat), low), light)
      }
    }
  }

  // ---- 紅炎

  /** 弧が両方の根元から伸び、頭上でつながるまで。 */
  private val grown = Curve(81.0 to .0, 83.0 to .20, 85.5 to .42, 88.0 to .60)
  private val swell = Curve(82.0 to .86, 92.0 to 1.0, 108.0 to 1.10, 121.0 to 1.3)

  /** 弧の芯の、根元から [u]（0〜1）の位置。東西・高さ・奥行き。 */
  private fun spine(u: Double, s: Double): Vector3d {
    val w = u.coerceIn(.0, 1.0)
    val big = swell(s)
    val tall = sin(PI * w).pow(.72)
    return Vector3d(
        -2.35 * cos(PI * w) * (1 + .12 * sin(PI * w)),
        2.15 * big * tall + .10 * sin(3 * PI * w + .12 * s) * tall - .04,
        .12 - 1.05 * tall * big + .10 * sin(2 * PI * w + .09 * s),
    )
  }

  private fun rope(u: Double, lane: Double, out: Double, s: Double): Vector3d {
    val p = spine(u, s)
    val along = spine(min(1.0, u + .01), s).sub(spine(max(.0, u - .01), s)).normalize()
    val side = Vector3d(along).cross(.0, .0, 1.0).normalize()
    val deep = Vector3d(along).cross(side)
    val wide =
        (.11 + .30 * sin(PI * u.coerceIn(.0, 1.0)).pow(1.2) * (1 + .22 * sin(9 * u + 1))) * out
    val w = lane + 4.4 * u - .08 * s
    return p.add(side.mul(wide * cos(w))).add(deep.mul(wide * sin(w)))
  }

  private val FLAME =
      Palette(
          .0 to 0x3A0608,
          .22 to 0x86140E,
          .45 to 0xD83C16,
          .66 to 0xFF8236,
          .88 to 0xFFC480,
          1.05 to 0xFFE6C4,
      )

  private const val CORDS = 11

  /** 頭上をまたぐ炎の弧。ねじれた束の中を、ガスが流れ落ちていく。 */
  private fun arch(rng: Random): List<Role> {
    fun gone(late: Double, s: Double) = 1 - ramp(s, 118 + 3 * late, 119.5 + 3 * late)
    val strands =
        List(1650) { i ->
          val kind = if (i % 8 < 2) 0 else if (i % 8 < 6) 1 else 2
          // 何本かの太い束に寄せ、束ごとに明るさを変える。束の間には空がのぞく
          val cord = rng.nextInt(CORDS)
          val lane = 2 * PI * cord * .618 + rng.nextDouble(-.42, .42) * if (kind == 2) 1.5 else 1.0
          val out =
              (.18 + .82 * ((cord * 5 + 2) % CORDS) / (CORDS - 1.0)) * rng.nextDouble(.82, 1.18)
          val bright = .5 + .5 * sin(2.7 * cord)
          val (phase, g, late) = Triple(rng.nextDouble(), rng.nextDouble(), rng.nextDouble())
          val rate = rng.nextDouble(.006, .020) * if (rng.nextBoolean()) 1 else -1
          val long = listOf(.13, .080, .055)[kind] * rng.nextDouble(.6, 1.4)
          val wide = listOf(.15, .042, .017)[kind] * rng.nextDouble(.6, 1.4)
          Role(81.0, LEAVE) { s ->
            val x = (phase + rate * s).mod(1.0)
            val ends = ramp(x, .0, .03) * (1 - ramp(x, .97, 1.0))
            val u = -.01 + 1.02 * x
            val tip = min(u, 1 - u)
            if (tip > grown(s)) return@Role null
            val f = frame(s)
            fun at(v: Double) = rope(v, lane, out, s).let { f.place(it.x, it.y, it.z) }
            val p = at(u)
            val k = f.scale(p)
            val flow = .5 + .5 * sin(26 * u * (if (rate > 0) 1 else -1) - 1.3 * s + 7 * g)
            val front = bell(tip, grown(s), .05) * (1 - ramp(s, 86.0, 88.0))
            val heat =
                listOf(.16, .32, .58)[kind] +
                    .30 * flow * (if (kind == 0) .4 else 1.0) +
                    .24 * bright * (if (kind == 0) .6 else 1.0) +
                    .30 * front +
                    .12 * (1 - ramp(tip, .0, .12))
            val a = f.see(at(u - long / 2), -.35 * out)
            val b = f.see(at(u + long / 2), -.35 * out)
            val light =
                listOf(.18, .34, .62)[kind] *
                    (.7 + .5 * g) *
                    ends *
                    gone(late, s) *
                    aboveFloor(Vector3f(a).add(b).div(2f))
            streak(a, b, wide * k, FLAME(heat), light, if (kind == 0) 2.2 else 5.0)
          }
        }
    // 弧から垂れる、薄い炎の幕
    val veil =
        List(330) { i ->
          val u0 = rng.nextDouble(.12, .88)
          val (g, late) = rng.nextDouble() to rng.nextDouble()
          val drop = rng.nextDouble(.25, 1.0)
          val start = rng.nextDouble()
          val rate = rng.nextDouble(.02, .05)
          val lane = rng.nextDouble(-1.0, 1.0)
          Role(86.0, 118.0) { s ->
            val f = frame(s)
            val core = spine(u0, s)
            val v = (start + rate * s) % 1
            val low = core.y * (1 - drop * v)
            val long = core.y * (.10 + .12 * g)
            val sway = .05 * sin(1.7 * v * 3 + 5 * u0 + .3 * s)
            fun at(h: Double) =
                f.place(
                    core.x * (1 + .05 * (core.y - h)) + sway,
                    h,
                    core.z + .10 * lane + .22 * (core.y - h),
                )
            val a = f.see(at(low), .25)
            val b = f.see(at(max(.0, low - long)), .25)
            val light =
                (.14 + .22 * g) *
                    ramp(v, .0, .12) *
                    (1 - ramp(v, .75, 1.0)) *
                    ramp(s, 89 + 4 * late, 92 + 4 * late) *
                    (1 - ramp(s, 110 + 4 * late, 112 + 4 * late)) *
                    aboveFloor(b)
            val wide = (if (i % 3 == 0) .085 else .022) * f.scale(at(low))
            streak(a, b, wide, FLAME(.26 + .30 * g * (1 - v)), light, 7.0)
          }
        }
    return strands + veil
  }

  // ---- 磁力線のループと、コロナ

  /** 黒点の群れの上に、いくつも重なって立つ輪。明るい所が輪を伝って動く。 */
  private fun loops(rng: Random): List<Role> {
    class Group(val e: Double, val d: Double, val turn: Double, val size: Double, val count: Int)
    val groups =
        listOf(
            Group(-1.05, -.15, .5, 1.15, 20),
            Group(.25, .10, -.35, 1.60, 26),
            Group(1.35, -.28, .9, .90, 14),
        )
    val pieces = 13
    return groups.flatMap { c ->
      List(c.count) { n ->
            val w =
                c.size * (.14 + .86 * rng.nextDouble().pow(.8)).let { if (n == 0) .5 * it else it }
            val turn = c.turn + rng.nextDouble(-.22, .22)
            val (ex, dx) = rng.nextDouble(-.05, .05) to rng.nextDouble(-.05, .05)
            val tall = w * rng.nextDouble(.62, .88)
            val tip = rng.nextDouble(-.35, .35)
            val (beat, tone) = rng.nextDouble(2 * PI) to rng.nextDouble()
            val late = rng.nextDouble()
            List(pieces) { j ->
              val u = (j + .5) / pieces + rng.nextDouble(-.03, .03)
              val g = rng.nextDouble()
              val soft = j % 2 == 1
              Role(83.0, 119.0) { s ->
                val f = frame(s)
                fun at(v: Double): Vector3d {
                  val x = v.coerceIn(.0, 1.0)
                  val (o, h) = -cos(PI * x) * w / 2 * (1 + .18 * sin(PI * x)) to sin(PI * x) * tall
                  return f.place(
                      c.e + ex + o * cos(turn) - tip * h * sin(turn),
                      h - .02,
                      c.d + dx + o * sin(turn) + tip * h * cos(turn),
                  )
                }
                val grow = ramp(s, 83 + 4 * late, 87 + 4 * late)
                if (min(u, 1 - u) > .52 * grow) return@Role null
                val run = .5 + .5 * sin(2 * PI * (1.5 * u - .16 * s) + beat)
                val light =
                    (if (soft) .16 + .12 * run else .24 + .70 * run * (.4 + .6 * g)) *
                        (1 - .45 * sin(PI * u)) *
                        (1 - ramp(s, 112 + 4 * late, 114 + 4 * late))
                val half = (if (soft) 1.6 else 1.05) / pieces
                val p = at(u)
                val a = f.see(at(u - half), .30)
                val b = f.see(at(u + half), .30)
                val color =
                    mixColor(
                        mixColor(
                            if (soft) 0xC03A14 else 0xF06A24,
                            if (soft) 0xE87030 else 0xFFB448,
                            run,
                        ),
                        0xFFEBC8,
                        if (tone > .8) .5 else .0,
                    )
                streak(
                    a,
                    b,
                    (if (soft) .075 else .010 + .015 * g) * f.scale(p),
                    Projector.dim(color, if (soft) .50 else 1.0),
                    light * aboveFloor(p.let { f.see(it) }),
                    if (soft) 4.0 else 8.0,
                )
              }
            }
          }
          .flatten()
    }
  }

  /** 縁の外へ広がる、淡い光。 */
  private fun corona(rng: Random) =
      List(260) { i ->
        val around = rng.nextDouble(-1.5, 1.5)
        val (g, late) = rng.nextDouble() to rng.nextDouble()
        val side = rng.nextDouble(-.10, .10)
        val long = .5 + 2.6 * g * g
        val start = rng.nextDouble(.0, .25)
        Role(82.5, 119.0) { s ->
          val f = frame(s)
          val polar = asin(min(1.0, sqrt(max(.0, 1 - (SUN / f.far).pow(2))))) * 1.0
          val a = f.see(f.surface(polar, around, start), 2.6)
          val b = f.see(f.surface(polar * (1 + side), around + side, start + long), 2.6)
          val light =
              (.13 + .07 * g) *
                  ramp(s, 82.5 + 2 * late, 84 + 2 * late) *
                  (1 - ramp(s, 113 + 4 * late, 116 + 4 * late)) *
                  aboveFloor(a)
          streak(
              a,
              b,
              2.2 + 2.6 * g,
              Projector.dim(mixColor(0xFFA050, 0xC85050, g), .24 - .13 * g),
              light,
              2.4,
          )
        }
      }

  private const val GLOBE = 24
  private const val HALO = 30
  private const val FLASH = 96

  /** 遠ざかった太陽を包む光と、大きさくらべの地球、先に届く光の筋。 */
  private fun disk(): List<Role> {
    val rng = Random(5_778)
    val globe =
        List(GLOBE) { i ->
          val turn = rng.nextDouble(PI)
          Role(95.0, 109.5) { s ->
            val f = frame(s)
            val p = f.place(.72, .95, -.62)
            earth(
                f.see(p, -1.2),
                EARTH * f.scale(p),
                i,
                turn,
                ramp(s, 96.0, 98.0) * (1 - ramp(s, 107.0, 109.0)),
            )
          }
        }
    val halo =
        List(HALO) { i ->
          Role(112.0, 129.0) { s ->
            val f = frame(s)
            // 点ほどに縮んだら、面の手前に出して入れ替わる
            val point = f.size < .10
            val at = Vector3f(f.ahead).mul(if (point) 26.4f else 28.6f)
            val wide = 2 * 27 * f.size
            val light = ramp(s, 112.5, 117.0) * (1 - ramp(s, 125.0, 128.5)) * aboveFloor(at)
            // 円い面が見えている間は、外側のにじみだけにする
            if (!point && i > HALO / 2) null
            else orb(at, i, HALO, 2.2 + 2.4 * wide, 0xFFF0C4, 0x8A3410, light)
          }
        }
    val flash =
        List(FLASH) { i ->
          val a = 2 * PI * (i + rng.nextDouble(-.9, .9)) / FLASH
          val g = rng.nextDouble()
          Role(116.5, 123.5) { s ->
            val age = s - 117.0 - 2.4 * g
            val near = .15 + .62 * max(.0, age)
            val far = near + .30 + .5 * g
            val spot = Spot(Vector3f(frame(s).ahead))
            val (p, q) =
                spot.at(near * cos(a), near * sin(a), 25.0) to
                    spot.at(far * cos(a), far * sin(a), 25.0)
            val light = ramp(age, .0, .6) * (1 - ramp(near, 1.5, 2.4)) * (.30 + .45 * g)
            streak(p, q, .10 + .16 * g, mixColor(0xFFF6DC, 0xFFD080, g), light * aboveFloor(q), 9.0)
          }
        }
    return globe + halo + flash
  }

  /** 太陽の半径を [SUN] としたときの、地球の直径。 */
  private const val EARTH = SUN * 12_742 / 695_700

  /** 弧のそばに置いた、同じ縮尺の地球。 */
  private fun earth(at: Vector3f, size: Double, i: Int, turn: Double, on: Double): Swarm.Pose? {
    val p = Vector3f(at).mul((1 - .0008 * i).toFloat())
    return when {
      i < 6 -> haze(p, LEVEL_X, size * 1.5, size * 1.5, turn, 0x1E5A9A, .16 * on)
      i < 14 -> haze(p, LEVEL_X, size, size, i * PI / 16, 0x2A78C8, .80 * on)
      else -> {
        val g = (i - 14) / 10.0
        val spot = Spot(at)
        val (x, y) = .009 * size * sin(9 * g + 1) to .014 * size * (g - .45)
        haze(
            spot.at(x, y, p.length().toDouble() - .03),
            LEVEL_X,
            size * (.30 + .18 * sin(5 * g)),
            size * .12,
            .0,
            if (i % 3 == 0) 0x6CB46A else 0xDCEEFF,
            .55 * on,
        )
      }
    }
  }

  // ---- 嵐とオーロラ

  /** 太陽から押し寄せ、頭上を越えていくガス。地球に近づくほど、緑へ変わる。 */
  private fun wind(rng: Random) =
      List(900) { i ->
        val around = rng.nextDouble(-PI, PI)
        val (phase, g) = rng.nextDouble() to rng.nextDouble()
        val bed = i % 3 == 0
        val rate = rng.nextDouble(.13, .20)
        val sway = rng.nextDouble(2 * PI)
        val source = Spot(Sky.horizontal(180.0, 24.0))
        Role(119.0, 139.0) { s ->
          val x = (phase + rate * (s - 119)) % 1
          val front = .10 * (s - 119.5)
          val psi = .16 + 2.3 * x.pow(1.35)
          if (x > front) return@Role null
          val long = (.10 + .32 * x) * (if (bed) 2.0 else 1.1)
          fun at(d: Double): Vector3f {
            val w = around + .16 * sin(2.4 * d + sway + .2 * s)
            return source.at(d * sin(w), d * cos(w), 26.4 + .5 * g)
          }
          val a = at(psi)
          val b = at(psi + long)
          val end = 1 - ramp(s, 130 + 6 * g, 132 + 6 * g)
          val fade = ramp(x, .02, .15) * (1 - ramp(x, .72, .95)) * end
          val warm = mixColor(0xFF9A4A, 0xD83C5A, Show.clamp(1.3 * x + .3 * (g - .5)))
          val color =
              mixColor(warm, mixColor(0x3FE0A0, 0x9A58D0, g), ramp(s, 125 + 4 * g, 131 + 4 * g))
          streak(
              a,
              b,
              if (bed) .22 + .34 * x else .16 + .30 * x * g,
              Projector.dim(color, if (bed) .55 else 1.0),
              (if (bed) .24 else .34 + .36 * g) * fade * aboveFloor(Vector3f(a).add(b).div(2f)),
              if (bed) 8.0 else 7.0,
          )
        }
      }

  /** 光のカーテン1枚。北への隔たりが [north] から [south] へ、ゆっくり頭上を越える。 */
  private class Curtain(val north: Double, val south: Double, val start: Double, val bend: Double)

  private val CURTAINS =
      listOf(
          Curtain(2.3, .62, 126.7, .0),
          Curtain(1.1, -.28, 127.5, 2.1),
          Curtain(.1, -1.35, 129.0, 4.2),
      )

  /** 夜空に立つ、緑と紫のカーテン。磁力線に沿う細い柱を、ひだのある帯に並べる。 */
  private fun curtains(rng: Random): List<Role> =
      CURTAINS.flatMap { c ->
            List(1150) { i ->
              val kind = i % 5
              val u = rng.nextDouble(-1.0, 1.0)
              val (g, late) = rng.nextDouble() to rng.nextDouble()
              val beat = rng.nextDouble(2 * PI)
              // 下の緑、真ん中の青緑、上の紫、縁の桃色の細い筋
              val low = listOf(.0, -.04, .22, .55, -.05)[kind] + rng.nextDouble(-.06, .06)
              val tall = listOf(.42, .62, .75, .85, .16)[kind] * rng.nextDouble(.75, 1.25)
              val color = listOf(0x38F09A, 0x2FD890, 0x48B8B0, 0x9C4CD0, 0xF070B0)[kind]
              val alpha = listOf(.27, .18, .17, .20, .24)[kind]
              val wide = listOf(.032, .10, .09, .075, .018)[kind]
              Role(126.6, 165.5) { s ->
                val p = kotlin.math.tan(u * 1.33)
                val drift = ramp(s, c.start, 158.0)
                val z = c.north + (c.south - c.north) * drift
                val t = s - 126
                fun foot(q: Double): Vector2d {
                  val fold = .10 * sin(5.1 * q + .45 * t + c.bend) + .05 * sin(11 * q - .7 * t)
                  return Vector2d(
                      q + fold,
                      z + .34 * sin(1.25 * q + .16 * t + c.bend) + .12 * sin(3.3 * q - .25 * t),
                  )
                }
                val q = foot(p)
                val run =
                    Show.clamp(
                        .66 +
                            .18 * sin(4.1 * u - .95 * t + c.bend) +
                            .22 * sin(11 * u + 1.3 * t + beat * .15)
                    )
                val ends = Show.clamp((1 - u * u) * 3)
                val start =
                    ramp(s, c.start + 3 * late + 2 * abs(u), c.start + 4 + 3 * late + 2 * abs(u))
                val stop = 1 - ramp(s, 152 + 9 * late, 155 + 9 * late)
                val h = (.75 + .55 * run) * (.85 + .3 * g)
                fun at(share: Double): Vector3f {
                  val v = share * h
                  return Vector3f(q.x.toFloat(), (1 + v).toFloat(), (-q.y + .20 * v).toFloat())
                }
                val near = at(low)
                val k = 28.2 / near.length()
                val a = near.normalize(28.2f)
                val b = at(low + tall).normalize(28.2f)
                val light = alpha * (.45 + .65 * run) * (.85 + .5 * g * g) * ends * start * stop
                val over = ramp(a.y / 28.2, .78, .97)
                streak(
                    a,
                    b,
                    wide * k * (1 + .8 * over),
                    Projector.dim(color, .62 + .38 * run),
                    light * (1 - .25 * over) * aboveFloor(a),
                    5.0 - 2.4 * over,
                )
              }
            }
          }
          .shuffled(rng)
}
