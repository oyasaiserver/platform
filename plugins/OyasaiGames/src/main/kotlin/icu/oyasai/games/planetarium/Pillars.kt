package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * わし星雲 M16 の「創造の柱」。長さは光年、原点は3本の柱の根元（x が東、y が上、z が南）。
 *
 * 柱も星雲も星も立体に置き、毎回、見る場所からの向きと隔たりを計算して天井に映す。形は写真に似せた創作。
 */
internal object Pillars {
  /** 地球から見た M16 の向き。南中のころの、南の空。 */
  private val AIM = Sky.horizontal(180.0, 41.2)

  /** 柱を照らす、生まれたての大きな星の群れ。 */
  private val CLUSTER = Vector3d(-.9, 11.0, 6.0)

  /** 柱までの隔たりの対数。遠くでは速く、近くではゆっくり進む。 */
  private val approach =
      Curve(
          16.0 to ln(7000.0),
          26.0 to ln(2600.0),
          34.0 to ln(420.0),
          41.0 to ln(90.0),
          49.0 to ln(27.0),
          58.0 to ln(12.5),
          70.0 to ln(8.0),
      )
  private val lift = Curve(38.0 to .0, 70.0 to 2.7)
  // 柱の手前を、左から右へゆっくり回りこむ。柱の向こうの雲や星とのずれで、奥行きが見える
  private val pathX =
      Curve(
          70.0 to .0,
          84.0 to -.75,
          96.0 to -.35,
          108.0 to .55,
          118.0 to .85,
          134.0 to .15,
          160.0 to -.25,
      )
  private val pathY =
      Curve(
          70.0 to .0,
          84.0 to .15,
          96.0 to .7,
          106.0 to 1.4,
          117.0 to 2.1,
          132.0 to 1.5,
          160.0 to 1.0,
      )
  private val pathZ =
      Curve(
          70.0 to .0,
          84.0 to 1.7,
          97.0 to 2.7,
          107.0 to 3.1,
          117.0 to 2.8,
          132.0 to 1.3,
          160.0 to .2,
      )

  /** 見る場所。 */
  fun eye(s: Double): Vector3d {
    val d = exp(approach(s))
    return Vector3d(
        -AIM.x * d + pathX(s),
        2.4 - AIM.y * d + lift(s) + pathY(s),
        -AIM.z * d + pathZ(s),
    )
  }

  /** 1点を天井へ映したもの。[k] は、その隔たりで1光年が何ブロックに見えるか。 */
  private class View(val at: Vector3f, val far: Double, val k: Double) {
    /** 近すぎるものと、床に近いものを薄める。 */
    val seen = ramp(far, .18, .62) * aboveFloor(at)
  }

  /** 遠いものほど外側に置く。描く順番が、そのまま前後の順になる。 */
  private fun view(p: Vector3d, eye: Vector3d): View {
    val d = Vector3d(p).sub(eye)
    val far = max(1e-4, d.length())
    val r = 22.5 + 7.2 * far / (far + 4)
    return View(Vector3f(d.mul(r / far)), far, r / far)
  }

  private val big =
      Column(Vector3d(2.0, -1.5, .75), Vector3d(1.35, 5.2, .1), .74, .50, .7, 560, 60, .055)
  private val mainJet by lazy { jet(big, Vector3d(.80, .42, -.32), 1.5) }

  fun targets(s: Double) = buildList {
    if (s in 40.0..148.0)
        add(
            Hotspot(
                "pillars.column",
                view(big.core(.76), eye(s)).at,
                4.8,
                0xEBB586,
                1,
                "創造の柱",
                "わし星雲の星が生まれる場所",
                "柱の中はガスとちりが濃く",
                "生まれたばかりの星が隠れています",
            )
        )
    if (s in 81.0..148.0)
        mainJet.first()(s)?.let {
          add(
              Hotspot(
                  "pillars.jet",
                  it.middle(),
                  3.4,
                  0xFFA1BE,
                  4,
                  "原始星ジェット",
                  "若い星が吹き出すガス",
                  "細い流れが周りのガスにぶつかり",
                  "衝撃波ができて光ります",
              )
          )
        }
  }

