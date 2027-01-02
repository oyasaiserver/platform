package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 約76年ごとに帰ってくるハレー彗星を、紀元前240年から2061年まで、時代ごとの空と見た目で追う。
 *
 * 現れる方角と、尾が太陽の反対へ伸びることは、軌道の計算と記録に合わせた。明るさ・尾の長さ・色は、時代の気分に合わせた演出。
 */
internal object Halley {
  /** 1910年の尾が、空を渡りきるころ。曲の山場と合わせる。 */
  const val SPAN = 77.0

  /** 時代が替わる時刻。空の向きが大きく変わるので、その間は星を消しておく。 */
  private val TURNS = listOf(31.5, 58.6, 104.5)

  /** 星表の星の濃さ。探査機の場面では、彗星のちりの中にいるので減らす。 */
  fun stars(s: Double): Double {
    val shut = TURNS.maxOf { ramp(s, it - 3.4, it - 1.8) * (1 - ramp(s, it + 1.8, it + 3.4)) }
    val dust = .7 * ramp(s, 108.0, 112.0) * (1 - ramp(s, 125.0, 129.0))
    val tail = .35 * ramp(s, 64.0, 72.0) * (1 - ramp(s, 92.0, 99.0))
    return (1 - shut) * (1 - dust) * (1 - tail)
  }

