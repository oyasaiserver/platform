package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * ベテルギウスの超新星爆発と、あとに残るパルサー星雲。長さは、爆発した星までの隔たりを1とする。
 *
 * 星雲の筋は立体に置き、膨らむにつれて手前の殻が頭上へ迫る。広がる速さと、パルサーの回る速さは、見えるように変えてある。
 */
internal object Supernova {
  val star = Catalog.named.getValue("ベテルギウス")

  /** 中心核がつぶれ始める時刻と、爆発の時刻。 */
  const val COLLAPSE = 32.6
  const val FLASH = 34.0

  /** 光の束が正面へ来る、最初の時刻と間隔。曲の拍と合わせる。 */
  const val PULSE = 105.0
  const val PERIOD = 3.0
  private const val LAST = 160.0

  /** ある時刻の、星のある向きとその左右・上下。 */
  private class Frame(val s: Double, scene: Show.Scene) {
    val ahead: Vector3f = scene.rotation.transform(Vector3f(star.body.direction)).normalize()
    val right: Vector3f = Vector3f(0f, 1f, 0f).cross(ahead).negate().normalize()
    val up: Vector3f = Vector3f(right).cross(ahead).negate()
    val grown = grow(s)
    private val turn = .012 * (s - 60)
    private val lean = .16 * sin(.045 * (s - 60))
    val lit = ramp(s, 35.5, 41.5) * (1 - ramp(s, 147.0, 160.0))

    /** 星雲の中の点 [p]（中心が原点、外の殻が1）を、天井へ映す。 */
    fun see(p: Vector3d, size: Double = grown) =
        place(Vector3d(p).rotateY(turn).rotateX(lean).mul(size))

    fun place(q: Vector3d): Seen {
      val z = 1 + q.z
      val far = max(1e-6, sqrt(q.x * q.x + q.y * q.y + z * z))
      val r = 23.0 + 6.4 * far / (far + .8)
      val at =
          Vector3f(ahead)
              .mul(z.toFloat())
              .add(Vector3f(right).mul(q.x.toFloat()))
              .add(Vector3f(up).mul(q.y.toFloat()))
              .mul((r / far).toFloat())
      return Seen(at, far, r / far)
    }

    /** 星から角度 [a]（ラジアン）だけ離れた、まわりの向き [t] の点。 */
    fun around(a: Double, t: Double, radius: Double): Vector3f =
        Vector3f(ahead)
            .mul(cos(a).toFloat())
            .add(Vector3f(right).mul((sin(a) * cos(t)).toFloat()))
            .add(Vector3f(up).mul((sin(a) * sin(t)).toFloat()))
            .mul(radius.toFloat())
  }

  /** 天井に映した点。[k] は、その隔たりで長さ1が何ブロックに見えるか。 */
  private class Seen(val at: Vector3f, val far: Double, val k: Double) {
    val floor = aboveFloor(at)
  }

  private val grow =
      Curve(
          34.0 to .02,
          37.0 to .13,
          42.0 to .26,
          52.0 to .45,
          66.0 to .64,
          84.0 to .84,
          104.0 to .95,
          166.0 to 1.06,
      )

  @Volatile private var last: Pair<Show.Scene, Frame>? = null

  private fun frame(scene: Show.Scene): Frame =
      last?.takeIf { it.first === scene }?.second
          ?: Frame(scene.t * 60, scene).also { last = scene to it }

  /** 先に送る、速い光の組の数。 */
  const val SWIFT = 1
  private const val FLASHES = 3

