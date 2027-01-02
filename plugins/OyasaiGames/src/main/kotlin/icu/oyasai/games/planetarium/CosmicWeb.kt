package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 地球の夜空から宇宙の大規模構造まで遠ざかり、また帰ってくる。長さは100万光年、原点は太陽系（x が東、y が上、z が南）。
 *
 * 太陽系からの隔たりを対数でならして動かすので、どの大きさの世界も同じ速さで過ぎる。天の川銀河・近くの銀河・網の目は、それぞれの大きさのまま同じ空間に置いてある。
 * 網の目は乱数で作った創作で、実際の銀河の地図ではない。
 */
internal object CosmicWeb {
  /** 帰る先（太陽系）がいつも見えている向き。高い南の空。 */
  private val HOME = Sky.horizontal(180.0, 62.0)
  private val RIGHT = Vector3f(-1f, 0f, 0f)
  private val UP = Vector3f(RIGHT).cross(HOME).negate()

  /** 太陽系からの隔たり（100万光年）の対数。 */
  private val away =
      Curve(
          6.0 to ln(.0006),
          16.0 to ln(.008),
          26.0 to ln(.075),
          36.0 to ln(.15),
          46.0 to ln(.62),
          54.0 to ln(3.4),
          63.0 to ln(18.0),
          72.0 to ln(105.0),
          80.0 to ln(310.0),
          96.0 to ln(430.0),
          116.0 to ln(520.0),
          124.0 to ln(400.0),
          131.0 to ln(60.0),
          137.0 to ln(4.0),
          143.0 to ln(.24),
          149.0 to ln(.085),
          156.0 to ln(.0070),
          160.0 to ln(.0006),
      )

  /** 網の中を飛ぶ、横への道のり（100万光年）。帰るまでに元へ戻る。 */
  private val glideX = Curve(74.0 to .0, 88.0 to 70.0, 104.0 to 215.0, 118.0 to 120.0, 127.0 to .0)
  private val glideY = Curve(74.0 to .0, 90.0 to 35.0, 106.0 to -65.0, 118.0 to -40.0, 127.0 to .0)

  fun distance(s: Double) = exp(away(s))

  /** 見る場所。 */
  fun eye(s: Double): Vector3d =
      Vector3d(HOME)
          .mul(-distance(s))
          .add(Vector3d(RIGHT).mul(glideX(s)))
          .add(Vector3d(UP).mul(glideY(s)))

  /** 1点を天井へ映したもの。[k] は、その隔たりで長さ1が何ブロックに見えるか。 */
  private class Seen(val at: Vector3f, val far: Double, val k: Double, val floor: Double)

  /** [scale] くらいの隔たりのものが、奥行きの中ほどに来る。 */
  private fun see(p: Vector3d, eye: Vector3d, scale: Double): Seen {
    val d = Vector3d(p).sub(eye)
    val far = max(1e-9, d.length())
    val r = 23.0 + 6.6 * far / (far + scale)
    val at = Vector3f(d.mul(r / far))
    return Seen(at, far, r / far, aboveFloor(at))
  }

  /** 乱数で選んだ銀河と節を、そのままクリックの目印にも使う。 */
  private class Layout(
      val parts: List<List<Swarm.Part>>,
      val galaxy: (Double) -> Swarm.Pose?,
      val node: (Double) -> Swarm.Pose?,
  )

  fun parts() = layout.parts

  fun targets(s: Double) = buildList {
    if (s in 54.0..75.0 || s in 128.0..135.0)
        layout.galaxy(s)?.let {
          add(
              Hotspot(
                  "web.virgo",
                  it.middle(),
                  5.5,
                  0xFFC98A,
                  1,
                  "おとめ座超銀河団",
                  "近くの銀河の広がりを描いた模式図",
                  "一粒の光が一つの銀河です",
                  "いくつもの銀河群や銀河団が集まります",
              )
          )
        }
    if (s in 74.0..126.0)
        layout.node(s)?.let {
          add(
              Hotspot(
                  "web.node",
                  it.middle(),
                  4.0,
                  0xFFC060,
                  3,
                  "フィラメントの節",
                  "宇宙の大規模構造の模式図",
                  "銀河が連なる糸の交わる場所には",
                  "銀河団が見つかります",
              )
          )
        }
  }

  private val layout by lazy {
    val random = Random(1_380)
    val stream = List(STREAM) { stream(random, it) }
    // 先に出す板から順に、天の川・近くの銀河・銀河の群れ
    val near = galaxy(random).map { until(it, WEB_FROM - 1, WEB_TO + 1) } + neighbors(random)
    val clumps = clumps(random)
    val crowd = crowd(random, clumps).map { until(it, CROWD_OUT, CROWD_BACK) }
    val web = web(random)
    // 役を終えた板は、10 tick より長く消してから網の目に使い回す。群れの板は、群れが消えてから帰るまでの間だけ
    val busy = near + crowd
    val shared =
        List(max(busy.size, web.size)) { i ->
          val (a, b) = busy.getOrNull(i) to web.getOrNull(i)
          val (from, to) =
              if (i in near.size until busy.size) CROWD_OUT + 1 to CROWD_BACK - 1
              else WEB_FROM to WEB_TO
          fun(s: Double): Swarm.Pose? = a?.invoke(s) ?: if (s in from..to) b?.invoke(s) else null
        }
    val parts =
        (stream + shared + rivers(random, clumps)).map { f ->
          listOf(Swarm.Part { scene -> f(scene.t * 60) })
        } + listOf(beacon().map { f -> Swarm.Part { scene -> f(scene.t * 60) } })
    // web の先頭は、飛行中の明るさで選んだ節の光。
    Layout(parts, crowd.first(), web.first())
  }