  fun parts(): List<List<Swarm.Part>> {
    val random = Random(7_000)
    val columns = columns(random)
    val all = ArrayList<List<(Double) -> Swarm.Pose?>>()
    val clouds = clouds(random)
    val stream = List(STREAM) { stream(random, it) }
    // 飛んでいく間の星は、着いてからは星雲の奥の雲になる
    val shared = clouds.mapIndexed { i, cloud ->
      val star = stream.getOrNull(i)
      if (star == null) cloud
      else fun(s: Double) = if (s < 48) star(s) else if (s < 49) null else cloud(s)
    }
    all.addAll(shared.chunked(60))
    all.addAll(sparks(random).chunked(60))
    all.addAll(foot(random).chunked(60))
    for (c in columns) {
      all.addAll(c.skin(random).chunked(60))
      all.add(c.pith())
      all.addAll(c.fibers(random).chunked(60))
      all.addAll(c.rim().chunked(60))
    }
    all.addAll(columns.take(3).map { vapor(random, it) })
    all.addAll(
        listOf(
            mainJet,
            jet(columns[1], Vector3d(-.74, .55, -.2), 1.1),
        )
    )
    all.addAll(cluster(random))
    return all.map { group -> group.map { f -> Swarm.Part { scene -> f(scene.t * 60) } } }
  }

  private val shown = { s: Double -> ramp(s, 27.0, 40.0) * (1 - ramp(s, 143.0, 152.0)) }

  /** なめらかなでこぼこ（およそ -1〜1）。 */
  private fun rough(x: Double, y: Double, z: Double) =
      (sin(1.7 * x + 2.3 * sin(1.1 * y + .4)) +
          sin(2.1 * y + 1.9 * sin(1.3 * z + 1.2)) +
          sin(1.9 * z + 2.1 * sin(1.2 * x + 2.5)) +
          .6 * sin(4.1 * x - 3.3 * y + 2.7 * z)) / 3.0

  // ---- 柱

  private val DUST =
      Palette(
          .0 to 0x120605,
          .18 to 0x2A110A,
          .38 to 0x5A2A14,
          .58 to 0x96552A,
          .78 to 0xCF9450,
          1.0 to 0xF4DCA4,
      )