  /** 彗星の核に隠れる星と、夕焼けに紛れる星を消す。 */
  fun veil(p: Vector3f, s: Double): Double {
    if (s > 131) {
      // 夕焼けの残る低い空では、暗い星から見えにくい
      val low = (1 - ramp(p.y.toDouble(), .04, .30)) * ramp(.6 * -p.x - .4 * p.z, .1, .6)
      return 1 - .8 * low * ramp(s, 133.0, 138.0) * (1 - ramp(s, 163.0, 168.0))
    }
    if (s < 108 || s > 129) return 1.0
    val on = ramp(s, 108.5, 110.0) * (1 - ramp(s, 126.0, 128.0))
    val away = Vector3f(p).angle(NUCLEUS.ahead).toDouble()
    return 1 - on * (1 - ramp(away, .22, .42))
  }

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_758)
    return relay(
            broom(rng),
            needlework(rng),
            span(rng),
            (surface(rng) + jets(rng) + grains(rng)).shuffled(rng),
            (twilight(rng) + homecoming(rng)),
        )
        .map(::listOf) + listOf(journey().map { role -> relay(listOf(role)).single() })
  }

  // ---- 時代をつなぐ光

  /** [start]〜[end] 秒に、[from] から頭上を通って [to] へ渡る。 */
  private class Leg(val start: Double, val end: Double, val from: Vector3f, val to: Vector3f) {
    private val over = Vector3f(from).add(to).add(0f, 1.3f, 0f).normalize()

    fun at(s: Double): Vector3f {
      val u = ramp(s, start, end).toFloat()
      return Vector3f(from)
          .mul((1 - u) * (1 - u))
          .add(Vector3f(over).mul(2 * u * (1 - u)))
          .add(Vector3f(to).mul(u * u))
          .normalize()
    }
  }

  private val LEGS =
      listOf(
          Leg(28.5, 33.5, Sky.horizontal(96.0, 29.0), Sky.horizontal(262.0, 30.0)),
          Leg(56.0, 61.0, Sky.horizontal(268.0, 22.0), Sky.horizontal(82.0, 5.0)),
          Leg(101.5, 107.5, Sky.horizontal(82.0, 5.0), Sky.horizontal(180.0, 40.0)),
          Leg(128.0, 139.5, Sky.horizontal(180.0, 40.0), Sky.horizontal(302.5, 15.0)),
      )

  private const val TRACE = 26

  /** 時代が替わる間、次に彗星が現れる方角へ渡っていく小さな光。暗い間の目印にもなる。 */
  private fun journey(): List<Role> {
    fun leg(s: Double) = LEGS.firstOrNull { s > it.start && s < it.end }
    fun on(l: Leg, s: Double) = ramp(s, l.start, l.start + 1) * (1 - ramp(s, l.end - 1, l.end))
    val head =
        List(18) { i ->
          Role(28.0, 140.0) { s ->
            val l = leg(s) ?: return@Role null
            orb(l.at(s).mul(25.6f), i, 18, 1.7, 0xFFFFFF, 0x6A88C0, on(l, s), .07)
          }
        }
    val trail =
        List(TRACE) { i ->
          Role(28.0, 140.0) { s ->
            val l = leg(s) ?: return@Role null
            val lag = (l.end - l.start) * .011
            val (a, b) = l.at(s - lag * i).mul(25.9f) to l.at(s - lag * (i + 2.2)).mul(25.9f)
            val left = 1 - i / TRACE.toDouble()
            if (a.distance(b) < .05) null
            else
                streak(
                    a,
                    b,
                    .10 + .26 * left,
                    mixColor(0x3A4E90, 0xE4EEFF, left),
                    .6 * left * on(l, s),
                    3.0,
                )
          }
        }
    return head + trail
  }

  // ---- 彗星の形

  /**
   * 天球に沿って伸びる、1本の尾。[head] の向きから、[way] の向きへ [reach] ラジアン。
   *
   * 大円に沿って伸ばすので、どれだけ長くても平面に映したときのようには広がらない。
   */
  private class Tail(head: Vector3f, way: Vector3f, val reach: Double, val bend: Double) {
    val head: Vector3f = Vector3f(head).normalize()
    private val along: Vector3f =
        Vector3f(way).sub(Vector3f(this.head).mul(way.dot(this.head))).normalize()
    private val side: Vector3f = Vector3f(along).cross(this.head)

    /** 根元から [u]（0〜1）、横へ [off] ラジアンの点。 */
    fun at(u: Double, off: Double, radius: Double): Vector3f {
      val a = reach * u
      val b = off + bend * reach * u * u
      return Vector3f(head)
          .mul(cos(a).toFloat())
          .add(Vector3f(along).mul(sin(a).toFloat()))
          .mul(cos(b).toFloat())
          .add(Vector3f(side).mul(sin(b).toFloat()))
          .mul(radius.toFloat())
    }
  }

  /** 真ん中へ寄せて散らした、横の位置（-1〜1）。 */
  private fun across(rng: Random) = List(3) { rng.nextDouble(-1.0, 1.0) }.average() * 1.5

  /** 先へ流れる位置。先端から根元へ戻る間は、送る間隔より長く消しておく。 */
  private fun flow(phase: Double, rate: Double, s: Double): Double? =
      ((phase + rate * s) % 1).takeIf { it in .04..(.96) }?.let { (it - .04) / .92 }

  /** 尾の光の1枚。[u] は根元からの割合、[v] は横の位置。先へ行くほど、薄くする代わりに [rank] で枚数を減らし、色を空へ溶かす。 */
  private fun wisp(
      tail: Tail,
      u: Double,
      v: Double,
      wide: Double,
      long: Double,
      thick: Double,
      radius: Double,
      color: Int,
      light: Double,
      slim: Double,
  ): Swarm.Pose? {
    val a = tail.at(max(.0, u - long / 2), v * wide, radius)
    val b = tail.at(min(1.05, u + long / 2), v * wide, radius)
    return streak(a, b, thick, color, light * aboveFloor(Vector3f(a).add(b).div(2f)), slim)
  }

  private const val HEAD = 36

  /** 頭の丸いにじみ。 */
  private fun head(
      from: Double,
      to: Double,
      size: Double,
      core: Int,
      rim: Int,
      on: (Double) -> Double,
      at: (Double) -> Vector3f,
  ) =
      List(HEAD) { i ->
        Role(from, to) { s ->
          val p = Vector3f(at(s)).mul(26.2f)
          val light = on(s)
          orb(p, i, HEAD, size * (.3 + .7 * light), core, rim, light * aboveFloor(p), .05)
        }
      }

  // ---- 紀元前240年　古代中国

  /** 東の空に立つ、飾り気のない箒。 */
  private fun broom(rng: Random): List<Role> {
    fun on(s: Double) = ramp(s, 3.0, 8.0) * (1 - ramp(s, 26.0, 29.5))
    // 夜明け前の東から、空がめぐるのに合わせて昇る
    val azimuth = Curve(.0 to 84.0, 30.0 to 97.0)
    val height = Curve(.0 to 21.0, 30.0 to 29.0)
    fun tail(s: Double) =
        Tail(
            Sky.horizontal(azimuth(s), height(s)),
            Vector3f(.10f, 1f, .42f),
            .30 + .52 * ramp(s, 4.0, 17.0),
            .05,
        )
    val straws =
        List(1250) { i ->
          val bed = i % 5 == 0
          val (phase, g, rank) = Triple(rng.nextDouble(), rng.nextDouble(), rng.nextDouble())
          val rate = rng.nextDouble(.010, .022)
          // 箒の穂のように、何本かの束に分かれて開く
          val tuft = rng.nextInt(9)
          val v = if (bed) across(rng) else (tuft - 4) / 4.4 + .11 * across(rng)
          val long = if (bed) rng.nextDouble(.20, .34) else rng.nextDouble(.09, .30)
          Role(2.5, 30.0) { s ->
            val u = flow(phase, rate, s) ?: return@Role null
            if (rank > 1.15 - .75 * u) return@Role null
            val t = tail(s)
            val wide = .010 + .17 * u.pow(1.15) * t.reach / .8
            val color =
                mixColor(
                    mixColor(0xFFF6DC, 0xE8C890, min(1.0, 1.5 * u)),
                    0x6A5A58,
                    ramp(u, .45, 1.0),
                )
            val late = on(s - 1.5 * rank)
            wisp(
                t,
                u,
                v,
                wide,
                long,
                if (bed) .35 + 2.6 * u else .07 + .22 * g * (.4 + u),
                if (bed) 27.2 else 26.8 - .3 * g,
                Projector.dim(color, (if (bed) .36 else .62 + .38 * g) * (1 - .55 * u)),
                (if (bed) .18 else .26 + .36 * g * (1 - .5 * u)) * late,
                if (bed) 2.4 else 7.0,
            )
          }
        }
    return head(2.5, 30.5, 2.6, 0xFFFFF4, 0xB89060, ::on) { tail(it).head } + straws
  }

  // ---- 1066年　中世ヨーロッパ

  private val WOOL = listOf(0xC8502E, 0xE0A038, 0x5E8A78, 0xF0DDB0, 0x9A3A30, 0x3E6A8C)

  /** 西の空いっぱいに裂けた大彗星。毛糸で縫ったような、短い針目の色を重ねる。 */
  private fun needlework(rng: Random): List<Role> {
    fun on(s: Double) = ramp(s, 32.0, 36.5) * (1 - ramp(s, 54.0, 57.5))
    val azimuth = Curve(30.0 to 262.0, 58.0 to 268.0)
    val height = Curve(30.0 to 30.0, 58.0 to 22.0)
    // 太陽は北西の地平線の下。尾は、その反対の南東の高い空へ
    fun tail(s: Double) =
        Tail(
            Sky.horizontal(azimuth(s), height(s)),
            Vector3f(.45f, .9f, .62f),
            .35 + .85 * ramp(s, 33.0, 45.0),
            -.07,
        )
    val stitches =
        List(2000) { i ->
          val bed = i % 6 == 0
          val (g, rank) = rng.nextDouble() to rng.nextDouble()
          val (phase, rate) = rng.nextDouble() to rng.nextDouble(.004, .010)
          // 色糸ごとの帯。幅と縁は不揃いにする
          val lane = rng.nextDouble(-1.0, 1.0)
          val thread = WOOL[((lane + 1) * 4.2 + .9 * sin(9 * lane)).toInt().mod(WOOL.size)]
          val long = if (bed) rng.nextDouble(.16, .30) else rng.nextDouble(.035, .10)
          Role(31.5, 58.0) { s ->
            val u = flow(phase, rate, s) ?: return@Role null
            if (rank > 1.2 - .7 * u) return@Role null
            val t = tail(s)
            val curl = .05 * sin(8 * u + 5 * lane - .35 * s)
            val wide = .014 + .21 * u.pow(.85) * t.reach / 1.2
            val late = on(s - 1.6 * rank)
            val color =
                mixColor(mixColor(0xFFF4D8, thread, ramp(u, .0, .16)), 0x2A1C24, ramp(u, .55, 1.1))
            wisp(
                t,
                u,
                lane + curl,
                wide,
                long,
                if (bed) .4 + 2.4 * u else .13 + .16 * g,
                if (bed) 27.3 else 26.8 - .4 * g,
                Projector.dim(color, if (bed) .34 else .66 + .34 * g),
                (if (bed) .19 else .44 + .26 * g) * late,
                if (bed) 2.4 else 4.6,
            )
          }
        }
    return head(31.5, 58.2, 3.4, 0xFFFBE8, 0xC06028, ::on) { tail(it).head } + stitches
  }

  // ---- 1910年　空を渡る尾

  /** 東の地平線から頭上を越え、西の空まで届く尾。 */
  private fun span(rng: Random): List<Role> {
    // 東の低い空に頭があり、尾は南寄りの頭上を越えて西へ
    val root = Sky.horizontal(82.0, 3.0)
    val grow = Curve(59.0 to .25, 68.0 to 1.30, SPAN to 2.45, 92.0 to 2.60, 104.0 to 2.60)
    fun tail(s: Double) = Tail(root, Vector3f(-.12f, 1f, .36f), grow(s), .025)
    fun on(s: Double) = ramp(s, 59.0, 63.0) * (1 - ramp(s, 97.0, 102.5))
    /** 尾の幅。頭上では近くを通るので、広く見える。 */
    fun spread(u: Double, t: Tail) = .02 + .30 * sin(min(PI / 2, 2.0 * u * t.reach / 2.6)).pow(1.2)
    val body =
        List(3300) { i ->
          val kind = if (i % 7 < 2) 0 else if (i % 7 < 5) 1 else 2
          val (phase, g, rank) = Triple(rng.nextDouble(), rng.nextDouble(), rng.nextDouble())
          val rate = rng.nextDouble(.006, .012) * if (kind == 2) 1.6 else 1.0
          val v = across(rng) * if (kind == 0) .85 else 1.15
          val long = listOf(.15, .075, .07)[kind] * rng.nextDouble(.6, 1.4)
          val wave = rng.nextDouble(2 * PI)
          Role(58.9, 103.5) { s ->
            val u = flow(phase, rate, s) ?: return@Role null
            if (rank > 1.25 - .55 * u) return@Role null
            val t = tail(s)
            // 太陽風にあおられた、ゆるい波とむら
            val sway =
                .06 * sin(5 * u - .22 * s + .8 * v) +
                    .05 * sin(13 * u - .5 * s + wave) * (kind / 2.0)
            val knots = .5 + .5 * sin(15 * u - .55 * s + 2.2 * sin(3 * v + 1))
            val middle = 1 - min(1.0, abs(v)).pow(1.6)
            val blue = mixColor(0xCFE6FF, 0x5C8CD0, ramp(abs(v), .1, .9))
            val color =
                mixColor(mixColor(0xFFF8E4, blue, ramp(u, .0, .35)), 0x2A3E78, ramp(u, .6, 1.1))
            val bright = (.40 + .46 * middle + .26 * knots) * (1 - .45 * ramp(u, .5, 1.0))
            val late = on(s - 2.0 * rank)
            wisp(
                t,
                u,
                v + sway,
                spread(u, t),
                long,
                listOf(3.6 * (.35 + .65 * u), .30 + .55 * g, .07 + .10 * g)[kind],
                listOf(27.9, 27.2, 26.7)[kind] - .3 * g,
                Projector.dim(color, bright * listOf(.50, .88, 1.0)[kind]),
                listOf(.16, .17 + .09 * g, .22 + .36 * g * knots)[kind] * late,
                listOf(1.9, 4.5, 11.0)[kind],
            )
          }
        }
    return head(58.9, 103.0, 4.6, 0xFFFFFF, 0x86A8D8, ::on) { Sky.horizontal(82.0, 5.0) } + body
  }

  // ---- 1986年　核

  private val NUCLEUS = Spot(Sky.horizontal(180.0, 40.0))

  /** 核の中心までの隔たり。探査機が近づき、脇を過ぎていく。 */
  private val distance =
      Curve(106.0 to 260.0, 109.0 to 62.0, 113.0 to 27.0, 120.0 to 21.0, 126.0 to 24.0)
  private val turn = Curve(106.0 to -.45, 126.0 to .55)

  /** 太陽の向き（画面の右・上・手前）。左上から照らす。 */
  private val SUN = Vector3d(-.76, .62, .18).normalize()

  private class Frame(val s: Double) {
    val near = distance(s)
    private val spin = turn(s)

    /** 核の上の点を、画面の右・上・手前へ回す。 */
    fun spin(p: Vector3d): Vector3d = Vector3d(p).rotateX(.35).rotateY(spin).rotateZ(.38)

    /** 画面の右・上・手前の点を、天球へ写す。 */
    fun see(p: Vector3d, radius: Double): Vector3f {
      val d = near - p.z
      return NUCLEUS.at(kotlin.math.atan2(p.x, d), kotlin.math.atan2(p.y, d), radius)
    }

    fun scale(p: Vector3d, radius: Double) = radius / max(1.0, near - p.z)
  }

  @Volatile private var last: Frame? = null

  private fun frame(s: Double): Frame = last?.takeIf { it.s == s } ?: Frame(s).also { last = it }

  /** くびれのある核の、芯の上 [x]（-1〜1）での太さ。長いほうの半径を7.5とする。 */
  private fun girth(x: Double): Double {
    val a = 3.9 * sqrt(max(.0, 1 - ((x + .46) / .56).pow(2)))
    val b = 3.3 * sqrt(max(.0, 1 - ((x - .50) / .52).pow(2)))
    return max(max(a, b), 2.75 * sqrt(max(.0, 1 - (x / .86).pow(2))))
  }

  /** でこぼこした表面の点。 */
  private fun skin(x: Double, angle: Double): Vector3d {
    val r = girth(x) * (1 + .07 * sin(3 * angle + 5 * x) + .05 * sin(5 * angle - 9 * x + 1))
    return Vector3d(7.5 * x, r * cos(angle), r * sin(angle))
  }

  private fun seen(s: Double) = ramp(s, 107.0, 109.5)

  private fun gone(s: Double) = 1 - ramp(s, 125.0, 128.0)

  /** 炭より黒い核。ほとんど光らず、太陽の側の縁だけがかすかに見える。 */
  private fun surface(rng: Random): List<Role> {
    fun spot(): Pair<Double, Double> =
        generateSequence { rng.nextDouble(-.99, .99) to rng.nextDouble(.0, 4.2) }
            .first { (x, r) -> r < girth(x) + .5 }
            .first to rng.nextDouble(2 * PI)
    return List(2300) { i ->
      val (x, angle) = spot()
      val p = skin(x, angle)
      val n =
          Vector3d(skin(min(.999, x + .02), angle))
              .sub(skin(max(-.999, x - .02), angle))
              .cross(Vector3d(skin(x, angle + .04)).sub(skin(x, angle - .04)))
              .normalize()
              .let { if (it.y * p.y + it.z * p.z < 0) it.negate() else it }
      val (g, tilt) = rng.nextDouble() to rng.nextDouble(PI)
      val fine = i % 3 == 0
      val size = if (fine) rng.nextDouble(.35, .8) else rng.nextDouble(.9, 1.4)
      val late = rng.nextDouble()
      Role(106.5, 128.6) { s ->
        val f = frame(s)
        val m = f.spin(n)
        if (m.z < .02) return@Role null
        val q = f.spin(p)
        val day = max(.0, m.dot(SUN))
        val crag = .5 + .5 * sin(2.3 * p.x + 3 * sin(1.7 * p.y)) * sin(2.9 * p.z + 1)
        val heat = .02 + 1.15 * day.pow(1.6) * (.45 + .55 * crag) + .04 * g
        val color = mixColor(0x08070B, 0xA88E74, heat)
        val r = 25.4 - .05 * q.z - if (fine) .12 else .0
        val at = f.see(q, r)
        val k = f.scale(q, r) * size
        val light = (if (fine) .62 else .88) * min(seen(s - .5 * late), gone(s - .8 * late))
        if (light < Swarm.FAINTEST) return@Role null
        // 縁では輪郭に沿って薄くつぶす
        val out =
            Vector3f(NUCLEUS.right).mul(m.x.toFloat()).add(Vector3f(NUCLEUS.up).mul(m.y.toFloat()))
        val rim = Vector3f(out).cross(at)
        val flat = m.z.coerceIn(.16, 1.0)
        val (along, turning) =
            if (rim.lengthSquared() < 1e-6) LEVEL_X to tilt else rim to tilt * flat
        Swarm.Pose(
            Cut.ellipse(1.5 * k, 1.5 * k * flat, if (flat < .6) .0 else turning)
                .at(at, Sky.facing(at, along)),
            Swarm.argb(color, light),
        )
      }
    }
  }

  /** 太陽に照らされた所から噴き出す、ちりとガス。まわりを包む淡い光も作る。 */
  private fun jets(rng: Random): List<Role> {
    class Vent(val x: Double, val y: Double, val way: Double, val open: Double, val power: Double)
    val vents =
        listOf(
            Vent(-5.0, 1.8, 2.62, .15, 1.0),
            Vent(-2.2, 2.0, 2.20, .11, .85),
            Vent(-6.3, -.6, 3.02, .12, .75),
            Vent(1.6, 1.9, 1.92, .10, .6),
            Vent(4.2, 2.7, 2.35, .08, .45),
        )
    val streams =
        List(1700) { i ->
          val vent = vents[listOf(0, 0, 0, 1, 1, 2, 2, 3, 4)[i % 9]]
          val bed = i % 3 == 0
          val (phase, g) = rng.nextDouble() to rng.nextDouble()
          val rate = rng.nextDouble(.05, .10)
          val v = across(rng)
          val side = rng.nextDouble(-.8, .8)
          Role(107.0, 128.3) { s ->
            val u = flow(phase, rate, s) ?: return@Role null
            val f = frame(s)
            val from = f.spin(Vector3d(vent.x, vent.y, 1.2))
            val reach = 17.0 * vent.power.pow(.5)
            fun at(d: Double): Vector3d {
              val a = vent.way + .10 * sin(.25 * s) + v * vent.open * (1.1 + 1.6 * d) + .10 * d * d
              return Vector3d(from).add(reach * d * cos(a), reach * d * sin(a), side * 2 * d)
            }
            val long = (if (bed) .18 else .06 + .16 * g) * (1 + u)
            val r = (if (bed) 26.4 else 26.0) - .2 * g
            val a = f.see(at(u), r)
            val b = f.see(at(u + long), r)
            val fade = (1 - ramp(u, .10, .95)) * min(seen(s - 1.2 * g), gone(s - .8 * g))
            val color =
                mixColor(mixColor(0xFFF6E2, 0xB8CCE8, ramp(u, .0, .6)), 0x3A4A78, ramp(u, .4, 1.0))
            val k = f.scale(from, r)
            streak(
                a,
                b,
                (if (bed) .6 + 3.6 * u else .07 + .20 * g * (.3 + u)) * k,
                Projector.dim(color, (if (bed) .40 else .82) * (1 - .5 * u)),
                (if (bed) .17 else .20 + .34 * g * vent.power) *
                    (if (bed) min(1.0, 1.6 * fade) else fade),
                if (bed) 2.6 else 9.0,
            )
          }
        }
    // 核の影が浮かぶ、ちりの明るみ
    val coma =
        List(230) { i ->
          val a = rng.nextDouble(2 * PI)
          val d = sqrt(rng.nextDouble())
          val (long, wide) = rng.nextDouble(7.0, 11.0) to rng.nextDouble(5.0, 8.0)
          val (tilt, late) = rng.nextDouble(PI) to rng.nextDouble()
          Role(106.8, 128.6) { s ->
            val size = ramp(s, 106.5, 114.0)
            val (x, y) = (-.13 + .55 * d * cos(a) * size) to (.08 + .42 * d * sin(a) * size)
            val at = NUCLEUS.at(x, y, 27.8 + .004 * i)
            val glow = (1 - d).pow(.8)
            val color = Projector.dim(mixColor(0x24304E, 0x7A86A0, glow), .34 + .66 * glow)
            val light = .15 * min(seen(s - 1.5 * late), gone(s - .8 * late)) * aboveFloor(at)
            haze(at, LEVEL_X, long * (.4 + .6 * size), wide * (.4 + .6 * size), tilt, color, light)
          }
        }
    return streams + coma
  }

  /** 探査機のまわりを飛び去る、ちりの粒。 */
  private fun grains(rng: Random) =
      List(330) {
        val around = rng.nextDouble(2 * PI)
        val (phase, g) = rng.nextDouble() to rng.nextDouble()
        val rate = rng.nextDouble(.16, .30)
        Role(109.0, 126.5) { s ->
          val u = flow(phase, rate, s) ?: return@Role null
          val d = .30 + 1.9 * u.pow(1.9)
          val long = .02 + .22 * u * u
          fun at(x: Double) = NUCLEUS.at(x * cos(around), x * sin(around), 24.6)
          val b = at(d + long)
          val light =
              (.20 + .35 * g) *
                  ramp(u, .0, .2) *
                  (1 - ramp(u, .8, 1.0)) *
                  ramp(s, 109.5, 112.0) *
                  (1 - ramp(s, 123.0, 126.0)) *
                  aboveFloor(b)
          streak(at(d), b, .05 + .09 * u, mixColor(0xBCD0F0, 0xFFE8C8, g), light, 6.0)
        }
      }

  // ---- 2061年　夏の夕空

  /** 日が沈んだばかりの、北西の地平線。 */
  private fun twilight(rng: Random): List<Role> {
    val sky =
        Palette(
            -.04 to 0xE88A4A,
            .05 to 0xC86A50,
            .14 to 0x84506E,
            .27 to 0x3C3A6C,
            .46 to 0x141C40,
            .62 to 0x070A1A,
        )
    val picks = ArrayList<Pair<Double, Double>>()
    repeat(700) {
      picks +=
          List(8) { rng.nextDouble(-1.9, 1.9) to -.08 + .68 * rng.nextDouble().pow(1.35) }
              .maxBy { (x, y) ->
                picks.minOfOrNull { (a, b) -> kotlin.math.hypot(a - x, 2.2 * (b - y)) } ?: .0
              }
    }
    return picks.map { (x, y) ->
      val at = Sky.horizontal(304 + Math.toDegrees(x), Math.toDegrees(y)).mul(29.2f)
      val level = Vector3f(0f, 1f, 0f).cross(at)
      val (long, g) = rng.nextDouble(17.0, 27.0) to rng.nextDouble()
      val late = rng.nextDouble()
      // 太陽の沈んだあたりから離れるほど暗い
      val side = (1 - ramp(abs(x), .1, 1.75))
      Role(131.0, 172.3) { s ->
        val day = ramp(s, 131.5 + 2 * late, 137.0 + 2 * late) * (1 - .35 * ramp(s, 142.0, 160.0))
        val end = 1 - ramp(s, 164.0, 169.0)
        val bright = side * day * end
        if (bright < .05) return@Role null
        val half = Vector3f(level).normalize((long / 2).toFloat())
        streak(
            Vector3f(at).sub(half),
            Vector3f(at).add(half),
            3.4 + 6.5 * y + g,
            Projector.dim(sky(y), bright * ramp(at.y.toDouble(), -3.6, -1.0)),
            .28,
            2.6,
        )
      }
    }
  }

  /** 北西の低い空に帰ってきた彗星。青いイオンの尾はまっすぐ、淡い金のちりの尾はゆるく曲がる。 */
  private fun homecoming(rng: Random): List<Role> {
    val azimuth = Curve(132.0 to 302.0, 172.0 to 305.0)
    val height = Curve(132.0 to 15.5, 172.0 to 10.5)
    fun on(s: Double) = ramp(s, 138.5, 143.0) * (1 - ramp(s, 165.0, 170.5))
    val grow = Curve(138.0 to .18, 146.0 to .46, 158.0 to .92, 172.0 to .96)
    fun tail(s: Double, ion: Boolean): Tail {
      val at = Sky.horizontal(azimuth(s), height(s))
      // 太陽は、ほぼ真下の地平線の下にある
      return if (ion) Tail(at, Vector3f(.06f, 1f, -.02f), grow(s), .0)
      else Tail(at, Vector3f(-.10f, 1f, .06f), grow(s) * .80, -.38)
    }
    val tails =
        List(2600) { i ->
          val ion = i % 5 < 2
          val bed = i % 4 == 0
          val (phase, g, rank) = Triple(rng.nextDouble(), rng.nextDouble(), rng.nextDouble())
          val rate = if (ion) rng.nextDouble(.014, .028) else rng.nextDouble(.006, .012)
          val v = across(rng)
          val long = if (bed) rng.nextDouble(.14, .26) else rng.nextDouble(.05, .20)
          Role(138.0, 172.2) { s ->
            val u = flow(phase, rate, s) ?: return@Role null
            if (rank > (1.2 - .75 * u) * (.35 + .65 * min(1.0, grow(s) / .5))) return@Role null
            val t = tail(s, ion)
            val late =
                ramp(s, 138.5 + 1.5 * rank, 141 + 1.5 * rank) *
                    (1 - ramp(s, 163 + 5 * rank, 166 + 5 * rank))
            val wide = if (ion) .006 + .035 * u else .008 + .150 * u.pow(1.1)
            val color =
                if (ion)
                    mixColor(
                        mixColor(0xE8FFFA, 0x62B0FF, ramp(u, .0, .2)),
                        0x1E3A88,
                        ramp(u, .45, 1.1),
                    )
                else
                    mixColor(
                        mixColor(0xFFFCEC, 0xFFD69A, ramp(u, .0, .3)),
                        0x6A4650,
                        ramp(u, .45, 1.1),
                    )
            wisp(
                t,
                u,
                v,
                wide,
                long,
                if (bed) .22 + (if (ion) .9 else 2.4) * u else .05 + .14 * g,
                (if (ion) 26.7 else 27.0) - .2 * g,
                Projector.dim(color, (if (bed) .46 else .70 + .30 * g) * (1 - .35 * u)),
                (if (bed) .18 else .22 + .36 * g * (1 - .4 * u)) * late,
                if (bed) 2.6 else 8.0,
            )
          }
        }
    return head(138.0, 172.0, 2.8, 0xFFFFFF, 0x7AB8A8, ::on) { tail(it, true).head } + tails
  }
}