  /** [from] 秒から [to] 秒までは休む役。 */
  private fun until(f: (Double) -> Swarm.Pose?, from: Double, to: Double) =
      fun(s: Double) = if (s in from..to) null else f(s)

  /** 天の川の板が網の目に替わっている間と、銀河の群れの板が替わっている間。 */
  private const val WEB_FROM = 61.0
  private const val WEB_TO = 132.5
  private const val CROWD_OUT = 80.5
  private const val CROWD_BACK = 125.8

  // ---- 星のあいだを抜ける

  private const val STREAM = 460

  private fun stream(random: Random, i: Int): (Double) -> Swarm.Pose? {
    val a = i * 2.399963
    val wide = .10 + 1.6 * sqrt(random.nextDouble())
    val phase = random.nextDouble()
    val g = random.nextDouble()
    val color = if (i % 5 == 0) 0xFFD9A8 else if (i % 5 == 1) 0xA8C6FF else 0xF4F6FF
    val side =
        Vector3f(RIGHT)
            .mul((wide * cos(a)).toFloat())
            .add(Vector3f(UP).mul((wide * sin(a)).toFloat()))
    return { s: Double ->
      val on =
          if (s < 80) ramp(s, 7.0, 11.0) * (1 - ramp(s, 22.0, 30.0))
          else ramp(s, 145.0, 149.0) * (1 - ramp(s, 156.0, 160.0))
      if (on <= .02) null
      else {
        fun at(z: Double) =
            Vector3f(HOME).mul((5.0 * z * z + .03).toFloat()).add(side).normalize().mul(27.5f)
        // 遠ざかるときは中心へ吸いこまれ、帰るときは中心からわき出す
        val z = (phase + (away(s) - ln(.0006)) / 1.9).mod(1.0)
        val speed = Show.clamp(abs(away(s + .5) - away(s - .5)) / .5)
        val head = at(z)
        val tail = at(min(1.0, z + .012 + .075 * speed))
        val light =
            on * ramp(z, .0, .12) * (1 - ramp(z, .75, 1.0)) * aboveFloor(head) * (.4 + .6 * g)
        val long = head.distance(tail).toDouble()
        if (light <= .03) null
        else if (long < .22) dot(head, .07 + .07 * g, color, light, i * .7)
        else ray(head, tail, .05 + .06 * g, color, light, 7.0)
      }
    }
  }

  // ---- 天の川銀河

  /** 円盤の半径と、中心から太陽系まで（100万光年）。 */
  private const val DISK = .052
  private const val SUN = .026

  /** 円盤の面に立てた軸。遠ざかりながら、斜め上から見下ろす。 */
  private val POLE =
      Vector3d(HOME).mul(-.60).add(Vector3d(UP).mul(.74)).add(Vector3d(RIGHT).mul(.30)).normalize()
  private val EAST = Vector3d(RIGHT).sub(Vector3d(POLE).mul(POLE.dot(Vector3d(RIGHT)))).normalize()
  private val NORTH = Vector3d(POLE).cross(EAST)
  private val SUN_TURN = 2.2

  /** 円盤の中心から、半径 [r]・角度 [a]・高さ [h] の点。 */
  private fun disk(r: Double, a: Double, h: Double): Vector3d {
    fun at(r: Double, a: Double) =
        Vector3d(EAST).mul(r * cos(a)).add(Vector3d(NORTH).mul(r * sin(a)))
    return at(r, a).sub(at(SUN, SUN_TURN)).add(Vector3d(POLE).mul(h))
  }

  private val CENTER = disk(.0, .0, .0)
  private val WIND = tan(Math.toRadians(17.5))

  private val shown = { s: Double ->
    ramp(s, 13.0, 23.0) * (1 - ramp(s, 54.0, 59.5)) +
        ramp(s, 134.0, 137.0) * (1 - ramp(s, 150.0, 155.0))
  }

  private const val GAS = 1500