  /**
   * ガスの柱1本。[base] から [top] まで、ねじれながら細くなり、先は丸い。
   *
   * [wide] は根元の、[head] は頭の半径。
   */
  private class Column(
      val base: Vector3d,
      val top: Vector3d,
      val wide: Double,
      val head: Double,
      val seed: Double,
      val skins: Int,
      val rims: Int,
      val bend: Double,
  ) {
    val length = base.distance(top)
    private val axis = Vector3d(top).sub(base).normalize()
    private val e1 = Vector3d(axis).cross(.0, .0, 1.0).normalize()
    private val e2 = Vector3d(axis).cross(e1).normalize()

    /** 高さ [h]（0〜1）での、柱の芯。 */
    fun core(h: Double): Vector3d {
      val sway = bend * length
      return Vector3d(base)
          .lerp(top, h)
          .add(Vector3d(e1).mul(sway * (sin(3.4 * h + seed) - sin(seed)) * (1 - .3 * h)))
          .add(
              Vector3d(e2).mul(sway * .8 * (sin(4.3 * h + 2 * seed) - sin(2 * seed)) * (1 - .3 * h))
          )
    }

    /** 高さ [h]、まわりの角度 [a] での、芯からの隔たり。 */
    fun radius(h: Double, a: Double): Double {
      val body = wide + (head * .78 - wide) * ramp(h, .0, .62)
      val crown = body + (head - head * .78) * bell(h, .86, .15)
      // 先を丸く閉じる
      val end = max(.0, 1 - ((h - CROWN) / (1 - CROWN)).coerceAtLeast(.0).pow(2))
      val (x, y) = cos(a) to sin(a)
      val lump = .44 * rough(1.6 * x + seed, 2.6 * h * length / 2, 1.6 * y - seed)
      val fine = .09 * rough(4 * x - seed, 9 * h * length / 2, 4 * y + seed)
      return crown * sqrt(end) * (1 + lump + fine)
    }

    fun spot(h: Double, a: Double): Vector3d {
      val r = radius(h, a)
      return core(h).add(Vector3d(e1).mul(r * cos(a))).add(Vector3d(e2).mul(r * sin(a)))
    }

    fun tangent(h: Double) = core(min(1.0, h + .02)).sub(core(max(.0, h - .02))).normalize()

    /** 表面の向き。 */
    fun normal(h: Double, a: Double): Vector3d {
      val low = max(.0, h - .012)
      val high = min(.999, h + .012)
      val up = spot(high, a).sub(spot(low, a))
      val round = spot(h, a + .08).sub(spot(h, a - .08))
      val n = up.cross(round).normalize()
      val out = Vector3d(e1).mul(cos(a)).add(Vector3d(e2).mul(sin(a)))
      return if (n.dot(out) + .4 * n.dot(axis) * ramp(h, .8, 1.0) < 0) n.negate() else n
    }

    /** 柱の表面。奥を隠す濃い塵で、星の群れに向いた側ほど明るい。 */
    fun skin(random: Random) =
        List(skins) { i ->
          // 根元より先のほうを細かく
          val h = (1 - ((i + .5) / skins).pow(.95)) * .985
          val a = i * 2.399963 + random.nextDouble(-.3, .3)
          val p = spot(h, a)
          val n = normal(h, a)
          val light = Vector3d(CLUSTER).sub(p).normalize()
          // 細かなでこぼこで色が跳ねないよう、柱のおおまかな向きを混ぜる
          val broad =
              Vector3d(p)
                  .sub(core(h))
                  .normalize()
                  .add(Vector3d(axis).mul(.8 * ramp(h, .8, 1.0)))
                  .normalize()
                  .dot(light)
          val lit = max(.0, .22 * n.dot(light) + .78 * broad)
          val grain = rough(3.1 * p.x + seed, 3.1 * p.y, 3.1 * p.z)
          val tone = .10 + .58 * lit + .12 * grain + .13 * ramp(h, .5, 1.0)
          // 目の前では1枚が大きく見えるので、となりとの色の差を抑える
          val even = .12 + .46 * max(.0, broad) + .12 * ramp(h, .5, 1.0)
          val along = tangent(h)
          val size = min(.75 * (wide + head), 1.9 * sqrt(PI * (wide + head) * length / skins))
          // 先端の板は小さくし、頭の中ほどへ寄せて、丸みの外へ角を出さない
          val tip = ramp(h, CROWN - .06, 1.0)
          val middle = core(min(h, .90))
          val small = 1 - .55 * tip
          // 根元は塵の海へ溶けこませる
          val root = ramp(h, -.02, .13)
          val soft = random.nextDouble()
          val turn = random.nextDouble() * 40
          { s: Double ->
            val eye = eye(s)
            val face = Vector3d(eye).sub(p).normalize().dot(n)
            // 横から見える所の板は、角が輪郭からはみ出さないよう内側へ寄せる
            val v =
                view(Vector3d(p).lerp(middle, .16 + .50 * (1 - Show.clamp(face)) + .05 * tip), eye)
            val on = shown(s) * v.seen * root
            if (face < -.25 || on <= .01 || size * v.k < .05) null
            else {
              val w = size * small * v.k
              // 縁に近い面ほど、奥の光が透けて暖かく明るむ
              val edge = (1 - abs(face)).pow(3)
              val close = ramp(w, 2.5, 7.0)
              val color = DUST(tone + (even - tone) * .8 * close + .13 * edge * (1 - .6 * close))
              glow(
                  v.at,
                  v.towards(p, along, eye),
                  w * (1.15 + .35 * soft - .3 * tip),
                  w * (.42 + .58 * max(.0, face)),
                  turn,
                  color,
                  .62 * on,
              )
            }
          }
        }

    /** 表面を流れるガスの筋。柱に沿ってうねり、光の当たる側ほど黄金に、縁では青緑に光る。 */
    fun fibers(random: Random) =
        List(skins * 7 / 5) { i ->
          val n = skins * 7 / 5
          val h = (1 - ((i + .5) / n).pow(.9)) * .985
          val a = i * 2.399963 + random.nextDouble(-.4, .4)
          val g = random.nextDouble()
          val long = min(.45 * length, .22 + .34 * g) / length
          // 筋は、でこぼこの谷に沿って少しずつ斜めに流れる
          val lean = .55 * rough(1.3 * h * length + seed, 1.4 * cos(a), 1.4 * sin(a) + seed)
          val p = spot(h, a)
          val low = spot(max(.0, h - long), a - lean * .5)
          val high = spot(min(.995, h + long * (1 - .5 * ramp(h, .8, 1.0))), a + lean * .5)
          val normal = normal(h, a)
          val light = Vector3d(CLUSTER).sub(p).normalize()
          val broad =
              Vector3d(p)
                  .sub(core(h))
                  .normalize()
                  .add(Vector3d(axis).mul(.8 * ramp(h, .8, 1.0)))
                  .normalize()
                  .dot(light)
          val lit = ramp(broad, -.35, .95)
          val grain = rough(4.6 * p.x + seed, 3.4 * p.y, 4.6 * p.z)
          val fine = i % 3 == 0
          val wide = (if (fine) .012 + .014 * g else .034 + .036 * g) * (wide + head)
          val tone =
              .07 +
                  .72 * lit * lit +
                  .20 * grain +
                  .12 * ramp(h, .5, 1.0) +
                  if (fine) .10 * g + .10 * lit else .0
          val root = ramp(h, .0, .16) * 1.0
          { s: Double ->
            val eye = eye(s)
            val face = Vector3d(eye).sub(p).normalize().dot(normal)
            val v = view(p, eye)
            val on = shown(s) * v.seen * root * ramp(face, -.12, .10)
            val size = wide * (.35 + .65 * Show.clamp(face)) * v.k * 2
            if (on <= .10 || (if (fine) 3.0 else 1.2) > v.k) null
            else {
              val edge = (1 - Show.clamp(face)).pow(2.2)
              val glint = .86 + .14 * sin(.8 * s + 9 * g + 5 * h)
              val dust = DUST((tone + .16 * edge * lit) * glint)
              val color = mixColor(dust, if (grain > .1) 0xF2C66C else 0x6CD8BE, .42 * edge * lit)
              ray(
                  view(low, eye).at.mul(.997f),
                  view(high, eye).at.mul(.997f),
                  max(.04, size),
                  color,
                  (if (fine) .62 else .40) * on,
                  6.0,
              )
            }
          }
        }

    /** 表面の板のすき間から奥が見えないよう、芯に沿って置く濃い塵。 */
    fun pith(): List<(Double) -> Swarm.Pose?> {
      val n = max(4, (length * 3).toInt())
      return List(n) { i ->
        val h = .05 + .90 * i / (n - 1)
        val r = (0 until 6).minOf { radius(h, it * PI / 3) }
        val p = core(h)
        val along = tangent(h)
        val turn = .8 + .5 * (i % 3)
        { s: Double ->
          val eye = eye(s)
          val v = view(p, eye)
          val on = shown(s) * v.seen * ramp(h, .0, .13)
          if (on <= .05) null
          else
              glow(
                      v.at,
                      v.towards(p, along, eye),
                      min(16.0, (2.6 - 1.4 * ramp(h, .8, .95)) * r * v.k),
                      1.7 * r * v.k,
                      turn,
                      DUST(.17),
                      .85 * on,
                  )
                  .takeIf { length > 2 }
        }
      }
    }

    /** 紫外線に焼かれて光る輪郭。見る場所が変わるたびに、横から見える縁をたどり直す。 */
    fun rim(): List<(Double) -> Swarm.Pose?> =
        (0 until rims).flatMap { i ->
          val h = 1 - ((i + .5) / rims).pow(1.15)
          val step = 1.15 * 1.15 * ((i + .5) / rims).pow(.15) / rims
          listOf(-1, 1).flatMap { side ->
            List(RIM) { layer ->
              { s: Double -> edge(s, h, step, side, layer, i) }
            }
          }
        }

    private fun edge(
        s: Double,
        h: Double,
        step: Double,
        side: Int,
        layer: Int,
        i: Int,
    ): Swarm.Pose? {
      val on = shown(s)
      if (on <= 0) return null
      val eye = eye(s)
      val out = tangent(h).cross(Vector3d(eye).sub(core(h))).normalize().mul(side.toDouble())
      val a = atan2(out.dot(e2), out.dot(e1))
      val swell = listOf(1.04, 1.0, .985, .90, 1.035, .955)[layer]
      fun point(k: Double): Vector3d = core(k).lerp(spot(k, a), swell)
      val here = point(h)
      val v = view(here, eye)
      if (v.seen <= 0 || (if (layer > 3) 3.0 else .5) > v.k) return null
      val light = Vector3d(CLUSTER).sub(here).normalize()
      val facing = Vector3d(out).add(tangent(h).mul(.9 * ramp(h, .82, 1.0))).normalize().dot(light)
      val lit = (.10 + .90 * ramp(facing, -.30, .75)) * (.35 + .65 * ramp(h, .05, .7))
      val flicker = .88 + .12 * sin(.9 * s + 7 * h + seed)
      // 筋を長めに重ね、つなぎ目の段をなくす
      val span = step * if (layer == 0) 1.0 else 2.1
      val low = view(point(max(.0, h - span)), eye).at
      val high = view(point(min(.9995, h + span)), eye).at
      // 表面の板より、わずかに手前へ
      low.mul(.994f)
      high.mul(.994f)
      val reach = low.distance(high).toDouble()
      if (reach < .03) return null
      val far = v.k * (wide + head) / 2
      val hue = .5 + .5 * rough(2 * here.x + seed, 2.4 * here.y, 2 * here.z)
      // ちぎれ雲のように、所々で明るく太く、所々で消える
      val patch = Show.clamp(.46 + .95 * rough(3.3 * here.y + seed, 2.1 * here.x + 4, 2.6 * here.z))
      if (layer == 3) {
        // 輪郭に沿わせた塵の帯。表面の板の角を隠し、縁をなめらかにつなぐ
        val mid = Vector3f(low).add(high).mul(.5f / .994f)
        val tone = .15 + .30 * ramp(facing, -.2, .9) + .05 * hue
        return Swarm.Pose(
            Cut.needle(reach * 1.5, min(far * .26, reach * .5))
                .at(mid, Sky.facing(mid, high.sub(low))),
            Swarm.argb(DUST(tone), .60 * on * v.seen * ramp(h, .0, .13)),
        )
      }
      // 弱い光を重ねると、かえって奥の星雲が暗くなって黒い縁取りに見える
      if (lit * on * v.seen < .45 && layer == 0 || lit * on * v.seen < .22) return null
      return when (layer) {
        0 -> {
          val mid = Vector3f(low).add(high).mul(.5f)
          glow(
              mid,
              high.sub(low),
              reach * 1.7,
              min(reach * 1.6, far * .60),
              i * .9,
              mixColor(0x1FA48C, 0x2C7FB8, hue),
              (.11 + .07 * patch) * lit * on * v.seen,
          )
        }
        1 ->
            ray(
                low,
                high,
                far * (.07 + .09 * patch),
                mixColor(0x45D8BE, 0xF0B050, hue),
                (.18 + .22 * patch) * lit * on * v.seen,
                6.0,
            )
        // 白く焼けた芯と、その内と外を流れる、青緑と黄金の細い筋
        2 ->
            ray(
                low,
                high,
                max(.035, far * (.014 + .022 * patch)),
                mixColor(0xD8FFE8, 0xFFE9B0, hue),
                (.14 + .80 * patch) * lit * flicker * on * v.seen,
                9.0,
            )
        else ->
            ray(
                low,
                high,
                max(.035, far * (.012 + .026 * (1 - patch))),
                if (layer == 4) 0x4FE0DC else 0xF6BE5C,
                (.62 - .30 * patch) * lit * flicker * on * v.seen,
                9.0,
            )
      }
    }
  }