  fun targets(scene: Show.Scene) = buildList {
    val f = frame(scene)
    val s = f.s
    if (s in 8.0..FLASH - .4)
        add(
            Hotspot(
                "nova.giant",
                f.around(.0, .0, 27.0),
                max(3.0, Math.toDegrees(radius(s))),
                0xFF987A,
                0,
                "ベテルギウス",
                "オリオン座の赤色超巨星",
                "星の最期を想像した場面です",
                "爆発の時期は分かっていません",
            )
        )
    if (s in 96.0..160.0)
        add(
            Hotspot(
                "nova.pulsar",
                f.around(.0, .0, 23.2),
                3.0,
                0xB7DDFF,
                4,
                "パルサー",
                "高速で自転する中性子星",
                "爆発の後に中性子星が残ったと",
                "仮定して描いています",
            )
        )
    if (waking(s) > .5)
        add(
            Hotspot(
                "nova.beam",
                f.place(pole(phase(s)).mul(.38)).at,
                4.0,
                0x83DFFF,
                3,
                "パルサーの光束",
                "ジェットのように伸びる磁極からの光",
                "灯台のように光がこちらを向くたび",
                "規則正しいパルスが届きます",
            )
        )
  }

  fun parts(): List<List<Swarm.Part>> {
    val random = Random(1_054)
    val beams = halo() + pulsar() + beam(random, 1.0) + beam(random, -1.0)
    val giant = giant(random)
    val flash = flash(random)
    val threads = remnant(random)
    val clouds = clouds(random)
    val rings = wisps(random)
    // 閃光の板は、消えきってから星雲の筋になる。星だった板は、パルサーのまわりの輪になる
    val shared =
        List(max(flash.size, threads.size)) { i ->
          val (a, b) = flash.getOrNull(i) to threads.getOrNull(i)
          val from = if (i < flash.size) 42.5 else 34.5
          fun(f: Frame): Swarm.Pose? =
              if (f.s < 41.5) a?.invoke(f) ?: if (f.s >= from) b?.invoke(f) else null
              else if (f.s >= from) b?.invoke(f) else null
        }
    val star =
        List(max(giant.size, rings.size)) { i ->
          val (a, b) = giant.getOrNull(i) to rings.getOrNull(i)
          fun(f: Frame) = if (f.s < 60) a?.invoke(f) else b?.invoke(f)
        }
    fun part(f: (Frame) -> Swarm.Pose?) = Swarm.Part { f(frame(it)) }
    // 閃光の板は、続けて送る3つの組に分ける。ばらばらに明るくすると、1枚ずつの形が見える
    val burst = shared.take(flash.size).chunked(flash.size / FLASHES + 1)
    return listOf(beams.map(::part)) +
        burst.map { it.map(::part) } +
        (star + shared.drop(flash.size) + clouds).map { listOf(part(it)) }
  }

  // ---- 年老いた星

  /** 星の見かけの半径（ラジアン）。だんだん膨れ、不規則に脈打ち、最後につぶれる。 */
  private fun radius(s: Double): Double {
    val swell = Curve(3.0 to .006, 9.0 to .016, 18.0 to .050, 27.0 to .078, 32.0 to .092)(s)
    val throb =
        1 +
            .05 * sin(1.3 * s) * ramp(s, 6.0, 14.0) +
            .13 * sin(2.9 * s + 1.4 * sin(.9 * s)) * ramp(s, 21.0, 29.0)
    val fall = ((s - COLLAPSE) / (FLASH - .35 - COLLAPSE)).coerceIn(.0, 1.0)
    return swell * throb * (1 - fall * fall * .985)
  }

  /** 大きく暗くなる、死の前ぶれ。 */
  private fun dimming(s: Double) =
      1 - .55 * bell(s, 22.0, 2.0) - .25 * bell(s, 28.6, .7) - .3 * bell(s, 30.6, .6)

  private val COAL =
      Palette(
          .0 to 0x2A0503,
          .25 to 0x7A1408,
          .5 to 0xD03A12,
          .72 to 0xFF7A2C,
          .9 to 0xFFB866,
          1.1 to 0xFFF0CC,
      )