  private fun galaxy(random: Random): List<(Double) -> Swarm.Pose?> {
    fun gauss() = (random.nextDouble() + random.nextDouble() + random.nextDouble() - 1.5) / 1.5
    // 腕は4本。2本を明るく、2本を淡く
    fun arm(r: Double, k: Int) = k * PI / 2 + ln(r / .008) / WIND
    /** 腕の上の点と、腕に沿う向き。 */
    fun flow(r: Double, a: Double) =
        disk(r * (1 + .06 * WIND), a - .06, .0).sub(disk(r, a, .0)).normalize()
    val gas =
        List(GAS) { i ->
          // 奥から、円盤の淡い地・腕のガス・腕の内側の暗い塵・若い星の薔薇色の雲
          val kind = if (i < 260) 0 else if (i % 5 == 0) 2 else if (i % 9 == 1) 3 else 1
          val r = .009 + (DISK - .006) * random.nextDouble().pow(if (kind == 0) .62 else .78)
          val main = random.nextDouble() < .68
          val k = if (main) 2 * random.nextInt(2) else 1 + 2 * random.nextInt(2)
          val off =
              when (kind) {
                0 -> random.nextDouble(-PI, PI)
                2 -> .20 + .07 * gauss()
                3 -> .05 + .12 * gauss()
                else -> gauss() * (.24 + .34 * random.nextDouble())
              }
          // 腕はなめらかな線ではなく、ところどころで枝分かれし、ちぎれる
          val stray = .16 * sin(210 * r + 2.1 * k) + .10 * sin(470 * r + 1.3 * k)
          val a = -(arm(r, k) + off + stray)
          val g = random.nextDouble()
          val crest = exp(-off * off / .06) * if (main) 1.0 else .55
          val patch = .55 + .45 * sin(5 * a + 300 * r + k) * sin(9 * a - 170 * r)
          val edge = 1 - ramp(r, DISK * .62, DISK * 1.0)
          val inner = exp(-r / .011)
          val blue = mixColor(0x3A56A8, 0xA6CCFF, crest * patch)
          val (color, light) =
              when (kind) {
                0 -> mixColor(0x1C2850, 0x8A5C30, 1.4 * inner) to .125
                2 -> 0x140A0A to .34 * edge * (1 - inner)
                3 -> 0xF56C98 to .55 * edge * patch
                else -> mixColor(blue, 0xFFD9A0, 1.2 * inner) to (.12 + .20 * crest * patch) * edge
              }
          val size = .55 + .5 * r / DISK
          val long = listOf(.0110, .0036 + .0050 * g, .0034 + .0030 * g, .0008 + .0012 * g)[kind]
          val wide = listOf(.0068, .0009 + .0016 * g, .00035 + .0004 * g, .0006)[kind]
          streak(
              disk(r, a, .0007 * gauss()),
              flow(r, a),
              long * size,
              wide * size,
              color,
              light,
              if (kind == 2) .992f else 1f,
          )
        }
    val stars =
        List(1250) { i ->
          val r = .002 + (DISK + .004) * random.nextDouble().pow(.72)
          val loose = random.nextDouble() < .36
          val off = gauss() * .42 + .16 * sin(210 * r)
          val a =
              if (loose || r < .008) random.nextDouble(2 * PI)
              else -(arm(r, 2 * random.nextInt(2)) + off)
          val p = disk(r, a, .0011 * gauss())
          val g = random.nextDouble()
          val inner = exp(-r / .013)
          val color =
              mixColor(
                  if (i % 4 == 0) 0x9CC0FF else if (i % 4 == 1) 0xFFF1DC else 0xD6E4FF,
                  0xFFD090,
                  inner,
              )
          val bright = i % 23 == 0
          val edge = 1 - ramp(r, DISK * .72, DISK * 1.06)
          fun(s: Double): Swarm.Pose? {
            val on = shown(s)
            if (on <= .02) return null
            val v = see(p, eye(s), .12)
            val light =
                on * v.floor * edge * (.34 + .60 * g) * (.85 + .15 * sin(1.7 * s + i)) * near(v)
            if (light < .05) return null
            val side = (.00032 + .00020 * g + if (bright) .00038 else .0) * v.k
            return dot(v.at, side.coerceIn(.036, .11), color, light, i * .7)
          }
        }
    // バルジ。丸くふくらんだ、金色の古い星
    val bulge =
        List(150) { i ->
          val y = 1 - 2 * (i + .5) / 150
          val a = i * 2.399963
          val r = .0092 * random.nextDouble().pow(1.3)
          val k = sqrt(1 - y * y)
          val p =
              disk(.0, .0, .0)
                  .add(
                      Vector3d(EAST)
                          .mul(1.35 * r * k * cos(a))
                          .add(Vector3d(NORTH).mul(r * k * sin(a)))
                          .add(Vector3d(POLE).mul(.75 * r * y))
                  )
          val g = random.nextDouble()
          val deep = Show.clamp(1 - r / .0092)
          fun(s: Double): Swarm.Pose? {
            val on = shown(s)
            if (on <= .02) return null
            val v = see(p, eye(s), .12)
            val near = near(v)
            val w = min(9.0, (.0022 + .0072 * (1 - deep)) * v.k)
            return glow(
                Vector3f(v.at).mul((.985 - .012 * deep).toFloat()),
                Vector3f(RIGHT).rotateAxis(.5f, HOME.x, HOME.y, HOME.z),
                w * 1.5,
                w,
                g * 40,
                Palette(.0 to 0x7A4420, .35 to 0xD8924A, .7 to 0xFFD694, 1.0 to 0xFFF8E6)(deep),
                on * v.floor * near * (.115 + .13 * deep * deep),
            )
          }
        }
    return gas + bulge + stars
  }

  /** 目の前の板は、形が見える前に薄める。 */
  private fun near(v: Seen) = ramp(v.far, .003, .013)

  /** 立体の中に置いた、両端の細い光の筋。 */
  private fun streak(
      p: Vector3d,
      along: Vector3d,
      long: Double,
      wide: Double,
      color: Int,
      light: Double,
      front: Float,
  ) =
      fun(s: Double): Swarm.Pose? {
        val on = shown(s)
        if (on <= .02) return null
        val eye = eye(s)
        val v = see(p, eye, .12)
        val glow = light * on * v.floor * ramp(v.far, .008, .030)
        if (glow < .035) return null
        val half = Vector3d(along).mul(min(long, v.far * .5))
        val a = see(Vector3d(p).sub(half), eye, .12).at.mul(front)
        val b = see(Vector3d(p).add(half), eye, .12).at.mul(front)
        val reach = a.distance(b).toDouble()
        if (reach < .04) return null
        return ray(a, b, wide * v.k * 1.5, color, glow, 2.4)
      }