  private const val RIM = 6
  private const val CROWN = .91

  /** 板の長いほうを向ける先。 */
  private fun View.towards(p: Vector3d, along: Vector3d, eye: Vector3d): Vector3f {
    val next = view(Vector3d(p).add(Vector3d(along).mul(.05 * far)), eye).at
    return next.sub(view(p, eye).at)
  }

  private fun columns(random: Random): List<Column> {
    val middle =
        Column(Vector3d(-.02, -1.5, 2.55), Vector3d(-.45, 3.8, 1.9), .60, .38, 2.9, 370, 46, .06)
    val small =
        Column(Vector3d(-2.02, -1.5, .35), Vector3d(-1.45, 2.6, -.2), .52, .31, 5.1, 280, 38, .07)
    // 先端から突き出す、指のような小さな塊。中で星が生まれている
    val fingers =
        listOf(big to 3, middle to 1, small to 1).flatMap { (c, n) ->
          List(n) { k ->
            val h = .72 + .24 * (k + .5) / n
            val a = 2.4 * k + c.seed
            val root = c.core(h).lerp(c.spot(h, a), .6)
            val out =
                c.normal(h, a)
                    .mul(.55)
                    .add(Vector3d(CLUSTER).sub(root).normalize().mul(.9))
                    .normalize()
            val long = c.head * random.nextDouble(.9, 1.7)
            Column(
                root,
                Vector3d(root).add(out.mul(long)),
                c.head * .24,
                c.head * .17,
                c.seed + 3 * k,
                34,
                8,
                .05,
            )
          }
        }
    return listOf(big, middle, small) + fingers
  }