  private fun giant(random: Random): List<(Frame) -> Swarm.Pose?> {
    // 外側の暗い縁から中心の明るい所へ、少しずつ回しながら重ねる
    val body =
        List(44) { k ->
          val share = 1 - k / 44.0
          fun(f: Frame): Swarm.Pose? {
            val s = f.s
            if (s < 5 || s > FLASH) return null
            val on = ramp(s, 5.0, 8.0) * (1 - ramp(s, FLASH - .4, FLASH))
            val size = 2 * radius(s) * 27 * share.pow(.62)
            val heat = (.24 + .62 * (1 - share * share)) * dimming(s)
            return glow(
                f.around(.0, .0, 27.6 - .02 * k),
                f.right,
                size,
                size,
                k * 2.4,
                COAL(heat),
                on * if (k < 4) .20 else .34,
            )
          }
        }
    // 湧き上がるガスの筋
    val cells =
        List(230) { i ->
          val r = sqrt((i + .5) / 230) * .97
          val a = i * 2.399963
          val g = random.nextDouble()
          val spin = random.nextDouble(-1.0, 1.0)
          fun(f: Frame): Swarm.Pose? {
            val s = f.s
            if (s < 9 || s > FLASH - .3) return null
            val big = radius(s)
            val t = a + .05 * s
            // 縁では輪郭に沿わせ、内側では渦を巻かせる
            val way = t + PI / 2 + (1 - r) * 2.2 * spin + .5 * sin(.7 * s + 9 * g) * (1 - r)
            val long = big * (.16 + .16 * g) * (1 - .3 * r)
            val (x, y) = r * cos(t) * big to r * sin(t) * big
            val (dx, dy) = long * cos(way) to long * sin(way)
            fun at(u: Double) =
                Vector3f(f.ahead)
                    .add(Vector3f(f.right).mul((x + u * dx).toFloat()))
                    .add(Vector3f(f.up).mul((y + u * dy).toFloat()))
                    .normalize()
                    .mul(26.6f)
            val boil = .5 + .5 * sin(5 * x / big + 1.3 * s + 7 * g) * cos(4.4 * y / big - .9 * s)
            val heat = (.30 + .62 * boil * (1 - .55 * r * r) + .12 * (1 - r)) * dimming(s)
            val on = ramp(s, 9.0, 14.0) * (1 - ramp(s, FLASH - .8, FLASH - .3))
            return ray(at(-1.0), at(1.0), long * 27 * .55, COAL(heat), on * (.20 + .34 * boil), 2.6)
          }
        }
    // 星から離れていく塵の衣と、淡いにじみ
    val dust =
        List(130) { i ->
          val a = i * 2.399963
          val g = random.nextDouble()
          fun(f: Frame): Swarm.Pose? {
            val s = f.s
            if (s < 6 || s > FLASH - .2) return null
            val big = radius(min(s, COLLAPSE))
            val u = (g + s / 11) % 1
            val away = big * (.95 + 1.9 * u)
            val span = .22 + .2 * g
            val fall = 1 - ramp(s, COLLAPSE, COLLAPSE + .8)
            val on = ramp(s, 6.0, 12.0) * sin(PI * u) * fall * (.4 + .6 * dimming(s))
            if (on < .08) return null
            return ray(
                f.around(away, a - span, 27.9),
                f.around(away * (1 + .12 * g), a + span, 27.9),
                big * 27 * (.12 + .22 * g),
                mixColor(0xB83A16, 0x4A140C, u),
                .20 * on,
                3.0,
            )
          }
        }
    val shine =
        List(LAYERS) { k ->
          fun(f: Frame): Swarm.Pose? {
            val s = f.s
            if (s > 14) return null
            val on = ramp(s, 1.0, 3.5) * (1 - ramp(s, 10.0, 13.0))
            val pulse = 1 + .16 * sin(2.6 * s)
            return sparkle(f.around(.0, .0, 27.0), k, .22 * pulse, 0xFF8A4A, on, 11.0)
          }
        }
    // つぶれる一瞬、細い輪が中心へ縮む
    val ring =
        List(96) { i ->
          val a = 2 * PI * i / 48
          fun(f: Frame): Swarm.Pose? {
            val age = f.s - COLLAPSE - if (i < 48) .0 else .28
            if (age < .0 || f.s > FLASH - .05) return null
            val r = .62 * (1 - age / 1.35).coerceAtLeast(.0).pow(.8) + .003
            val on = ramp(age, .0, .3) * .5
            return ray(f.around(r, a - .085, 27.0), f.around(r, a + .085, 27.0), .05, 0x9CC8FF, on)
          }
        }
    return shine + body + cells + dust + ring
  }