  // ---- 近くの銀河

  /** 近くの銀河。大きさは見えやすいよう少し広げてある。 */
  private class Neighbor(
      val at: Vector3d,
      val size: Double,
      val flat: Double,
      val lean: Double,
      val color: Int,
      val core: Int,
      val spiral: Boolean,
  )

  private fun around(x: Double, y: Double, z: Double) =
      Vector3d(RIGHT).mul(x).add(Vector3d(UP).mul(y)).add(Vector3d(HOME).mul(z))

  private fun neighbors(random: Random): List<(Double) -> Swarm.Pose?> {
    val list =
        arrayListOf(
            // 大小のマゼラン雲
            Neighbor(around(-.075, -.115, .06), .017, .62, .4, 0x9CBEF4, 0xFFE8CC, false),
            Neighbor(around(-.125, -.100, .10), .010, .55, 1.3, 0xA8C4F0, 0xFFF0DC, false),
            // アンドロメダ銀河、さんかく座銀河
            Neighbor(around(1.55, .95, 1.5), .23, .34, .55, 0x7F9CF0, 0xFFD090, true),
            Neighbor(around(1.10, 1.45, 1.9), .10, .66, -.5, 0x90B8F4, 0xFFE8C8, true),
        )
    repeat(24) { i ->
      val a = i * 2.399963
      val r = .5 + 2.6 * random.nextDouble()
      val home = if (i % 2 == 0) Vector3d() else around(1.55, .95, 1.5)
      val spread = if (i % 2 == 0) .16 * r else .25 * r
      list +=
          Neighbor(
              home.add(
                  around(spread * cos(a), spread * sin(a), spread * random.nextDouble(-1.0, 1.0))
              ),
              random.nextDouble(.010, .022),
              random.nextDouble(.45, .9),
              random.nextDouble(PI),
              0xB8C6E8,
              0xFFE4C4,
              false,
          )
    }
    return list.flatMap { n -> neighbor(random, n) }.map { until(it, WEB_FROM - 1, WEB_TO + 1) }
  }

  private fun neighbor(random: Random, n: Neighbor): List<(Double) -> Swarm.Pose?> {
    val lit = { s: Double ->
      ramp(s, 25.0, 32.0) * (1 - ramp(s, 55.0, 60.0)) +
          ramp(s, 133.5, 135.5) * (1 - ramp(s, 146.0, 150.0))
    }
    val tilt = Vector3f(RIGHT).rotateAxis(n.lean.toFloat(), HOME.x, HOME.y, HOME.z)
    val across = Vector3f(HOME).cross(tilt)
    val cloud = n.at.length() < .3 && n.size > .009
    val layers = if (n.spiral) 26 else if (cloud) 14 else 10
    fun spot(r: Double, a: Double) =
        Vector3d(n.at)
            .add(Vector3d(tilt).mul(r * cos(a)))
            .add(Vector3d(across).mul(n.flat * r * sin(a)))
    /** その銀河の点が、今どこにどの濃さで見えるか。 */
    fun view(p: Vector3d, s: Double): Pair<Seen, Double>? {
      val on = lit(s)
      if (on <= .02) return null
      val v = see(p, eye(s), .5)
      return v to on * v.floor * ramp(v.far, n.size * 2.5, n.size * 6)
    }
    val core =
        List(layers) { k ->
          val share = 1 - k / layers.toDouble()
          val reach = if (n.spiral) .62 else 1.0
          fun(s: Double): Swarm.Pose? {
            val (v, light) = view(n.at, s) ?: return null
            val w = n.size * 2 * reach * share.pow(1.5) * v.k
            if (w < .045 || light < .05) return null
            val inner = ramp(1 - share, .15, .95)
            val color =
                mixColor(
                    Projector.dim(mixColor(n.color, n.core, .5), .10 + .25 * inner),
                    n.core,
                    inner * inner,
                )
            return glow(
                Vector3f(v.at).mul(1 - .0006f * k),
                tilt,
                w * 1.45,
                w * 1.45 * n.flat,
                k * 2.4,
                color,
                light * (.11 + .09 * inner),
            )
          }
        }
    // 腕は、流れに沿う細い光で描く
    val arms =
        List(if (n.spiral) 150 else if (cloud) 34 else 0) { i ->
          val u = random.nextDouble().pow(.8)
          val r = n.size * (.14 + .9 * u)
          val stray = (random.nextDouble() + random.nextDouble() - 1) * .55
          val a = if (n.spiral) (i % 2) * PI + 3.0 * ln(r / n.size * 6 + .2) + stray else i * 2.4
          val (from, to) = spot(r * .965, a - .16) to spot(r * 1.035, a + .16)
          val g = random.nextDouble()
          val color = if (i % 9 == 4) 0xF080A8 else mixColor(n.color, 0xD0E2FF, g * .6)
          fun(s: Double): Swarm.Pose? {
            val (v, light) = view(spot(r, a), s) ?: return null
            if (n.size * v.k < .35 || light < .05) return null
            val eye = eye(s)
            return ray(
                see(from, eye, .5).at,
                see(to, eye, .5).at,
                n.size * (.07 + .09 * g) * v.k,
                color,
                light * (.42 - .20 * u),
                2.6,
            )
          }
        }
    val grains =
        List(if (n.spiral) 130 else if (cloud) 46 else 0) { i ->
          val r = n.size * (.12 + .95 * random.nextDouble().pow(.8))
          val a =
              if (n.spiral)
                  (i % 2) * PI + 3.0 * ln(r / n.size * 6 + .2) + random.nextDouble(-.45, .45)
              else random.nextDouble(2 * PI)
          val p = spot(r, a)
          val g = random.nextDouble()
          fun(s: Double): Swarm.Pose? {
            val (v, light) = view(p, s) ?: return null
            if (n.size * v.k < .5) return null
            val side = (.030 * n.size * v.k).coerceIn(.032, .075)
            val color = mixColor(n.color, 0xFFFFFF, .5 + .45 * g)
            return dot(Vector3f(v.at).mul(.975f), side, color, light * (.35 + .6 * g), i * .7)
          }
        }
    return core + arms + grains
  }