  /** 柱の根元から下へ広がる、暗い塵の山。 */
  private fun foot(random: Random) =
      List(FOOT) { i ->
        val u = ((i + .5) / FOOT).pow(.8)
        val a = i * 2.399963
        val r = (1.2 + 5.0 * u) * sqrt((i * .7548777) % 1)
        val p =
            Vector3d(
                1.9 * r * cos(a),
                -.55 - 6.5 * u + .5 * rough(1.1 * r * cos(a), 1.0, 1.1 * r * sin(a)),
                1.0 + r * sin(a),
            )
        val tone = .16 + .10 * rough(1.4 * p.x, p.y, 1.4 * p.z) - .06 * u
        val thin = (1 - u).pow(1.1) * (.78 + .5 * rough(.8 * p.x + 2, .8 * p.y, .8 * p.z))
        val g = random.nextDouble() + .0
        { s: Double ->
          val v = view(p, eye(s))
          val w = (1.1 + .7 * g + 1.2 * u) * v.k
          val on = shown(s) * v.seen * thin
          if (on <= .05 || w < .1) null
          else
              Swarm.Pose(
                  Cut.needle(min(w * 2.3, 18.0), min(w * .72, 6.0))
                      .at(v.at, Sky.facing(v.at, LEVEL_X).rotateZ(((g - .5) * 1.7).toFloat())),
                  Swarm.argb(DUST(tone), .42 * on),
              )
        }
      }