  // ---- 爆発の光

  private const val RAYS = 1350

  private fun flash(random: Random): List<(Frame) -> Swarm.Pose?> {
    val rays =
        List(RAYS) { i ->
          val a = i * 2.399963 + random.nextDouble(-.02, .02)
          val g = random.nextDouble()
          val soft = i % 7 < 5
          // 内側ほど込み合わせ、外側ほど長く広くする
          val from = 1.95 * ((i * .7548777) % 1).pow(if (soft) .85 else 1.5)
          val long = (if (soft) .34 else .28 + .5 * g) + .32 * from
          fun(f: Frame): Swarm.Pose? {
            val age = f.s - FLASH
            if (age < -.02 || age > 7.2) return null
            // 光が中心から空の端まで走る
            val front = 3.2 * ramp(age, -.3, 1.1)
            val near = from * min(1.0, front / 1.6)
            val far = min(near + long, near + front * .5)
            if (far - near < .02) return null
            val shine = 1 / (1 + (near / .42).pow(1.35))
            val fade = exp(-max(.0, age - .7) / 1.7) * (1 - ramp(age, 5.6, 7.1))
            val light =
                ramp(age, -.02, .35) * fade * if (soft) .15 + .40 * shine else .20 + .7 * shine
            if (light < .05) return null
            val p = f.around(near, a, 27.6 + g)
            val q = f.around(far, a, 27.6 + g)
            val floor = aboveFloor(Vector3f(p).add(q).div(2f))
            val hot = Show.clamp(shine * 1.5 * exp(-age / 3.5))
            val color =
                mixColor(if (soft) 0x3568D8 else 0x86B4FF, 0xF4F9FF, hot * ramp(age, .0, .5))
            val wide =
                if (soft) 27 * (.040 + .13 * (near + long / 2)) else .10 + .22 * g + .5 * near
            return ray(p, q, wide, color, light * floor, if (soft) 3.4 else 14.0)
          }
        }
    // 広がっていく衝撃波の輪
    val waves =
        List(210) { i ->
          val j = i / 70
          val a = 2 * PI * (i % 70) / 70 + j
          val rough = random.nextDouble(-.04, .04)
          fun(f: Frame): Swarm.Pose? {
            val age = f.s - FLASH - .35 - .55 * j
            if (age < 0 || age > 5) return null
            val r = (1.5 - .3 * j) * (1 - exp(-.62 * age)) * (1 + rough * age)
            val light =
                ramp(age, .0, .3) *
                    (1 - ramp(age, 1.2, 4.6)) *
                    (1 - ramp(r, .65, 1.15)) *
                    (.62 - .12 * j)
            val span = .15
            val p = f.around(r, a - span, 26.8)
            val q = f.around(r, a + span, 26.8)
            val floor = aboveFloor(Vector3f(p).add(q).div(2f))
            return ray(
                p,
                q,
                .07 + .10 * r,
                mixColor(0xE8F4FF, 0x6C9CFF, ramp(age, .0, 3.0)),
                light * floor,
                6.0,
            )
          }
        }
    return (waves + rays).shuffled(random)
  }

  /** 中心の、幾重にも重なる光の衣。弾ける瞬間を曲と合わせるため、速い組で送る。 */
  private fun halo(): List<(Frame) -> Swarm.Pose?> =
      List(HALO) { k ->
        val share = 1 - k / HALO.toDouble()
        fun(f: Frame): Swarm.Pose? {
          val age = f.s - FLASH
          if (age < -.02 || age > 7) return null
          val grown = (.16 + .84 * ramp(age, -.25, .75)) * (1 - .35 * ramp(age, 2.0, 7.0))
          val size = 78 * share.pow(1.9) * grown
          val light =
              ramp(age, -.02, .15) * exp(-max(.0, age - .9) / 2.0) * (1 - ramp(age, 5.0, 6.8))
          if (light < .05) return null
          return glow(
              f.around(.0, .0, 27.0 - .01 * k),
              f.right,
              size,
              size,
              k * 2.4,
              SHINE(1 - share),
              light * (.115 + .06 * (1 - share)),
          )
        }
      }