  // ---- 無数の銀河

  /** 銀河ひと粒。大きく見えるものほど、四角く見えないよう先の細い形にする。 */
  private fun speck(
      at: Vector3f,
      along: Vector3f,
      size: Double,
      flat: Double,
      color: Int,
      light: Double,
  ): Swarm.Pose {
    if (size < .075) return dot(at, size, color, light, flat * 9)
    val long = size * (1.5 + 1.4 * ramp(size, .07, .16))
    return Swarm.Pose(
        Cut.needle(long, max(.05, size * (.35 + .55 * flat))).at(at, Sky.facing(at, along)),
        Swarm.argb(color, light),
    )
  }

  private const val CROWD = 1100

  /** 銀河の群れ。[root] は、その群れをつなぐ流れの先にある群れ。 */
  private class Clump(val at: Vector3d, val far: Double, val mass: Double, val root: Clump?) {
    val bend = Vector3d()

    /** 群れから流れの先まで、割合 [x] だけ進んだ点。 */
    fun flow(x: Double): Vector3d {
      val to = root?.at ?: Vector3d()
      return Vector3d(at).lerp(to, x).add(Vector3d(bend).mul(4 * x * (1 - x)))
    }
  }

  /** 太陽系からの隔たりの対数で散らした群れ。どこまで遠ざかっても、次の群れが見えてくる。外の群れほど、内側の群れへ流れこむ。 */
  private fun clumps(random: Random): List<Clump> {
    val list = ArrayList<Clump>()
    repeat(CLUMPS) { i ->
      val r = exp(ln(7.0) + (ln(260.0) - ln(7.0)) * (i + .5) / CLUMPS)
      val y = random.nextDouble(-1.0, 1.0)
      val a = i * 2.399963
      val k = sqrt(1 - y * y)
      // 近くの銀河の群れは、平たい板のように広がっている
      val at = Vector3d(r * k * cos(a), .5 * r * y, r * k * sin(a))
      val root = list.filter { it.far < r * .93 }.minByOrNull { it.at.distance(at) }
      val clump = Clump(at, r, random.nextDouble(), root)
      clump.bend
          .set(
              random.nextDouble(-1.0, 1.0),
              random.nextDouble(-1.0, 1.0),
              random.nextDouble(-1.0, 1.0),
          )
          .mul(.13 * r)
      list += clump
    }
    return list
  }

  private const val CLUMPS = 64

  private val swarming = { s: Double ->
    ramp(s, 45.0, 52.0) * (1 - ramp(s, 72.0, 80.0)) +
        ramp(s, 126.0, 128.5) * (1 - ramp(s, 134.5, 138.0))
  }

  private fun crowd(random: Random, clumps: List<Clump>): List<(Double) -> Swarm.Pose?> {
    fun gauss() = (random.nextDouble() + random.nextDouble() + random.nextDouble() - 1.5) / 1.5
    return List(CROWD) { i ->
      val c = clumps[i % clumps.size]
      // 半分は群れに集まり、残りは流れに沿って並ぶ
      val (heart, loose) = if (i % 5 < 2) c.at to .13 else c.flow(random.nextDouble()) to .055
      val spread = c.far * loose
      val p = Vector3d(heart).add(spread * gauss(), spread * gauss(), spread * gauss())
      val g = random.nextDouble()
      val along =
          Vector3f(RIGHT).rotateAxis(random.nextDouble(PI).toFloat(), HOME.x, HOME.y, HOME.z)
      val flat = random.nextDouble(.3, .95)
      val color = listOf(0xFFC98A, 0xBCD0FF, 0xFFE2B8, 0xD8C6FF)[i % 4]
      fun(s: Double): Swarm.Pose? {
        val on = swarming(s)
        if (on <= .02) return null
        val v = see(p, eye(s), 40.0)
        val light = on * v.floor * (.5 + .5 * g) * ramp(v.far, .8, 5.0)
        if (light < .06) return null
        val size = ((.12 + .20 * g * g) * v.k).coerceIn(.065, .13 + .20 * g * g * g)
        return speck(v.at, along, size, flat, color, light)
      }
    }
  }