  private const val FOOT = 210

  /** 焼かれた表面から流れ出す、薄いガスの筋。 */
  private fun vapor(random: Random, c: Column) =
      List(if (c.length > 5.5) 36 else 20) { i ->
        val h = .25 + .74 * random.nextDouble().pow(.6)
        val a = random.nextDouble(2 * PI)
        val p = c.spot(h, a)
        val n = c.normal(h, a)
        val light = Vector3d(CLUSTER).sub(p).normalize()
        val way = Vector3d(n).mul(.8).add(Vector3d(light).mul(.6)).normalize()
        val lit = ramp(n.dot(light), -.1, .7)
        val phase = random.nextDouble()
        val long = random.nextDouble(.25, .7) * c.head * 2
        { s: Double ->
          val u = (phase + s / 9) % 1
          val eye = eye(s)
          val from = view(Vector3d(p).add(Vector3d(way).mul(long * .5 * u)), eye)
          val to = view(Vector3d(p).add(Vector3d(way).mul(long * (.5 * u + .8))), eye).at
          val on = shown(s) * from.seen * lit * sin(PI * u)
          if (on < .25) null
          else
              ray(
                  from.at,
                  to,
                  .045 * c.head * 2 * from.k,
                  if (i % 3 == 0) 0xBFE8A8 else 0x5FD8D0,
                  .30 * on,
                  14.0,
              )
        }
      }