  private const val HALO = 90
  private val SHINE =
      Palette(.0 to 0x0A1638, .16 to 0x1E3F92, .40 to 0x4F7FE6, .70 to 0xA9C4FF, 1.0 to 0xFFFFFF)

  // ---- 広がる残骸

  private const val KNOTS = 180
  private const val THREADS = 3000

  private val GAS =
      Palette(
          .0 to 0x7A1420,
          .3 to 0xE03430,
          .55 to 0xFF6A40,
          .75 to 0xFFA860,
          .9 to 0x7FE0B8,
          1.0 to 0xD8FFF0,
      )

  /** 殻に張りめぐらされた、ガスの筋の籠。 */
  private fun remnant(random: Random): List<(Frame) -> Swarm.Pose?> {
    fun gauss() = (random.nextDouble() + random.nextDouble() + random.nextDouble() - 1.5) / 1.5
    val knots =
        List(KNOTS) { i ->
          val y = 1 - 2 * (i + .5) / KNOTS
          val a = i * 2.399963 + .5 * gauss()
          val k = sqrt(1 - y * y)
          val r =
              if (i % 4 == 0) .56 + .22 * random.nextDouble() else .80 + .20 * random.nextDouble()
          // かに星雲のように、少し長い
          Vector3d(1.12 * k * cos(a), .86 * y + .06 * gauss(), k * sin(a))
              .normalize()
              .mul(r)
              .mul(1.08, .84, .96)
        }
    // 間に入る節がない2つの節だけを結ぶと、網の目になる
    val links = ArrayList<Pair<Int, Int>>()
    for (i in knots.indices) for (j in i + 1 until knots.size) {
      val d = knots[i].distance(knots[j])
      if (
          d < .58 &&
              knots.none {
                it !== knots[i] &&
                    it !== knots[j] &&
                    max(it.distance(knots[i]), it.distance(knots[j])) < d * .96
              }
      )
          links += i to j
    }
    val strands = ArrayList<List<(Frame) -> Swarm.Pose?>>()
    for ((i, j) in links) {
      val (a, b) = knots[i] to knots[j]
      val long = a.distance(b)
      val out = Vector3d(a).add(b).normalize()
      val side = Vector3d(b).sub(a).normalize().cross(out)
      val hue = random.nextDouble()
      repeat(4) { k ->
        // 筋は殻の丸みに沿い、少しずつ違う道を通って、うねりながらつながる
        fun loose() = Vector3d(gauss(), gauss(), gauss()).mul(if (k == 0) .0 else .07)
        val (from, to) = Vector3d(a).add(loose()) to Vector3d(b).add(loose())
        val sag = -.16 * random.nextDouble() * long
        val drift = gauss() * .42 * long
        val phase = random.nextDouble(2 * PI)
        fun on(u: Double): Vector3d {
          val x = u.coerceIn(-.06, 1.06)
          val w = (4 * x * (1 - x)).coerceAtLeast(.0)
          val p = Vector3d(from).lerp(to, x)
          p.mul((from.length() * (1 - x) + to.length() * x) / p.length())
          return p.add(Vector3d(out).mul(sag * w + .010 * sin(9 * x + phase)))
              .add(Vector3d(side).mul(drift * w + .013 * sin(7 * x + phase)))
        }
        val pieces = max(3, min(8, (long / .058).toInt()))
        val bright = .34 + .46 * random.nextDouble()
        strands +=
            List(pieces) { n ->
              val x = (n + .5) / pieces
              val heat =
                  .18 +
                      .40 * abs(2 * x - 1) +
                      .24 * random.nextDouble() +
                      if (hue > .78) .28 else .0
              thread(
                  on((n - .55) / pieces),
                  on((n + 1.55) / pieces),
                  GAS(min(1.0, heat)),
                  if (k == 0) .0080 else .0046,
                  bright,
                  phase + 3 * x,
              )
            }
        // 筋を包む、淡い赤のにじみ
        if (k == 0)
            strands +=
                List(2) { n ->
                  thread(on(.5 * n - .1), on(.5 * n + .6), 0x8E1E2C, .050, .14, .0)
                }
      }
    }
    // 殻から内側へ垂れる、指のような細い筋
    val fingers = knots.map { p ->
      val end =
          Vector3d(p)
              .mul(1 - random.nextDouble(.10, .26))
              .add(.09 * gauss(), .09 * gauss(), .09 * gauss())
      val bend = Vector3d(p).lerp(end, .5).add(.04 * gauss(), .04 * gauss(), .04 * gauss())
      val heat = .25 + .6 * random.nextDouble()
      listOf(
          thread(p, Vector3d(bend).lerp(end, .3), GAS(heat), .006, .5, heat * 9),
          thread(Vector3d(p).lerp(bend, .7), end, GAS(heat * .7), .0045, .4, heat * 9),
      )
    }
    return (fingers + strands.shuffled(random)).flatten().take(THREADS)
  }