  /** 群れから群れへ流れこむ、細い光の束。 */
  private fun rivers(random: Random, clumps: List<Clump>): List<(Double) -> Swarm.Pose?> =
      clumps.flatMap { c ->
        val hearts =
            if (c.mass < .72) emptyList()
            else
                List(LAYERS) { k ->
                  fun(s: Double): Swarm.Pose? {
                    val on = swarming(s)
                    if (on <= .02) return null
                    val v = see(c.at, eye(s), 40.0)
                    val light = on * v.floor * .9 * ramp(v.far, c.far * .06, c.far * .2)
                    val size = (.020 * c.far * v.k).coerceIn(.07, .22)
                    return sparkle(v.at.mul(.99f), k, size, 0xFFC878, light, 8.0)
                  }
                }
        List(4 * 5) { i ->
          val (strand, j) = i / 5 to i % 5
          val turn = strand * 1.7 + c.far
          val wide = c.far * .035 * strand
          val side = Vector3d(cos(turn), sin(1.7 * turn), sin(turn)).mul(wide)
          fun on(x: Double): Vector3d {
            val u = x.coerceIn(.0, 1.0)
            return c.flow(u).add(Vector3d(side).mul(sin(PI * u)))
          }
          val (a, b) = on((j - .4) / 5) to on((j + 1.4) / 5)
          val x = (j + .5) / 5
          val color = mixColor(0xFFC070, 0x8A6CF0, sin(PI * x) * random.nextDouble(.6, 1.0))
          fun(s: Double): Swarm.Pose? {
            val lit = swarming(s)
            if (lit <= .02) return null
            val eye = eye(s)
            val v = see(on(x), eye, 40.0)
            val flow = .8 + .25 * sin(1.6 * s + 4 * x + turn)
            val light =
                lit *
                    v.floor *
                    flow *
                    (if (strand == 0) .62 else .42) *
                    ramp(v.far, c.far * .08, c.far * .3)
            if (light < .06) return null
            val from = see(a, eye, 40.0).at
            val to = see(b, eye, 40.0).at
            val reach = from.distance(to).toDouble()
            if (reach < .10 || reach > 26) return null
            return ray(from, to, (.008 * c.far * v.k).coerceIn(.032, .14), color, light, 10.0)
          }
        } + hearts
      }

  // ---- 網の目

  /** 網の目の節。[mass] が大きいほど、たくさんの銀河が集まる。 */
  private class Node(val at: Vector3d, val mass: Double, val beat: Double)

  /** 銀河の泡のおよその差し渡し（100万光年）。 */
  private const val VOID = 190.0

  /** 網の目を敷く範囲。 */
  private const val REACH = 560.0

  private val EMBER =
      Palette(
          .0 to 0x3C46C0,
          .25 to 0x7A5CE0,
          .45 to 0xC070C0,
          .65 to 0xF59A58,
          .85 to 0xFFC870,
          1.0 to 0xFFF0C0,
      )

  /** 網の目に使う板の数と、そのうち節の輝きと銀河の粒の数。 */
  private const val WEB = 4550
  private const val HEARTS = 450
  private const val GRAINS = 1750

  private val webbed = { s: Double -> ramp(s, 61.0, 73.0) * (1 - ramp(s, 128.5, 132.0)) }