  /** 生まれたての星が、両側へ吹き出す細いガスの流れ（ハービッグ・ハロー天体）。 */
  private fun jet(c: Column, way: Vector3d, long: Double): List<(Double) -> Swarm.Pose?> {
    val root = c.core(.93)
    way.normalize()
    return List(2 * JET) { i ->
      val side = if (i < JET) 1.0 else -1.0
      val k = i % JET
      { s: Double ->
        val eye = eye(s)
        val on = shown(s) * ramp(s, 76.0, 84.0)
        fun at(d: Double) = view(Vector3d(root).add(Vector3d(way).mul(side * d * long)), eye)
        val v = at(.4)
        when {
          on * v.seen <= .02 -> null
          k < 5 -> {
            // 根元から先へ、少しずつ短く明るく重ねる
            val reach = 1.0 - .16 * k
            val color = mixColor(0xFF6E8C, 0xFFF2E8, k / 4.0)
            ray(
                at(.0).at,
                at(reach).at,
                max(.05, (.052 - .010 * k) * v.k),
                color,
                (.26 + .18 * k) * on * v.seen,
                22.0,
            )
          }
          else -> {
            // 流れの中の明るい節と、先端の衝撃波
            val d = (.18 + .27 * (k - 5) + .02 * s) % 1.05 + .06
            val knot = at(d)
            val size = (.020 + .020 * d) * knot.k
            glow(
                knot.at,
                at(d + .05).at.sub(knot.at),
                size * 2.6,
                size * 1.2,
                k * .7,
                mixColor(0xFFD8E4, 0x7FE8FF, d),
                on * knot.seen * sin(PI * min(1.0, d / 1.12)),
            )
          }
        }
      }
    }
  }

  private const val JET = 9

  // ---- まわりの空

  private const val CLOUDS = 1330
  private const val STREAM = 420

  /** 柱の奥で光る水素・硫黄・酸素のガス。 */
  private fun clouds(random: Random) =
      List(CLOUDS) { i ->
        val y = 1 - 1.55 * ((i * .61803399) % 1)
        val a = 40 * random.nextDouble()
        val g = random.nextDouble()
        val r = 11 + 11 * g
        val k = sqrt(max(.0, 1 - y * y))
        val p = Vector3d(r * k * cos(a), 3 + r * y * .9, 3.5 + r * k * sin(a))
        // 重なる板どうしの色がそろうよう、奥行きによらず向きだけで色を決める
        val q = Vector3d(k * cos(a), .9 * y, k * sin(a)).mul(16.5).add(.0, 3.0, 3.5)
        val hue = .5 + .5 * rough(.15 * q.x + 1, .15 * q.y + 3, .15 * q.z)
        val fold = .5 + .5 * rough(.26 * q.x + 5, .26 * q.y, .26 * q.z + 2)
        val near = exp(-q.distanceSquared(Vector3d(-.5, 7.0, 13.0)) / 160)
        val tone =
            Palette(
                .0 to 0x1F5CB0,
                .3 to 0x22A4B0,
                .52 to 0x52C49A,
                .7 to 0xDCBC62,
                .85 to 0xE08048,
                1.0 to 0xC2446A,
            )(hue)
        val bright = (.22 + .95 * fold.pow(1.4)) * (.42 + 1.25 * near)
        // 板の縁の明るさの差は、重なる枚数が多いほど目立たない
        val size = 6.6 + 4.4 * random.nextDouble()
        // 色のむらの等高線に沿わせた、両端の細い長い光。重なると、流れる雲の筋になる
        fun shade(x: Double, y: Double, z: Double) = rough(.10 * x + 1, .10 * y + 3, .10 * z)
        fun rise(x: Double, y: Double, z: Double) =
            shade(q.x + x, q.y + y, q.z + z) - shade(q.x - x, q.y - y, q.z - z)
        val along =
            Vector3d(rise(.2, .0, .0), rise(.0, .2, .0), rise(.0, .0, .2))
                .cross(k * cos(a), y, k * sin(a))
                .normalize()
        val slim = .24 + .14 * g
        { s: Double ->
          val v = view(p, eye(s))
          val on =
              ramp(s, 24.0, 36.0) *
                  (if (i < STREAM) ramp(s, 49.0, 57.0) else 1.0) *
                  (1 - ramp(s, 142.0, 151.5)) *
                  aboveFloor(v.at)
          val w = min(size * v.k, 25.0)
          if (on <= .02 || w < .07) null
          else
              Swarm.Pose(
                  Cut.needle(w * (1.15 + .5 * ramp(v.k, 1.0, 4.0)), w * slim)
                      .at(v.at, Sky.facing(v.at, v.towards(p, along, eye(s)))),
                  Swarm.argb(Projector.dim(tone, Show.clamp(.90 * bright)), .125 * on),
              )
        }
      }