  private fun thread(
      a: Vector3d,
      b: Vector3d,
      color: Int,
      width: Double,
      light: Double,
      phase: Double,
  ): (Frame) -> Swarm.Pose? {
    val middle = Vector3d(a).add(b).mul(.5)
    val soft = width > .03
    return fun(f: Frame): Swarm.Pose? {
      // 閃光の中から、内側の筋ほど先に見えてくる
      val on = f.lit
      if (on <= .02) return null
      val v = f.see(middle)
      val deep = 1 / (1 + (v.far / 1.15).pow(3))
      val shimmer = if (soft) 1.0 else .86 + .20 * sin(1.2 * f.s + phase)
      val glow = light * on * v.floor * shimmer * (.34 + 1.0 * deep) * ramp(v.far, .20, .48)
      if (glow < if (soft) .08 else .055) return null
      val from = f.see(a).at
      val to = f.see(b).at
      val reach = from.distance(to).toDouble()
      if (reach < .06 || reach > 24) return null
      // 若いうちは熱く白っぽく、冷えるほど赤くなる
      val tint = mixColor(0xFFE6D8, color, .35 + .65 * ramp(f.s, 37.0, 56.0))
      val wide = (width * v.k * (.4 + .6 * f.grown)).coerceIn(.034, if (soft) 1.0 else .17)
      return ray(
          from,
          to,
          wide,
          mixColor(0x5A1420, tint, .45 + .75 * deep),
          glow,
          if (soft) 3.4 else 12.0,
      )
    }
  }

  private const val CLOUDS = 600

  /** 星雲の内側で光る、磁場に巻きつく電子の青い霧。 */
  private fun clouds(random: Random) =
      List(CLOUDS) { i ->
        val y = 1 - 2 * ((i * .61803399) % 1)
        val a = random.nextDouble(2 * PI)
        val r = .78 * random.nextDouble().pow(.62)
        val k = sqrt(1 - y * y)
        val p = Vector3d(1.05 * r * k * cos(a), .80 * r * y, r * k * sin(a))
        // 軸のまわりを巻く向きに、斜めの流れを混ぜる
        val way =
            Vector3d(AXIS)
                .cross(p)
                .normalize()
                .add(Vector3d(sin(5 * p.y + 1), sin(4 * p.z + 2), sin(5 * p.x)).mul(.55))
                .normalize()
        val g = random.nextDouble()
        val inner = Show.clamp(1 - r / .78)
        val patch = .74 + .26 * sin(6.0 * p.x + 2) * sin(5.0 * p.y - 1)
        val long = .10 + .12 * g
        val color =
            Palette(.0 to 0x241A5A, .35 to 0x4438B0, .65 to 0x5A7CF0, 1.0 to 0xB4DCFF)(
                Show.clamp(inner * (.65 + .6 * patch))
            )
        fun(f: Frame): Swarm.Pose? {
          val on = f.lit * (1 - .25 * ramp(f.s, 98.0, 106.0))
          if (on <= .02) return null
          val v = f.see(p)
          val breath = .85 + .15 * sin(.8 * f.s + 6 * r)
          val light = on * breath * v.floor * ramp(v.far, .22, .5) * (.115 + .12 * inner * patch)
          if (light < .05) return null
          val half = Vector3d(way).mul(long * (.6 + .8 * r))
          val from = f.see(Vector3d(p).sub(half)).at
          val to = f.see(Vector3d(p).add(half)).at
          return ray(from, to, (.055 + .075 * g) * v.k * f.grown * 1.5, color, light, 2.3)
        }
      }