  private fun web(random: Random): List<(Double) -> Swarm.Pose?> {
    val middle = Vector3d(HOME).mul(-430.0)
    // 泡の中心を散らし、4つの泡から等しく離れた所を節、3つから等しく離れた線を筋とする（ボロノイ分割の頂点と辺）
    val voids = ArrayList<Vector3d>()
    var tries = 0
    while (tries++ < 9_000) {
      val p =
          Vector3d(
              random.nextDouble(-1.0, 1.0),
              random.nextDouble(-1.0, 1.0),
              random.nextDouble(-1.0, 1.0),
          )
      if (p.lengthSquared() > 1) continue
      p.mul(REACH * 1.25).add(middle)
      if (voids.all { it.distance(p) > VOID * .78 }) voids += p
    }
    val (nodes, edges) = foam(voids, middle, random)
    // 太陽系も、節のひとつの近くにある
    val shift = Vector3d(nodes.minBy { it.at.lengthSquared() }.at).negate()
    for (n in nodes) n.at.add(
        Vector3d(shift).mul(.94 * exp(-n.at.lengthSquared() / (150.0 * 150.0)))
    )

    val path = List(23) { eye(78.0 + 2 * it) }
    /** 飛ぶ道にいちばん近づく所での隔たり。 */
    fun pass(p: Vector3d) = path.minOf { it.distance(p) }
    fun gauss() = (random.nextDouble() + random.nextDouble() + random.nextDouble() - 1.5) / 1.5
    val bundles = ArrayList<List<(Double) -> Swarm.Pose?>>()
    for ((a, b) in edges) {
      val threads = ArrayList<(Double) -> Swarm.Pose?>()
      val (p, q) = nodes[a] to nodes[b]
      val long = p.at.distance(q.at)
      if (long < 9) continue
      val rich = .40 + .60 * min(p.mass, q.mass)
      val axis = Vector3d(q.at).sub(p.at).div(long)
      val e1 = Vector3d(axis).cross(.3, .9, .2).normalize()
      val e2 = Vector3d(axis).cross(e1)
      val bow = Vector3d(e1).mul(gauss() * .15 * long).add(Vector3d(e2).mul(gauss() * .15 * long))
      fun along(x: Double) = Vector3d(p.at).lerp(q.at, x).add(Vector3d(bow).mul(4 * x * (1 - x)))
      // 近くを通る筋ほど、細かく何本にも分ける
      val close = pass(along(.5))
      val strands = (9 * exp(-close / 130) + 2.6 * rich + 1).toInt()
      val pieces = max(2, min(7, (long / 95 * 900 / (close + 130)).toInt()))
      for (k in 0 until strands) {
        val turn = random.nextDouble(2 * PI)
        val wind = random.nextDouble(-3.0, 3.0)
        val wide = if (k == 0) 1.0 else random.nextDouble(.15, 1.0) * (2.0 + .075 * long)
        fun on(u: Double): Vector3d {
          // 束は節へ向かって細く締まり、中ほどで広がりながらねじれる
          val x = u.coerceIn(.0, 1.0)
          val open = wide * sin(PI * x).coerceAtLeast(.0).pow(.8)
          val t = turn + wind * x
          return along(x)
              .add(Vector3d(e1).mul(open * cos(t) + 1.2 * sin(9 * x + turn)))
              .add(Vector3d(e2).mul(open * sin(t) + 1.2 * cos(8 * x + turn)))
        }
        for (j in 0 until pieces) {
          // となりと重ねて、継ぎ目を細い先どうしで溶かす
          val x = (j + .5) / pieces
          val near = (2 * abs(x - .5)).pow(1.2)
          val heat = .16 + .66 * near * rich + .16 * random.nextDouble() + if (k == 0) .12 else .0
          val phase = 3 * PI * x + turn
          threads +=
              thread(
                  on((j - .4) / pieces),
                  on((j + 1.4) / pieces),
                  EMBER(heat),
                  (.50 + .48 * heat) * (.6 + .4 * rich),
                  if (k == 0) 1.5 else .8,
                  phase,
              )
          // 芯のまわりの淡いもや
          if (k < 2 && close < 330)
              threads +=
                  thread(
                      on((j - .5) / pieces),
                      on((j + 1.5) / pieces),
                      Projector.dim(EMBER(.75 * heat), .55),
                      .17,
                      8.0 + 7 * rich,
                      phase,
                  )
        }
      }
      bundles += threads
    }
    val grains = ArrayList<(Double) -> Swarm.Pose?>()
    for ((a, b) in edges) {
      val (p, q) = nodes[a] to nodes[b]
      val long = p.at.distance(q.at)
      repeat((long / 11).toInt()) {
        val at = Vector3d(p.at).lerp(q.at, random.nextDouble())
        grains +=
            grain(at.add(9 * gauss(), 9 * gauss(), 9 * gauss()), random.nextDouble(), null, random)
      }
    }
    // 節に集まる銀河団
    val hearts = ArrayList<(Double) -> Swarm.Pose?>()
    for (n in nodes) {
      val close = exp(-pass(n.at) / 260)
      repeat((10 + 130 * n.mass * n.mass * close).toInt()) {
        val r = 26 * n.mass * random.nextDouble().pow(2.3)
        val y = random.nextDouble(-1.0, 1.0)
        val a = random.nextDouble(2 * PI)
        val k = sqrt(1 - y * y)
        val at = Vector3d(n.at).add(r * k * cos(a), r * y, r * k * sin(a))
        grains += grain(at, random.nextDouble(), n, random)
      }
      hearts += heart(n)
    }
    // 飛んでいる間に目立つものだけを残す。筋は、途中で切れないよう束ごとに選ぶ
    fun score(f: (Double) -> Swarm.Pose?) = (80..126 step 3).sumOf { weight(f(it.toDouble())) }
    fun best(all: List<(Double) -> Swarm.Pose?>, count: Int) =
        all.map { it to score(it) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(count)
            .map { it.first }
    val stars = best(hearts, HEARTS) + best(grains, GRAINS)
    val threads =
        bundles
            .map { bundle -> bundle to bundle.sumOf(::score) / bundle.size }
            .sortedByDescending { it.second }
            .flatMap { it.first }
            .take(WEB - stars.size)
    return stars + threads
  }

  private fun weight(pose: Swarm.Pose?) = (pose?.argb ?: 0).ushr(24).toDouble()

  /** 泡の中心 [voids] から、節と筋を作る。 */
  private fun foam(
      voids: List<Vector3d>,
      middle: Vector3d,
      random: Random,
  ): Pair<List<Node>, List<Pair<Int, Int>>> {
    val near = voids.map { v ->
      voids.filter { it !== v }.sortedBy { it.distanceSquared(v) }.take(22)
    }
    val nodes = ArrayList<Node>()
    val owners = ArrayList<Set<Vector3d>>()
    val seen = HashSet<Set<Vector3d>>()
    for ((i, a) in voids.withIndex()) {
      val n = near[i]
      for (x in n.indices) for (y in x + 1 until n.size) for (z in y + 1 until n.size) {
        val key = setOf(a, n[x], n[y], n[z])
        val c = circumcenter(a, n[x], n[y], n[z]) ?: continue
        val r = c.distanceSquared(a)
        if (r > (VOID * 1.3) * (VOID * 1.3) || c.distance(middle) > REACH) continue
        if (n.any { it !in key && it.distanceSquared(c) < r - 1e-6 } || !seen.add(key)) continue
        nodes += Node(c, .35 + .65 * random.nextDouble().pow(1.5), random.nextDouble(2 * PI))
        owners += key
      }
    }
    // 3つの泡を分け合う節どうしがつながる
    val edges = ArrayList<Pair<Int, Int>>()
    for (i in nodes.indices) for (j in i + 1 until nodes.size) if (
        owners[i].count { it in owners[j] } == 3
    )
        edges += i to j
    return nodes to edges
  }

  private fun circumcenter(a: Vector3d, b: Vector3d, c: Vector3d, d: Vector3d): Vector3d? {
    val (u, v, w) = listOf(b, c, d).map { Vector3d(it).sub(a) }
    val vw = Vector3d(v).cross(w)
    val det = 2 * u.dot(vw)
    if (abs(det) < 1e-3) return null
    return vw.mul(u.lengthSquared())
        .add(Vector3d(w).cross(u).mul(v.lengthSquared()))
        .add(Vector3d(u).cross(v).mul(w.lengthSquared()))
        .div(det)
        .add(a)
  }

  /** 遠いものほど暗く青く沈ませる。 */
  private fun depth(far: Double) = 1 / (1 + (far / 300).pow(2.0))

  /** 筋を作る光の線1本。 */
  private fun thread(
      a: Vector3d,
      b: Vector3d,
      color: Int,
      light: Double,
      width: Double,
      phase: Double,
  ): (Double) -> Swarm.Pose? {
    val middle = Vector3d(a).add(b).mul(.5)
    val soft = width > 5
    return fun(s: Double): Swarm.Pose? {
      val on = webbed(s)
      if (on <= .02) return null
      val eye = eye(s)
      val v = see(middle, eye, 260.0)
      if (v.floor <= 0) return null
      val deep = depth(v.far)
      // 光が筋を伝って、節へ流れこむ
      val flow = if (soft) 1.0 else .84 + .26 * sin(1.3 * s - phase)
      val glow =
          light *
              on *
              v.floor *
              flow *
              (.26 + .74 * deep) *
              if (soft) ramp(v.far, 40.0, 110.0) else ramp(v.far, 9.0, 40.0)
      if (glow < if (soft) .085 else .06) return null
      val from = see(a, eye, 260.0).at
      val to = see(b, eye, 260.0).at
      val reach = from.distance(to).toDouble()
      if (reach < .12 || reach > 30) return null
      val w = (width * v.k).coerceIn(.034, if (soft) 1.2 else if (width > 1) .24 else .15)
      return ray(
          from,
          to,
          w,
          mixColor(0x3C48B8, color, .42 + .68 * deep),
          glow,
          if (soft) 4.5 else 9.0,
      )
    }
  }

  /** 銀河の粒。[node] があれば、その節の銀河団のひとつ。 */
  private fun grain(
      p: Vector3d,
      g: Double,
      node: Node?,
      random: Random,
  ): (Double) -> Swarm.Pose? {
    val along = Vector3f(RIGHT).rotateAxis(random.nextDouble(PI).toFloat(), HOME.x, HOME.y, HOME.z)
    val flat = random.nextDouble(.35, .8)
    val color =
        if (node != null) mixColor(0xFFA838, 0xFFE8B0, g) else if (g < .4) 0xBCC6FF else 0xFFCF90
    return fun(s: Double): Swarm.Pose? {
      val on = webbed(s)
      if (on <= .02) return null
      val v = see(p, eye(s), 260.0)
      if (v.floor <= 0) return null
      val pulse = if (node != null) .80 + .20 * sin(1.5 * s + node.beat) else .92
      val light =
          on * v.floor * pulse * (.5 + .5 * g) * (.42 + .58 * depth(v.far)) * ramp(v.far, 5.0, 18.0)
      if (light < .12) return null
      val size = ((.70 + 1.1 * g * g) * v.k).coerceIn(.055, if (node != null) .15 else .11)
      return speck(Vector3f(v.at).mul(.992f), along, size, flat, color, light)
    }
  }

  /** 節の輝き。芯と細い光条、それを包む淡いにじみ。 */
  private fun heart(n: Node): List<(Double) -> Swarm.Pose?> =
      if (n.mass < .62) emptyList()
      else
          List(LAYERS) { k ->
            fun(s: Double): Swarm.Pose? {
              val on = webbed(s)
              if (on <= .02) return null
              val v = see(n.at, eye(s), 260.0)
              val light = on * v.floor * (.15 + .85 * depth(v.far)) * ramp(v.far, 12.0, 40.0)
              if (light < .22) return null
              val pulse = .86 + .14 * sin(1.5 * s + n.beat)
              val size = (2.0 * n.mass * n.mass * v.k * pulse).coerceIn(.07, .36)
              return sparkle(Vector3f(v.at).mul(.99f), k, size, 0xFFC060, light, 7.0)
            }
          }

  // ---- 帰る先の光

  /** 無数の銀河の中の、帰る先のひと粒。 */
  private fun beacon(): List<(Double) -> Swarm.Pose?> =
      List(LAYERS) { k ->
        fun(s: Double): Swarm.Pose? {
          val on = ramp(s, 116.0, 120.0) * (1 - ramp(s, 134.0, 137.0))
          if (on <= .02) return null
          val v = see(CENTER, eye(s), 260.0)
          val pulse = 1 + .10 * sin(3.0 * s)
          return sparkle(
              Vector3f(v.at).normalize().mul(24.6f),
              k,
              (.15 + .10 * ramp(s, 119.0, 124.0)) * pulse,
              0x9CC8FF,
              on,
              13.0,
          )
        }
      }
}
