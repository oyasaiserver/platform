package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random
import org.joml.Quaternionf
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 天の川銀河を6600万年ぶん逆に回し、白亜紀の終わりの夜空へ降りる。
 *
 * 当時の星の並びは復元できないので、星空は乱数で作った想像のもの。落ちてくる天体の尾と、近づく速さも演出。
 */
internal object CretaceousSky {
  /** 衝突の閃光が走る時刻と、塵が晴れ始める時刻。曲の最後の一打と、そのあとの静けさに合わせる。 */
  const val FLASH = 115.4
  const val CLEARING = 130.0

  /** 太陽系が銀河の中心を回る円の半径。銀河の円盤の半径を1とする。 */
  private const val ORBIT = .52

  /** 6600万年で太陽系が回る角度。1周を約2億3千万年とした。 */
  private val REWIND = Math.toRadians(103.0)

  /** さかのぼった割合（0〜1）。 */
  private fun rewound(s: Double) = ramp(s, 15.0, 38.0)

  fun stars(s: Double) = 1 - ramp(s, 6.0, 11.0) + ramp(s, CLEARING + 2, 145.0)

  fun sky(s: Double) = 1 - ramp(s, 3.0, 8.0) + ramp(s, 143.0, 153.0)

  // ---- 時刻ごとの姿

  private val FAR = Curve(8.0 to 1.90, 24.0 to 1.28, 35.0 to 1.06, 47.0 to ORBIT)
  private val HIGH = Curve(8.0 to 66.0, 33.0 to 60.0, 47.0 to 1.5)
  private val ROLL = Curve(8.0 to 10.0, 33.0 to 18.0, 47.0 to 40.0)

  /** 太昔の星空の回り。夜ごとの早回しの間は速い。 */
  private val TURN = Curve(40.0 to .0, 66.0 to .9, 114.0 to 4.0)

  /** 天体を包むコマの、見かけの半径（度）。 */
  private val COMA =
      Curve(
          62.0 to .12,
          70.0 to .32,
          80.0 to 1.0,
          90.0 to 2.4,
          100.0 to 5.2,
          108.0 to 9.5,
          113.0 to 18.0,
          116.0 to 32.0,
      )

  /** 尾の長さ（度）。 */
  private val TAIL =
      Curve(70.0 to 1.0, 78.0 to 9.0, 88.0 to 30.0, 98.0 to 58.0, 108.0 to 88.0, 116.0 to 112.0)
  private val AZIMUTH = Curve(60.0 to 222.0, 90.0 to 208.0, 116.0 to 188.0)
  private val ALTITUDE = Curve(60.0 to 31.0, 90.0 to 39.0, 116.0 to 55.0)

  /** 夜と夜の間に、空がいちど沈む。 */
  private fun night(s: Double) =
      1 - .50 * listOf(74.0, 83.5, 93.0, 102.5).maxOf { bell(s, it, 1.5) }

  class Frame(val s: Double) {
    val rewound = rewound(s)
    val galaxy = s in 9.0..51.0

    /** 円盤の模様が回った角度。太陽系は、模様よりも少し速く回る。 */
    val turned = .86 * REWIND * rewound
    val sun = Math.toRadians(-60.0) + REWIND * rewound
    val sight: Sight? =
        if (!galaxy) null
        else
            Sight.toward(
                Sight.from(FAR(s), Math.toDegrees(sun) - 25 * (1 - ramp(s, 24.0, 47.0)), HIGH(s)),
                Sky.horizontal(182.0, 55.0),
                Math.toRadians(ROLL(s)),
            )
    val lit = ramp(s, 9.0, 14.5) * (1 - ramp(s, 43.0, 50.0))

    val ancient = s in 42.0..FLASH + .9
    val grown = ramp(s, 43.0, 53.0)
    val night = night(s)

    /** 天体の光にかすまず、まだ見えている星の割合。 */
    val left = 1 - .55 * ramp(s, 106.0, 111.0)

    /** 天体のまぶしさに埋もれる前の、淡い光の残り。閃光の前に消しておく。 */
    val faint = 1 - ramp(s, 110.0, 114.8)
    private val turn: Quaternionf = Sky.rotation(TURN(s), 35.0)

    fun turn(d: Vector3f) = Vector3d(turn.transform(Vector3f(d)))

    val head = Firmament.toward(AZIMUTH(s), ALTITUDE(s))