  // ---- 中性子星

  /** パルサーが回る軸。いくらかこちらへ傾いている。 */
  private val AXIS = Vector3d(.30, .42, -.86).normalize()
  private val SIDE = Vector3d(AXIS).cross(.0, 1.0, .0).normalize()
  private val FRONT = Vector3d(AXIS).cross(SIDE)

  /** 磁極の軸の、回る軸からの傾き。 */
  private val TILT = Math.toRadians(54.0)

  /** 光の束がいちばんこちらを向く位相。 */
  private val NEAREST = (0 until 720).minBy { pole(it * PI / 360).z } * PI / 360

  private fun pole(turn: Double, tilt: Double = TILT) =
      Vector3d(AXIS)
          .mul(cos(tilt))
          .add(Vector3d(SIDE).mul(sin(tilt) * cos(turn)))
          .add(Vector3d(FRONT).mul(sin(tilt) * sin(turn)))

  private fun phase(s: Double) = NEAREST + 2 * PI * (s - PULSE) / PERIOD

  /** 光の束が正面を横切る瞬間に1になる。 */
  fun beat(s: Double): Double {
    if (s < PULSE - 1) return .0
    val off = (s - PULSE + PERIOD / 2).mod(PERIOD) - PERIOD / 2
    return exp(-off * off / .03)
  }

  private val waking = { s: Double -> ramp(s, 101.0, 107.0) * (1 - ramp(s, 154.0, LAST)) }

  private fun pulsar() =
      List(LAYERS) { k ->
        fun(f: Frame): Swarm.Pose? {
          val s = f.s
          val on = ramp(s, 92.0, 97.0) * (1 - ramp(s, 157.0, 163.0))
          if (on <= .02) return null
          val hit = beat(s)
          return sparkle(
              f.around(.0, .0, 23.2),
              k,
              .15 + .20 * hit,
              0xA8D0FF,
              on * (.75 + .25 * hit),
              10.0 + 14 * hit,
          )
        }
      }