  /** 飛んでいく間、後ろへ流れる星。進んだ割合だけ、奥から手前へ送る。 */
  private fun stream(random: Random, i: Int): (Double) -> Swarm.Pose? {
    val a = i * 2.399963
    val wide = .10 + 1.5 * sqrt(random.nextDouble())
    val phase = random.nextDouble()
    val g = random.nextDouble()
    val color = if (i % 5 == 0) 0xFFD9A8 else if (i % 5 == 1) 0xA8C6FF else 0xF4F6FF
    val right = Vector3f(-1f, 0f, 0f)
    val up = Vector3f(right).cross(AIM).negate()
    val side = Vector3f(right).mul((wide * cos(a)).toFloat()).add(up.mul((wide * sin(a)).toFloat()))
    return { s: Double ->
      if (s < 17 || s > 47) null
      else {
        fun depth(q: Double): Double {
          val x = (phase + (approach(q) - ln(7000.0)) / 2.1) % 1
          return if (x < 0) x + 1 else x
        }
        fun at(z: Double) =
            Vector3f(AIM).mul((5.0 * z * z + .03).toFloat()).add(side).normalize().mul(28f)
        val z = depth(s)
        val speed = Show.clamp((approach(s - .5) - approach(s + .5)) / .42)
        val head = at(z)
        val on =
            ramp(s, 17.0, 23.0) *
                (1 - ramp(s, 40.0, 47.0)) *
                ramp(z, .0, .12) *
                (1 - ramp(z, .75, 1.0)) *
                aboveFloor(head)
        val tail = at(min(1.0, z + .012 + .06 * speed))
        val long = head.distance(tail).toDouble()
        if (on <= .03) null
        else if (long < .22) dot(head, .07 + .07 * g, color, on * (.4 + .6 * g), i * .7)
        else ray(head, tail, .05 + .06 * g, color, on * (.35 + .55 * g), 7.0)
      }
    }
  }

  /** 星雲の中に散らばる、小さな星。 */
  private fun sparks(random: Random) =
      List(SPARKS) { i ->
        fun gauss() = (random.nextDouble() + random.nextDouble() + random.nextDouble() - 1.5) / 1.5
        // 3つに1つは、星の群れのまわりに集まる
        val p =
            if (i % 3 == 0) Vector3d(CLUSTER).add(5.0 * gauss(), 4.0 * gauss(), 4.0 * gauss())
            else
                Vector3d(
                    random.nextDouble(-13.0, 13.0),
                    random.nextDouble(-1.0, 15.0),
                    random.nextDouble(-9.0, 15.0),
                )
        val g = random.nextDouble()
        val color =
            if (i % 3 == 0) 0xBCD6FF else listOf(0xFFE2BC, 0xE8F0FF, 0xFFBFA0, 0xC8DCFF)[i % 4]
        { s: Double ->
          val v = view(p, eye(s))
          val on = ramp(s, 34.0, 46.0) * (1 - ramp(s, 145.0, 153.0)) * v.seen
          val twinkle = .85 + .15 * sin(2.1 * s + i)
          if (on <= .02) null
          else
              dot(
                  v.at,
                  (.045 + .10 * g * g) * (1 + 2.2 / (v.far + 1.5)),
                  color,
                  on * (.35 + .65 * g) * twinkle,
                  i * .7,
              )
        }
      }

  private const val SPARKS = 380

  /** 若い大質量星の群れ。 */
  private fun cluster(random: Random) =
      List(GIANTS) { n ->
        fun gauss() = (random.nextDouble() + random.nextDouble() + random.nextDouble() - 1.5) / 1.5
        val spread = if (n < 6) 1.0 else 3.2
        val p =
            Vector3d(CLUSTER).add(spread * 1.5 * gauss(), spread * 1.1 * gauss(), spread * gauss())
        val size = if (n < 6) random.nextDouble(.32, .50) else random.nextDouble(.11, .24)
        val color = if (n % 7 == 5) 0xFFD0A0 else 0x9FC4FF
        List(LAYERS) { k ->
          { s: Double ->
            val v = view(p, eye(s))
            val on = ramp(s, 40.0, 52.0) * (1 - ramp(s, 146.0, 154.0)) * aboveFloor(v.at)
            val pulse = 1 + .12 * sin(1.9 * s + 2.4 * n) + .06 * sin(4.7 * s + 1.7 * n)
            val near = (12 / (v.far + 2)).coerceIn(.3, 1.5)
            sparkle(v.at, k, size * pulse * near, color, on, 13.0)
          }
        }
      }

  private const val GIANTS = 32
}