    /** 尾の先が向かう空。 */
    val tip = Firmament.toward(42.0, 58.0)
    val coma = Math.toRadians(COMA(s))
    val tail = Math.toRadians(TAIL(s))
    val near = s in 62.0..FLASH + .9

    /** 向き [d] の光の色に、広がってくる閃光の白を足す。 */
    fun wash(color: Int, lead: Double = .25): Int {
      // 奥の幕は一斉に、手前の板は順に送る。少し先回りし、幕より暗い板が影になって残らないようにする
      val on = flash(s + lead)
      if (on <= 0) return color
      val (own, back) = mixColor(color, 0xFFFFFF, on) to mixColor(NIGHT, 0xFFFFFF, on)
      return listOf(16, 8, 0).fold(0) { sum, shift ->
        sum or (max(own shr shift and 255, back shr shift and 255) shl shift)
      }
    }
  }

  /** 閃光の強さ（0〜1）。向きで時刻をずらすと、幕の継ぎ目が格子に見えるので、全天を一度に光らせる。 */
  private fun flash(s: Double) = ramp(s, FLASH, FLASH + .6)

  private val frames = Memo(::Frame)

  // 奥から、天の川・星・天体・閃光と塵の順に並べる
  private const val CURTAIN = 29.2
  private const val BAND = 28.0
  private const val STARS = 26.2
  private const val WAKE = 25.4
  private const val BODY = 24.4
  private const val ASH = 27.0

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(66_000_000)
    val first = galaxy(rng).shuffled(rng)
    val second = (wake(rng) + jets(rng)).shuffled(rng)
    val early = band(rng) + stars(rng)
    val late = veils(rng) + embers(rng)
    fun both(a: List<(Frame) -> Swarm.Pose?>, b: List<(Frame) -> Swarm.Pose?>, at: Double) =
        List(max(a.size, b.size)) { i ->
          val (x, y) = a.getOrNull(i) to b.getOrNull(i)
          fun(f: Frame) = if (f.s < at) x?.invoke(f) else y?.invoke(f)
        }
    fun part(f: (Frame) -> Swarm.Pose?) = Swarm.Part { f(frames(it.t * 60)) }
    // 閃光の幕と天体のにじみは、同じ tick に送る。ずれると、明るくなる途中で1枚ずつの形が見える
    return listOf((curtain(rng) + coma(rng)).map(::part)) +
        (both(first, second, 56.0) + both(early, late, 117.5)).map { listOf(part(it)) }
  }

  // ---- 天の川銀河

  private val ARMS =
      Palette(.0 to 0xFFE2B4, .16 to 0xF3C898, .32 to 0xB9AFC0, .6 to 0x8FA6DC, 1.0 to 0x5F78BE)

  /** 渦の腕の、どれだけ真ん中にいるか（0〜1）。 */
  private fun arm(r: Double, t: Double): Double {
    fun near(arms: Int): Double {
      val off = (t - ln(r)) * arms / (2 * PI)
      return 2 * abs(off - Math.round(off))
    }
    // 太い2本と、そのあいだの淡い2本
    return max(exp(-(near(2) / .27).pow(2)), .5 * exp(-(near(4) / .38).pow(2)))
  }

  /** 腕の巻き方。 */
  private fun ln(r: Double) = kotlin.math.ln(max(.05, r) / .2) / tan(Math.toRadians(19.0))

  private fun galaxy(rng: Random): List<(Frame) -> Swarm.Pose?> {
    fun piece(
        r: Double,
        t: Double,
        high: Double,
        size: Double,
        slim: Double,
        color: Int,
        alpha: Double,
        layer: Double,
        soft: Boolean,
    ): (Frame) -> Swarm.Pose? {
      val (rank, turn) = rng.nextDouble() to rng.nextDouble(PI)
      return fun(f: Frame): Swarm.Pose? {
        val sight = f.sight ?: return null
        // 濃さは変えず、色を空の暗さから持ち上げる
        val lit = ramp(1.5 * f.lit - .5 * rank, .0, 1.0)
        if (lit < .03) return null
        val a = t + f.turned
        val p = Vector3d(r * cos(a), r * sin(a), high)
        val away = p.distance(sight.eye)
        // すぐそばを通るものは、空を覆ってしまう前に消す
        if (away < (if (layer < 1.5) 8.5 else 3.4) * size) return null
        val d = sight.look(p)
        // 星や星雲は、近づいても空を覆う板にはしない
        val wide = min(size / away, if (layer < 1.5) 1.0 else if (soft) .016 else .010)
        val floor = aboveFloor(Vector3f(d).mul(BAND.toFloat()))
        val along = sight.look(Vector3d(p).add(-.02 * sin(a), .02 * cos(a), .0)).sub(d)
        if (along.lengthSquared() < 1e-12) return null
        val far = BAND - layer
        return if (soft)
            puff(d, along, wide, wide * slim, turn, far, mixColor(NIGHT, color, lit), alpha * floor)
        else stroke(d, along, wide, wide * slim, far, mixColor(NIGHT, color, lit), alpha * floor)
      }
    }
    val beds =
        List(1200) { i ->
          // 奥には広く暗い板、手前には腕に沿った明るい板
          val front = i >= 350
          var r: Double
          var t: Double
          do {
            r = 1.02 * rng.nextDouble().pow(.62)
            t = rng.nextDouble(2 * PI)
          } while (front && rng.nextDouble() > arm(r, t).pow(1.5))
          val dust = Firmament.cloud(7 * r * cos(t) + 9, 7 * r * sin(t), 1.0)
          val fade = (1 - r / 1.06).coerceAtLeast(.0).pow(.8)
          val light =
              (if (front)
                  .02 + .72 * fade * (.55 + .7 * dust) * arm(r, t).pow(1.3) * ramp(r, .0, .45)
              else .03 + .24 * fade * dust)
          piece(
              r,
              t,
              .012 * rng.middling(),
              (if (front) rng.nextDouble(.09, .17) else rng.nextDouble(.14, .26)) * (.25 + 1.0 * r),
              rng.nextDouble(.4, .75),
              tone(ARMS(r), light),
              rng.nextDouble(.131, .165),
              if (front) .5 + .4 * rng.nextDouble() else .3 * rng.nextDouble(),
              true,
          )
        }
    val bulge =
        List(230) { i ->
          val u = i / 230.0
          val p =
              Vector3d(rng.middling() * 1.5, rng.middling() * .72, rng.middling() * .5)
                  .mul(.19 * (1.15 - u))
          val (r, t) = sqrt(p.x * p.x + p.y * p.y) to kotlin.math.atan2(p.y, p.x) + .5
          piece(
              r,
              t,
              p.z,
              rng.nextDouble(.07, .14) * (.95 - .35 * u),
              rng.nextDouble(.6, .95),
              tone(0xFFDFAE, (.1 + .9 * u.pow(.8)) * exp(-(r / .15).pow(2))),
              rng.nextDouble(.15, .22),
              1.0 + .4 * u,
              true,
          )
        }
    val knots =
        List(900) {
          var r: Double
          var t: Double
          do {
            r = .14 + .88 * rng.nextDouble().pow(.75)
            t = rng.nextDouble(2 * PI)
          } while (rng.nextDouble() > arm(r, t).pow(1.6) + .05)
          val pink = rng.nextDouble() < .09
          val size =
              if (pink) rng.nextDouble(.006, .012) else .005 + .016 * rng.nextDouble().pow(2.5)
          piece(
              r,
              t,
              .008 * rng.middling(),
              size * rng.nextDouble(1.0, 2.4),
              rng.nextDouble(.35, .9),
              if (pink) 0xE87C9C
              else tone(mixColor(ARMS(r), 0xEAF2FF, rng.nextDouble(.75)), rng.nextDouble(.6, 1.05)),
              rng.nextDouble(.22, .80) * (1 - .45 * r),
              1.6 + .4 * rng.nextDouble(),
              pink,
          )
        }
    // 腕の内側の縁に沿う、暗い塵の筋
    val lanes =
        List(210) {
          val r = rng.nextDouble(.20, .86)
          val t = ln(r) + PI / 2 * rng.nextInt(4) + PI / 2 * rng.nextDouble(.15, .24)
          piece(
              r,
              t,
              .0,
              rng.nextDouble(.05, .12),
              rng.nextDouble(.10, .22),
              0x120C0E,
              rng.nextDouble(.16, .34),
              1.5,
              false,
          )
        }
    return beds + bulge + knots + lanes + marker(rng)
  }

  /** 太陽系の場所。金色の光と、通ってきた道に残る淡いにじみ。 */
  private fun marker(rng: Random): List<(Frame) -> Swarm.Pose?> {
    val light =
        List(36) { i ->
          val grow = 1 - (i / 6) / 5.0
          fun(f: Frame): Swarm.Pose? {
            val sight = f.sight ?: return null
            val on = ramp(f.s, 14.0, 17.0) * (1 - ramp(f.s, 40.0, 44.0))
            if (on < .1 + .8 * grow) return null
            val d = sight.look(Vector3d(ORBIT * cos(f.sun), ORBIT * sin(f.sun), .0))
            val wide = .008 + .058 * grow.pow(1.8)
            val color =
                if (grow < .3) 0xFFFBEA
                else mixColor(0xFFC860, 0x2A1E1C, ((grow - .3) / .7).pow(.6))
            return puff(
                d,
                LEVEL,
                wide,
                wide,
                PI / 12 * (i % 6) + i / 6,
                BAND - 3.0 - .01 * i,
                color,
                if (grow < .3) .8 else .17,
            )
          }
        }
    val path =
        List(120) {
          val (u, off) = rng.nextDouble() to .010 * rng.middling()
          val (long, thick) = rng.nextDouble(.03, .09) to rng.nextDouble(.006, .016)
          val alpha = rng.nextDouble(.14, .30)
          fun(f: Frame): Swarm.Pose? {
            val sight = f.sight ?: return null
            // 通ったばかりの所ほど濃く、古い所は消えている
            val a = f.sun - REWIND * .62 * u.pow(1.3)
            if (a < f.sun - REWIND * f.rewound || f.s > 41) return null
            val r = ORBIT + off
            val (x, y) =
                sight.look(Vector3d(r * cos(a - long), r * sin(a - long), .0)) to
                    sight.look(Vector3d(r * cos(a + long), r * sin(a + long), .0))
            val away = sight.eye.distance(r * cos(a), r * sin(a), .0)
            val along = Vector3d(y).sub(x)
            return stroke(
                Vector3d(x).add(y).normalize(),
                along,
                along.length(),
                thick / away,
                BAND - 2.6,
                mixColor(0xFFD487, 0x9C7448, u),
                alpha * (1 - .5 * u),
            )
          }
        }
    return path + light
  }

  private val LEVEL = Vector3d(-1.0, .0, .0)

  // ---- 想像の星空

  /** 太古の天の川の、円の中心の向き。今とは違う傾きにする。 */
  private val POLE: Vector3f = Sky.equatorial(118.0, 24.0)
  private val CORE: Vector3f =
      Vector3f(Sky.equatorial(20.0, 40.0)).let { c ->
        Vector3f(c).sub(Vector3f(POLE).mul(c.dot(POLE))).normalize()
      }
  private val ASIDE: Vector3f = Vector3f(POLE).cross(CORE)

  /** 天の川に沿って [l]、そこから [b]（ラジアン）離れた向き。 */
  private fun galactic(l: Double, b: Double) =
      Vector3f(CORE)
          .mul((cos(l) * cos(b)).toFloat())
          .add(Vector3f(ASIDE).mul((sin(l) * cos(b)).toFloat()))
          .add(Vector3f(POLE).mul(sin(b).toFloat()))

  /** 見ている間に、いちどでも空へ昇るか。 */
  private fun rises(d: Vector3f) =
      (44..114 step 10).any {
        Sky.rotation(TURN(it.toDouble()), 35.0).transform(Vector3f(d)).y > -.02f
      }

  private fun band(rng: Random): List<(Frame) -> Swarm.Pose?> {
    fun piece(
        d: Vector3f,
        way: Vector3f,
        long: Double,
        thin: Double,
        color: Int,
        alpha: Double,
        layer: Double,
        soft: Boolean,
    ): (Frame) -> Swarm.Pose? {
      val (rank, turn) = rng.nextDouble() to rng.nextDouble(-.5, .5)
      return fun(f: Frame): Swarm.Pose? {
        val lit = ramp(1.4 * f.grown - .4 * rank, .0, 1.0) * f.faint
        if (!f.ancient || lit < .04 || rank > f.left) return null
        val at = f.turn(d)
        val floor = aboveFloor(Vector3f(at).mul(BAND.toFloat()))
        val along = f.turn(way)
        val tint = f.wash(tone(color, f.night * lit))
        return if (soft) puff(at, along, long, long * thin, turn, BAND - layer, tint, alpha * floor)
        else stroke(at, along, long, long * thin, BAND - layer, tint, alpha * floor)
      }
    }
    fun way(l: Double, b: Double) = galactic(l + .02, b).sub(galactic(l - .02, b))
    val clouds = ArrayList<(Frame) -> Swarm.Pose?>()
    while (clouds.size < 960) {
      val deep = clouds.size < 340
      val l = rng.nextDouble(-PI, PI)
      val core = exp(-(l / .55).pow(2))
      val b = rng.middling() * (if (deep) .40 else .24 + .12 * core)
      val d = galactic(l, b)
      if (!rises(d)) continue
      val rough = Firmament.cloud(4.2 * d.x + 5, 4.2 * d.y, 4.2 * d.z)
      // 真ん中を走る、塵の暗い裂け目
      val rift =
          exp(-((b - .07 * sin(2.4 * l)) / .055).pow(2)) *
              ramp(Firmament.grain(5 * l, 2.0, 7.0), .25, .6)
      val fade = exp(-(b / (if (deep) .21 else .14)).pow(2))
      val light =
          (.015 + (.44 + .42 * core) * fade * (.25 + 1.35 * rough)) *
              (1 - .78 * rift) *
              if (deep) .60 else 1.0
      val color = mixColor(0x869CE0, 0xF2C9A2, .18 + .78 * core - .3 * rough)
      val long = if (deep) rng.nextDouble(.22, .36) else rng.nextDouble(.10, .22)
      clouds +=
          piece(
              d,
              way(l, b),
              long,
              rng.nextDouble(.35, .65),
              tone(color, .80 * light),
              rng.nextDouble(.135, .185),
              if (deep) .3 * rng.nextDouble() else .5 + .4 * rng.nextDouble(),
              true,
          )
    }
    // 星の生まれる場所の、赤と青緑のにじみ
    val nebulae =
        List(9) {
              val (l, b) = rng.nextDouble(-1.7, 1.7) to .22 * rng.middling()
              val hue = if (rng.nextDouble() < .7) 0xC2566E else 0x5FA8AE
              val reach = rng.nextDouble(.018, .046)
              List(15) { i ->
                val u = 1 - i / 15.0
                val (x, y) = l + reach * u * rng.middling() to b + reach * u * rng.middling()
                piece(
                    galactic(x, y),
                    way(x, y),
                    reach * (1.9 * u + .5),
                    rng.nextDouble(.5, .9),
                    tone(hue, .22 + .55 * (1 - u)),
                    .16,
                    1.1,
                    true,
                )
              }
            }
            .flatten()
    return clouds + nebulae
  }

  /** 明るさの違う星。数の割合は本物の空に近づけ、並びは散らすだけにする。 */
  private fun stars(rng: Random): List<(Frame) -> Swarm.Pose?> {
    val made = ArrayList<(Frame) -> Swarm.Pose?>()
    fun star(d: Vector3f, magnitude: Double, bv: Double) {
      val side = Math.toRadians((.92 - .15 * magnitude).coerceIn(.20, 1.0))
      val (tint, rank) = Projector.tint(bv) to rng.nextDouble()
      val light = (1.12 - .13 * magnitude).coerceIn(.45, 1.0)
      val (beat, turn) = rng.nextDouble(2 * PI) to rng.nextDouble(PI)
      fun place(f: Frame): Pair<Vector3d, Double>? {
        if (!f.ancient || rank > min(f.left, 1.02 * f.grown)) return null
        val at = f.turn(d)
        val floor = aboveFloor(Vector3f(at).mul(STARS.toFloat()))
        return if (floor < .25) null else at to floor
      }
      if (magnitude < .4) {
        for (k in 0 until 6) {
          val grow = 1 - k / 6.0
          made += { f ->
            if (f.faint < .05) null
            else
                place(f)?.let { (at, floor) ->
                  val wide = side * (1.2 + 3.6 * grow * grow)
                  puff(
                      at,
                      LEVEL,
                      wide,
                      wide,
                      k * 2.4,
                      STARS + .3 - .01 * k,
                      f.wash(tone(mixColor(tint, 0x10131E, .35 + .6 * grow), f.night * f.faint)),
                      .15 * floor,
                  )
                }
          }
        }
      }
      made += { f ->
        place(f)?.let { (at, floor) ->
          val blink = .93 + .07 * sin(2.1 * f.s + beat)
          puff(
              at,
              LEVEL,
              side * 1.3,
              side * 1.3,
              turn,
              STARS,
              f.wash(tint),
              light * blink * floor * (.45 + .55 * f.night),
          )
        }
      }
    }
    var count = 0
    while (count < 1700) {
      val d =
          if (count % 5 < 2) galactic(rng.nextDouble(-PI, PI), .42 * rng.middling())
          else Vector3f(rng.anyway())
      if (!rises(d)) continue
      star(d, (4.5 + log10(rng.nextDouble()) / .38).coerceAtLeast(-1.3), rng.nextDouble(-.4, 1.7))
      count++
    }
    // ひとかたまりで生まれた、若い星の群れ
    repeat(4) {
      val middle =
          generateSequence { galactic(rng.nextDouble(-PI, PI), .5 * rng.middling()) }.first(::rises)
      repeat(15) {
        star(
            Vector3f(middle)
                .add(Vector3f(rng.anyway()).mul((.055 * abs(rng.middling())).toFloat()))
                .normalize(),
            rng.nextDouble(1.3, 4.8),
            -.1,
        )
      }
    }
    return made
  }

  // ---- 迫る天体

  private fun Frame.wake(a: Double, aside: Double) = Firmament.along(head, tip, a, aside)

  /** 尾の幅の半分。根元はコマと同じで、先へ行くほど開く。 */
  private fun width(f: Frame, u: Double) = .40 * f.coma + (.05 + .21 * u) * f.tail * u.pow(.6)

  private fun wake(rng: Random): List<(Frame) -> Swarm.Pose?> {
    fun flow(f: Frame, phase: Double, rate: Double) = (phase + rate * f.s) % 1
    fun strand(bed: Boolean): (Frame) -> Swarm.Pose? {
      val (phase, rate) = rng.nextDouble() to rng.nextDouble(.012, .030)
      val v = rng.middling() * if (bed) .72 else 1.05
      val long = if (bed) rng.nextDouble(.13, .24) else rng.nextDouble(.05, .22)
      val thick = if (bed) rng.nextDouble(.45, .85) else .012 + .060 * rng.nextDouble().pow(2)
      val alpha = if (bed) rng.nextDouble(.135, .18) else rng.nextDouble(.14, .27)
      val (rank, grain) = rng.nextDouble() to rng.nextDouble()
      return fun(f: Frame): Swarm.Pose? {
        if (!f.near || f.tail < .05 || rank > .10 + 1.0 * ramp(f.tail, .05, 1.1)) return null
        val w = flow(f, phase, rate)
        // 先端から根元へ戻る間は、送る間隔より長く消しておく
        if (w < .02 || w > .97) return null
        val u = w.pow(.85)
        if (grain > 1.30 - u * (.75 + .5 * abs(v))) return null
        // 根元からまっすぐ出て、先でゆるく曲がる
        fun at(x: Double) = f.wake(x * f.tail, v * width(f, x) + .20 * f.tail * x * x)
        val (a, b) = at(max(.0, u - long / 2)) to at(min(1.05, u + long / 2))
        val along = Vector3d(b).sub(a)
        val d = at(u)
        val floor = aboveFloor(Vector3f(d).mul(WAKE.toFloat()))
        val dim = (1 - u).pow(.9) * exp(-2.0 * v * v) * (.72 + .5 * grain)
        val warm = mixColor(0xFFF0D2, 0xB59A86, u)
        val color = mixColor(warm, 0xCFE6FF, .55 * (1 - u).pow(4))
        val (tint, wide) = (if (bed) .06 + .74 * dim else .16 + .86 * dim) to thick * width(f, u)
        return stroke(
            d,
            along,
            along.length(),
            min(wide * (1 - .35 * u * u), .5 * along.length()),
            WAKE + (if (bed) .6 else .0) + .3 * grain,
            f.wash(tone(color, tint)),
            alpha * floor,
        )
      }
    }
    // 尾の片側に寄りそう、青くまっすぐな筋
    fun ion(): (Frame) -> Swarm.Pose? {
      val (phase, rate) = rng.nextDouble() to rng.nextDouble(.03, .06)
      val (v, long) = rng.middling() to rng.nextDouble(.08, .30)
      val (alpha, rank) = rng.nextDouble(.14, .30) to rng.nextDouble()
      val thick = rng.nextDouble(.02, .11)
      return fun(f: Frame): Swarm.Pose? {
        if (!f.near || f.tail < .2 || rank > ramp(f.tail, .2, 1.0)) return null
        val u = flow(f, phase, rate)
        if (u < .03 || u > .95 || rank > 1.25 - u) return null
        fun at(x: Double) =
            f.wake(1.08 * x * f.tail, -.13 * f.tail * x + v * (.35 * f.coma + .035 * f.tail * x))
        val (a, b) = at(u - long / 2) to at(u + long / 2)
        val along = Vector3d(b).sub(a)
        val d = at(u)
        return stroke(
            d,
            along,
            along.length(),
            thick * (.4 * f.coma + .05 * f.tail),
            WAKE - .2,
            f.wash(tone(mixColor(0x8FD0FF, 0x4468C8, u), .25 + .75 * (1 - u))),
            alpha * aboveFloor(Vector3f(d).mul(WAKE.toFloat())),
        )
      }
    }
    return List(640) { strand(true) } + List(640) { strand(false) } + List(150) { ion() }
  }

  private val GAS =
      Palette(
          .0 to 0xFFFFFF,
          .10 to 0xF2FDFF,
          .22 to 0xA9DEEE,
          .40 to 0x4A8EA8,
          .60 to 0x214A5C,
          .80 to 0x0F222C,
          1.0 to 0x080C11,
      )

  /** 天体の光。青白いコマと、そこから吹き出す不揃いなガス。 */
  private fun coma(rng: Random): List<(Frame) -> Swarm.Pose?> =
      List(108) { i ->
        val u = 1 - (i / 6) / 17.0
        val turn = PI / 12 * (i % 6) + .41 * (i / 6) + rng.nextDouble(.1)
        fun(f: Frame): Swarm.Pose? {
          if (!f.near || u > .25 + ramp(f.coma, .003, .03)) return null
          val half = max(.0045, f.coma) * (.10 + .90 * u.pow(1.35)) * (1 + .03 * sin(1.9 * f.s))
          // 尾の側へ少しだけ流す。外側のにじみは尾の奥に置き、尾が光の中から伸びて見えるようにする
          val at = f.wake(.72 * f.coma * max(.0, u - .30), .0)
          return puff(
              at,
              LEVEL,
              2 * half,
              2 * half,
              turn,
              // 端の席から見ても、芯が外側の光に隠れないだけの間を空ける
              (if (u > .30) WAKE + 1.4 - .045 * (i / 6) else BODY + .5 - .15 * (i / 6 - 12)) -
                  .003 * (i % 6),
              f.wash(GAS(u), .0),
              if (u < .12) .75 else .135 + .09 * (1 - u),
          )
        }
      }

  /** 頭から噴き出す、細いガスの筋。 */
  private fun jets(rng: Random): List<(Frame) -> Swarm.Pose?> =
      List(130) {
        val (t, r) = rng.nextDouble(2 * PI) to .12 + .75 * rng.nextDouble()
        val (long, wide) = rng.nextDouble(.08, .22) to rng.nextDouble(.008, .045)
        val (bend, alpha) = rng.nextDouble(-.7, .7) to rng.nextDouble(.14, .34)
        val (rank, rate) = rng.nextDouble() to rng.nextDouble(.05, .12)
        fun(f: Frame): Swarm.Pose? {
          if (!f.near || rank > ramp(f.coma, .03, .16)) return null
          val grow = (r + rate * f.s) % 1
          if (grow < .10 || grow > .74) return null
          fun at(x: Double): Vector3d {
            val a = t + bend * x
            return f.wake(f.coma * x * (cos(a) + .25), f.coma * x * sin(a))
          }
          val (a, b) = at(grow) to at(min(1.05, grow + long))
          val along = Vector3d(b).sub(a)
          return stroke(
              at(grow + long / 2),
              along,
              along.length(),
              wide * f.coma,
              BODY - 1.0,
              f.wash(GAS(.12 + .62 * grow)),
              alpha * (1.05 - .5 * grow),
          )
        }
      }

  // ---- 閃光と、塵の時代

  /** 閃光が冷めて、塵の闇に変わるまでの色。 */
  private val AFTER =
      Palette(
          118.0 to 0xFFFFFF,
          119.3 to 0xFFF3D8,
          120.6 to 0xF0B46C,
          122.0 to 0x9E5228,
          123.8 to 0x472214,
          126.5 to 0x24160F,
          132.0 to 0x1C120E,
      )

  private fun curtain(rng: Random): List<(Frame) -> Swarm.Pose?> {
    // 光り出す前から、空と同じ暗さで奥に敷いておく。濃さを変えないので、光っても継ぎ目が見えない
    return Firmament.dome<Frame>(rng, CURTAIN, 7.6, 1) { f, d ->
      when {
        f.s < FLASH - 4 || gone(f.s, d) >= .985 -> null
        f.s < 118 -> mixColor(NIGHT, 0xFFFFFF, flash(f.s))
        else -> murk(f.s, d)
      }
    }
  }

  private fun rough(s: Double, d: Vector3d) =
      Firmament.cloud(1.5 * d.x + .030 * s, 1.5 * d.y, 1.5 * d.z - .018 * s)

  /** 塵の晴れ具合（0〜1）。薄い所から先に晴れる。 */
  private fun gone(s: Double, d: Vector3d): Double {
    if (s < CLEARING - 2) return .0
    val start = CLEARING - 2 + 8 * rough(s, d)
    return ramp(s, start, start + 5)
  }

  /** 向き [d] の、冷めていく光と塵の色。 */
  private fun murk(s: Double, d: Vector3d): Int {
    val rough = rough(s, d) - .5
    val deep = ramp(s, 119.0, 124.0)
    val base = AFTER(s + 1.2 * deep * rough - .5 * d.y)
    return mixColor(
        mixColor(NIGHT, base, min(1.0, 1 - .1 * deep + 1.4 * deep * rough)),
        NIGHT,
        gone(s, d),
    )
  }

  /** 塵の闇に漂う、ゆっくり流れる厚い雲。 */
  private fun veils(rng: Random): List<(Frame) -> Swarm.Pose?> =
      List(760) {
        val (azimuth, high) = rng.nextDouble(360.0) to 88 * rng.nextDouble().pow(1.15) + 2
        val (long, thin) = rng.nextDouble(.16, .38) to rng.nextDouble(.30, .60)
        val (rank, speed) = rng.nextDouble() to rng.nextDouble(.5, 1.3)
        val (alpha, way) = rng.nextDouble(.14, .20) to rng.nextDouble(2 * PI)
        val grain = rng.nextDouble()
        fun(f: Frame): Swarm.Pose? {
          val s = f.s
          val gone = CLEARING + 1 + 7 * rank
          if (s < 120.5 + 2.5 * rank || s > gone) return null
          val d = Firmament.toward(azimuth + speed * (s - 120), high)
          // 奥の塵に近い色にして、1枚ずつの形を見せない
          val color = murk(s, d)
          val tint =
              if (grain < .5) mixColor(color, NIGHT, .30 * grain + .06)
              else mixColor(color, 0xA4623C, .16 * grain - .04)
          val along = Vector3d(cos(way), .0, sin(way))
          return puff(
              d,
              along,
              long,
              long * thin,
              PI * rank,
              ASH - .5 * grain,
              mixColor(tint, NIGHT, ramp(s, gone - 4, gone)),
              alpha * aboveFloor(Vector3f(d).mul(ASH.toFloat())),
          )
        }
      }

  /** 空から降る、溶けた岩のしずく。 */
  private fun embers(rng: Random): List<(Frame) -> Swarm.Pose?> =
      List(210) {
        val (azimuth, high) = rng.nextDouble(360.0) to rng.nextDouble(22.0, 88.0)
        val (start, life) = 119.6 + 7.5 * rng.nextDouble() to rng.nextDouble(1.6, 3.2)
        val (wide, alpha) = rng.nextDouble(.0016, .0042) to rng.nextDouble(.3, .85)
        fun(f: Frame): Swarm.Pose? {
          val u = (f.s - start) / life
          if (u !in .0..1.0) return null
          fun at(x: Double) = Firmament.toward(azimuth + 3 * x, high - 20 * x)
          val along = at(u + .12).sub(at(u - .04))
          return stroke(
              at(u),
              along,
              along.length(),
              wide,
              ASH - 1.5,
              mixColor(0xFFD08A, 0xC24A1C, u),
              alpha * sin(PI * (.15 + .8 * u)),
          )
        }
      }
}