  /** 磁極から伸びる光の束。[side] は北の極か南の極か。立体に回すので、こちらを向くと頭上を薙いでいく。 */
  private fun beam(random: Random, side: Double): List<(Frame) -> Swarm.Pose?> {
    val stops = doubleArrayOf(.0, .10, .26, .50, .85, 1.35, 2.2, 4.0)
    // 芯の1本、そのまわりの筋、外側の淡い広がり
    val lines =
        List(26) { i ->
          when {
            i < 2 -> Triple(.0, .0, 0)
            i < 13 -> Triple(.050 * sqrt((i - 1) / 11.0), i * 2.399963, 1)
            else -> Triple(.078 * sqrt((i - 12) / 13.0), i * 2.399963 + random.nextDouble(), 2)
          }
        }
    return lines.flatMap { (spread, around, kind) ->
      val g = random.nextDouble()
      List(stops.size - 1) { n ->
        fun(f: Frame): Swarm.Pose? {
          val on = waking(f.s)
          if (on <= .02) return null
          val turn = phase(f.s)
          val m = pole(turn).mul(side)
          // 束の断面で、筋ごとに少しずれた向き
          val e1 = Vector3d(m).cross(AXIS).normalize()
          val e2 = Vector3d(m).cross(e1)
          m.add(Vector3d(e1).mul(spread * cos(around))).add(Vector3d(e2).mul(spread * sin(around)))
          val (near, far) = stops[n] to stops[n + 1]
          val over = .16 * (far - near)
          fun at(u: Double) = f.place(Vector3d(m).mul(max(.0, u)))
          val from = at(near - over)
          val to = at(far + over)
          val middle = at((near + far) / 2)
          val gone = 1 - ramp(middle.at.length() * .0 + (near + far) / 2, .7, 3.4)
          val light =
              on *
                  middle.floor *
                  gone *
                  listOf(.95, .30 + .22 * g, .125)[kind] *
                  (if (n == 0) 1.0 else .86)
          if (light < .05) return null
          val span = (near + far) / 2
          val wide =
              when (kind) {
                0 -> max(.07, .010 * span * middle.k)
                1 -> max(.10, .026 * span * middle.k)
                else -> max(.2, .070 * span * middle.k)
              }
          val color = listOf(0xF2F9FF, 0x9CCBFF, 0x4C74F0)[kind]
          return ray(
              from.at.mul(.985f),
              to.at.mul(.985f),
              wide,
              color,
              light,
              if (kind == 2) 2.6 else 5.0,
          )
        }
      }
    }
  }

  /** パルサーの赤道から広がる光の輪と、軸に沿って吹き出す細いジェット。 */
  private fun wisps(random: Random): List<(Frame) -> Swarm.Pose?> {
    val rings =
        List(8 * 38) { i ->
          val (j, n) = i / 38 to i % 38
          val a = 2 * PI * n / 38 + j * .4
          val g = random.nextDouble()
          fun(f: Frame): Swarm.Pose? {
            val s = f.s
            val on = ramp(s, 95.0, 103.0) * (1 - ramp(s, 152.0, 160.0))
            if (on <= .02) return null
            // 拍のたびに、新しい輪が1つ生まれる
            val u = ((s - PULSE) / PERIOD / 8 + j / 8.0).mod(1.0)
            val r = .02 + .30 * u.pow(.8)
            fun at(t: Double): Vector3d {
              val rr = r * (1 + .05 * sin(3 * t + j) + .03 * (g - .5))
              return Vector3d(SIDE).mul(rr * cos(t)).add(Vector3d(FRONT).mul(rr * sin(t)))
            }
            val span = 2 * PI / 38 * .95
            val from = f.place(at(a - span)).at
            val to = f.place(at(a + span)).at
            // こちらへ動く側が明るい
            val lit = .55 + .45 * sin(a + 1.0)
            val light = on * sin(PI * u).pow(.7) * (.20 + .5 * g) * lit
            if (light < .06) return null
            return ray(
                from.mul(.99f),
                to.mul(.99f),
                .07 + .16 * u,
                mixColor(0xCFE8FF, 0x6A7CF8, u),
                light,
                5.0,
            )
          }
        }
    val jets =
        List(80) { i ->
          val way = if (i % 2 == 0) 1.0 else -1.0
          val g = random.nextDouble()
          val lean = random.nextDouble(2 * PI)
          fun(f: Frame): Swarm.Pose? {
            val s = f.s
            val on = ramp(s, 97.0, 105.0) * (1 - ramp(s, 152.0, 160.0))
            if (on <= .02) return null
            val u = (g + s / 9) % 1
            val far = .32 * u
            val spread = .05 * u
            fun at(d: Double) =
                f.place(
                    Vector3d(AXIS)
                        .mul(way * d)
                        .add(Vector3d(SIDE).mul(spread * cos(lean + 3 * d)))
                        .add(Vector3d(FRONT).mul(spread * sin(lean + 3 * d)))
                )
            val light = on * sin(PI * u) * .42
            if (light < .06) return null
            return ray(
                at(far).at.mul(.988f),
                at(far + .07 + .05 * g).at.mul(.988f),
                .08 + .16 * u,
                0xA8C4FF,
                light,
                7.0,
            )
          }
        }
    return rings + jets
  }
}
