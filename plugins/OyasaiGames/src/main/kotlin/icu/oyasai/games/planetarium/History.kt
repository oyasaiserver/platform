package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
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

/** 宇宙の始まりから終わりまで。同じ板を、時代ごとに別の光として使い回す。 */
internal object History {
  /** 閃光の時刻。曲の単音と合わせる。 */
  val flashes = doubleArrayOf(145.0, 148.4, 151.6, 155.2, 158.4, 161.8, 165.0, 169.0)

  /** 光がまっすぐ進めるようになり、霧が晴れきる時刻。 */
  const val CLEAR = 16.0

  /** 見せ場の中心。高い南の空。 */
  private val AHEAD = Sky.horizontal(180.0, 68.0)
  private val RIGHT = Vector3f(-1f, 0f, 0f)
  private val UP = Vector3f(RIGHT).cross(AHEAD).negate()

  /** 中心から右へ [x]、上へ [y]（ラジアン）の点。 */
  private fun spot(x: Double, y: Double, radius: Double): Vector3f {
    val r = max(1e-9, sqrt(x * x + y * y))
    val k = sin(r) / r
    return Vector3f(AHEAD)
        .mul(cos(r).toFloat())
        .add(Vector3f(RIGHT).mul((x * k).toFloat()))
        .add(Vector3f(UP).mul((y * k).toFloat()))
        .mul(radius.toFloat())
  }

  private const val STARS = 3250
  private const val CLOUDS = 1050
  private const val NURSERIES = 64
  private const val NURSERY = 5
  private const val BULGE = 120
  private const val FAR = 46

  private val merger by lazy { Merger(STARS, CLOUDS) }

  fun targets(s: Double) = buildList {
    // 合体の前後で説明を切り替え、投影中の銀河の中心に合わせる。
    val at = bulge(merger, s, true, BULGE - 1)?.middle() ?: return@buildList
    if (s in 59.0..96.0)
        add(
            Hotspot(
                "history.andromeda",
                at,
                5.0,
                0xFFDBAE,
                2,
                "アンドロメダ銀河",
                "地球から約250万光年の渦巻銀河",
                "近づく二つの銀河の重力で",
                "星の集まりが長く引き伸ばされます",
            )
        )
    if (s in 100.0..117.0)
        add(
            Hotspot(
                "history.milkomeda",
                at,
                7.0,
                0xFFCB8D,
                3,
                "ミルコメダ",
                "合体した銀河の想像図",
                "天の川とアンドロメダが合体した姿",
                "実際に合体するかは未確定です",
            )
        )
  }

  fun parts(): List<List<Swarm.Part>> {
    val random = Random(13_800)
    val sky = List(STARS + CLOUDS) { k -> scatter(random, k) }
    val grain = List(sky.size) { random.nextDouble() }
    val first = firstStars(random)
    val seeds = protogalaxies(random)
    val flash = List(FLASH) { i -> { s: Double -> flash(s, i) } }

    /** 同じ板で順に演じる役。重なる時刻には、先に書いたほうが出る。 */
    fun acts(vararg roles: ((Double) -> Swarm.Pose?)?) = Swarm.Part { scene ->
      roles.firstNotNullOfOrNull { it?.invoke(scene.t * 60) }
    }

    val stars =
        List(STARS) { i ->
          acts(
              if (i < HAZE) { s -> haze(s, i, sky[i], grain[i]) } else null,
              first.getOrNull(i) ?: seeds.getOrNull(i - first.size),
              { s -> star(merger, s, i, sky[i], grain[i]) },
              flash.getOrNull(i),
          )
        }
    val clouds =
        List(CLOUDS) { i ->
          acts(
              { s -> burst(s, i, grain[i]) },
              // 光の筋だった板は、消えきってから火の玉へ回す。続けて出すと、空を滑って見える
              { s ->
                if (i < RAYS && s < 3.5) null
                else haze(s, STARS + i, sky[STARS + i], grain[STARS + i])
              },
              { s -> cloud(merger, s, i, grain[i]) },
          )
        }
    val bulges =
        List(2) { g ->
          List(BULGE) { k -> acts({ s -> bulge(merger, s, g == 1, k) }) }
        }
    val nurseries =
        List(NURSERIES) { n ->
          val delay = random.nextDouble()
          val i = STARS + 2 * ((n * 9 + 4) % CLOUDS)
          List(NURSERY) { k -> acts({ s -> nursery(merger, s, i, delay, k) }) }
        }
    val far =
        List(FAR) {
          val (x, y) = random.nextDouble(-1.25, 1.25) to random.nextDouble(-1.2, 1.0)
          val g = random.nextDouble()
          List(4) { k -> acts({ s -> far(s, x, y, g, k) }) }
        }
    // 板は少しずつ出る。始まりの一点と火の玉の下地を先に出し、明るくなる前に敷き詰めておく。
    // 下地は1組にして同じ tick に送る。ずれると、明るくなる途中の色の差で1枚ずつの形が見える
    val spark = clouds.take(Swarm.STEP).map(::listOf)
    val rest = (clouds.drop(Swarm.STEP) + stars.drop(BASE)).map(::listOf)
    return spark + listOf(stars.take(BASE)) + rest + bulges + nurseries + far
  }

  /** 全天に散らばる向き。フィボナッチの渦で、かたよりなく置く。 */
  private fun scatter(random: Random, k: Int): Vector3f {
    val (n, j) = if (k < BASE) BASE to k else (HAZE - BASE) to (k - BASE) % (HAZE - BASE)
    val y = 1 - 1.12 * (j + .5 + random.nextDouble(-.4, .4)) / n
    val a = k * 2.399963 + random.nextDouble(-.04, .04)
    val r = sqrt(max(.0, 1 - y * y))
    return Vector3f((r * cos(a)).toFloat(), y.toFloat(), (r * sin(a)).toFloat())
  }

  // ---- 火の玉

  private const val HAZE = 2400

  /** 火の玉の下地になる、大きく濃い板の数。 */
  private const val BASE = 480

  private class Wave(
      val x: Double,
      val y: Double,
      val z: Double,
      val phase: Double,
      val pace: Double,
  )

  private val WAVES =
      Random(38).let { r ->
        List(22) {
          val (a, h) = r.nextDouble(2 * PI) to r.nextDouble(-1.0, 1.0)
          val n = sqrt(1 - h * h)
          // 天井でおよそ8〜20度のむら
          val k = r.nextDouble(7.0, 17.0)
          Wave(k * n * cos(a), k * h, k * n * sin(a), r.nextDouble(2 * PI), r.nextDouble(-1.1, 1.1))
        }
      }

  /** 音の波が作る、温度のむら（およそ -1〜1）。中心から外へ広がる波紋を重ねる。 */
  private fun ripple(p: Vector3f, s: Double): Double {
    var sum = .0
    for (w in WAVES) sum += sin(w.x * p.x + w.y * p.y + w.z * p.z + w.phase + w.pace * s)
    val away = acos(p.dot(AHEAD).toDouble().coerceIn(-1.0, 1.0))
    val ring = sin(15 * away - 3.1 * s) * exp(-.16 * s) * exp(-away * .5)
    return .30 * sum + .55 * ring
  }

  private val FIRE =
      Palette(
          -.05 to 0x0A0002,
          .12 to 0x32050A,
          .28 to 0x74100E,
          .44 to 0xB83112,
          .60 to 0xE8681C,
          .76 to 0xFFA440,
          .92 to 0xFFD486,
          1.10 to 0xFFF2D2,
          1.35 to 0xFFFDF6,
      )
  /** 膨らんでくる光の縁。灰色を通らずに、暗い赤から白金へ明るくなる。 */
  private val EMBER =
      Palette(.0 to 0x000000, .25 to 0x4A1206, .55 to 0xD8641C, .8 to 0xFFC070, 1.0 to 0xFFF2D2)
  private val cooling =
      Curve(1.6 to 1.55, 3.4 to 1.12, 6.5 to .84, 9.5 to .58, 12.5 to .34, 15.5 to .12)

  private fun haze(s: Double, i: Int, p: Vector3f, g: Double): Swarm.Pose? {
    val base = i < BASE
    // 下地は黒いまま早くから置き、全部の色を一斉に変える
    if (s < (if (base) .2 else 1.5) || s >= CLEAR) return null
    val away = acos(p.dot(AHEAD).toDouble().coerceIn(-1.0, 1.0))
    // 縁で明るさの差がつくと板の形が見えるので、空全体をほぼ同時に明るくする
    val on = ramp(s, 1.6 + .10 * away, 2.7 + .10 * away)
    val f = ripple(p, s)
    val gone = ramp(s + .9 * f, 11.6 + 1.4 * g, 14.6 + 1.0 * g)
    // 大きく濃い板で下地を隠し、淡い板を何枚も重ねて継ぎ目を溶かす
    val small = (g * 7) % 1 < .35
    val size = if (base) 10.5 else if (small) 2.8 + 1.4 * g else 4.6 + 1.6 * g
    // 下地はむらを抑えて継ぎ目を消し、むらは上に重ねる淡い板で描く
    val heat = cooling(s) + (if (base) .015 else if (small) .30 else .25) * f
    val at = Vector3f(p).mul((if (base) 29.6 + .5 * g else 27.6 + g).toFloat())
    if (at.y < -4) return null
    val fire = if (s < 5) mixColor(EMBER(on), FIRE(heat), on * on) else FIRE(heat)
    if (!base) {
      if (on < .3) return null
      return glow(at, LEVEL_X, size, size * .92, 40 * g + i, fire, (1 - gone) * .11)
    }
    // 下地は透かさずに、色の明るさで現れて消える。濃さで変えると、重なりの枚数がむらに見える
    val dim = on * (1 - ramp(s, 12.2, 15.2))
    if (dim <= 0) return null
    return Swarm.Pose(
        Cut.ellipse(size, size * .92, 40 * g + i).at(at, Sky.facing(at, LEVEL_X)),
        Swarm.argb(if (s < 5) fire else Projector.dim(fire, dim), .8),
    )
  }

  private const val RAYS = 200

  /** 始まりの一点と、四方へ走る光。 */
  private fun burst(s: Double, i: Int, g: Double): Swarm.Pose? {
    if (s > 4.2) return null
    val at = spot(.0, .0, 25.4)
    if (i < LAYERS) {
      val grow = .12 + .25 * ramp(s, .4, 1.3) + 1.2 * ramp(s, 1.3, 2.6)
      // 明るい火の玉の上では、淡い板はかえって影になる。にじみから先に消す
      if (s > if (i < 5) 1.9 else 2.9) return null
      return sparkle(at, i, grow, 0xFFE9B8, ramp(s, .4, .9) * (1 - .6 * ramp(s, 2.2, 2.9)), 11.0)
    }
    if (i >= RAYS || s < 1.1 || s > 2.8) return null
    val a = i * 2.399963
    val reach = ramp(s, 1.1, 2.9)
    val (from, to) = (.02 + 1.1 * reach * g) to (.05 + (.5 + 1.0 * g) * reach)
    if (to - from < .02) return null
    return ray(
        spot(from * cos(a), from * sin(a), 25.8),
        spot(to * cos(a), to * sin(a), 25.8),
        .10 + .12 * g,
        0xFFF4D8,
        .55 * (1 - ramp(s, 1.9, 3.3)),
        12.0,
    )
  }

  // ---- 最初の星

  private const val GIANTS = 17
  private const val SHELL = 110

  /** 初代星ごとに、輝き・爆発・広がる衝撃波の板を作る。 */
  private fun firstStars(random: Random): List<(Double) -> Swarm.Pose?> =
      (0 until GIANTS).flatMap { n ->
        val a = n * 2.399963 + .6
        val r = .10 + .80 * sqrt((n * 7 % GIANTS + .5) / GIANTS)
        val (x, y) = r * cos(a) to r * sin(a) * .8
        val born = 17.6 + n * .72
        val life = random.nextDouble(4.6, 6.6)
        val size = random.nextDouble(.20, .36)
        val wide = random.nextDouble(.11, .20)
        val tone = if (n % 3 == 0) 0xF08CC8 else if (n % 3 == 1) 0x6CC8FF else 0x7FF0DC
        val bumps = List(5) { random.nextDouble(2 * PI) }
        /** 向き [t] での、衝撃波の半径のでこぼこ。 */
        fun edge(t: Double) =
            1 +
                .10 * sin(3 * t + bumps[0]) +
                .08 * sin(5 * t + bumps[1]) +
                .05 * sin(11 * t + bumps[2])
        List(LAYERS) { k ->
          { s: Double ->
            val age = s - born
            val boom = bell(age, life, .32)
            val light = ramp(age, .0, .5) * (1 - ramp(age, life + .1, life + 1.1))
            val pulse = 1 + .06 * sin(5 * s + n)
            if (age < 0 || light <= 0) null
            else
                sparkle(
                    spot(x, y, 27.0),
                    k,
                    size * pulse * (1 + 1.5 * boom),
                    0xA9CCFF,
                    light,
                    11.0 + 7 * boom,
                )
          }
        } +
            List(SHELL) { k ->
              val t = 2 * PI * random.nextDouble()
              val depth = 1.02 - .34 * random.nextDouble().pow(5)
              val span = random.nextDouble(.07, .15)
              val soft = random.nextDouble()
              val near = sqrt(random.nextDouble()) * .8
              { s: Double ->
                val age = s - born - life
                if (age < .05 || age > 7.5) null
                else {
                  val grown = wide * (1 - exp(-.62 * age))
                  val light = ramp(age, .05, .4) * (1 - ramp(age, 2.0, 7.4))
                  val color = mixColor(0xF2FAFF, tone, ramp(age, .1, 1.8))
                  fun at(angle: Double, k: Double) =
                      spot(x + grown * k * cos(angle), y + grown * k * sin(angle), 27.4)
                  when {
                    // 奥から、泡の中の淡いガス・放射状の筋・波打つ薄い殻
                    k < 24 -> {
                      val w = grown * 28 * (.5 + .7 * soft)
                      glow(
                          at(t, near),
                          LEVEL_X,
                          w,
                          w * .8,
                          soft * 9,
                          mixColor(tone, 0x3A4CC0, soft * .6),
                          .050 * light,
                      )
                    }
                    k < 48 -> {
                      // 殻のふちの淡い厚み
                      val w = grown * 28 * .42
                      glow(
                          at(t, edge(t) * (.93 - .10 * near)),
                          at(t + .1, 1.0).sub(at(t - .1, 1.0)),
                          w,
                          w * .42,
                          soft,
                          color,
                          .10 * light,
                      )
                    }
                    else ->
                        ray(
                            at(t - span, edge(t - span) * depth),
                            at(t + span, edge(t + span) * (depth - .05 * (soft - .5))),
                            .05 + .06 * soft,
                            color,
                            (.62 - .30 * soft) * light,
                            9.0,
                        )
                  }
                }
              }
            }
      }

  /** 爆発がまいた材料から生まれる、小さな銀河たち。 */
  private fun protogalaxies(random: Random): List<(Double) -> Swarm.Pose?> =
      (0 until 110).flatMap { n ->
        val a = n * 2.399963
        val r = .06 + 1.25 * sqrt((n + .5) / 110)
        val lean = random.nextDouble(PI)
        val flat = random.nextDouble(.25, .9)
        val size = random.nextDouble(.45, 1.25)
        val born = 27.5 + 9 * random.nextDouble()
        val tone = listOf(0xA8C8FF, 0xFFD9A0, 0xC8B4FF, 0x9FE0E8)[n % 4]
        List(6) { k ->
          { s: Double ->
            val light = ramp(s, born, born + 3.5) * (1 - ramp(s, 39.5, 43.0))
            if (light <= 0) null
            else {
              val far = 1 + .10 * (s - 34) / 8
              val at = spot(r * far * cos(a), r * far * sin(a), 28.0 - .05 * k)
              val floor = aboveFloor(at)
              val w = size * listOf(1.0, .8, .58, .40, .26, .14)[k]
              val along = Vector3f(RIGHT).rotateAxis(lean.toFloat(), AHEAD.x, AHEAD.y, AHEAD.z)
              val color = mixColor(tone, 0xFFF6E4, k / 5.0)
              glow(
                  at,
                  along,
                  w * 1.4,
                  w * 1.4 * flat,
                  k * 1.05,
                  color,
                  light * floor * (.09 + .10 * k),
              )
            }
          }
        }
      }

  // ---- 銀河の衝突

  /** 上映の秒 → 衝突の計算の時刻。 */
  private val clock =
      Curve(
          55.0 to -5.0,
          68.0 to -2.3,
          77.0 to .0,
          86.0 to 2.6,
          95.0 to 5.6,
          104.0 to 9.2,
          116.0 to 14.6,
      )

  /** 見る場所から2つの銀河の真ん中までの隔たり。最後は、ひとつになった銀河の中へ入る。 */
  private val away =
      Curve(
          55.0 to 4.9,
          68.0 to 3.4,
          78.0 to 2.4,
          87.0 to 2.4,
          97.0 to 1.95,
          109.0 to 1.65,
          121.0 to .5,
      )
  private val pitch = Curve(55.0 to -.75, 78.0 to -.45, 96.0 to -.25, 118.0 to -.5)
  private val yaw = Curve(55.0 to -.25, 80.0 to .15, 100.0 to .55, 118.0 to .9)

  /** 衝突の舞台の点 [p] を、天井の向きに移す。戻り値は見る場所からの隔たり。 */
  private fun project(p: Vector3d, s: Double, to: Vector3f): Double {
    p.rotateZ(yaw(s)).rotateX(pitch(s))
    val z = away(s) + p.z
    val n = max(1e-6, sqrt(p.x * p.x + p.y * p.y + z * z))
    to.set(AHEAD)
        .mul((z / n).toFloat())
        .add(Vector3f(RIGHT).mul((p.x / n).toFloat()))
        .add(Vector3f(UP).mul((p.y / n).toFloat()))
    return n
  }

  /** ひとつになった銀河の、なめらかなだ円体での居場所。 */
  private fun calm(i: Int, g: Double): Vector3d {
    val y = 1 - 2 * ((i * .61803399) % 1)
    val a = 2 * PI * ((i * .7548777) % 1)
    val r = .10 / (max(.05, g).pow(-.62) - .93) * 1.15
    val k = sqrt(1 - y * y)
    return Vector3d(
        min(r, 2.3) * k * cos(a) * 1.15,
        min(r, 2.3) * k * sin(a) * .85,
        min(r, 2.3) * y * .8,
    )
  }

  private val settle = { s: Double -> ramp(s, 91.0, 107.0) }
  private val rise = { s: Double, andromeda: Boolean ->
    if (andromeda) ramp(s, 55.5, 62.0) else ramp(s, 57.5, 64.0)
  }

  private val DWARF = Palette(.0 to 0xFF5A2C, .5 to 0xFF7A3C, .85 to 0xFFA062, 1.0 to 0xFFC890)

  private fun star(m: Merger, s: Double, i: Int, sky: Vector3f, g: Double): Swarm.Pose? {
    if (s < 55.5 || s > 143.5) return null
    val seed = m.seeds[i]
    val p = m.star(i, clock(s))
    val calm = settle(s)
    if (calm > 0) p.lerp(calm(i, g), .72 * calm)
    val to = Vector3f()
    val n = project(p, s, to)
    // 銀河の中へ入ると、星は全天に散らばる
    val inside = ramp(s, 109.0, 121.0)
    if (inside > 0) {
      if (i >= HAZE) return null
      to.lerp(sky, inside.toFloat())
      if (to.lengthSquared() < .02f) return null
      to.normalize()
    }
    val at = Vector3f(to).mul(25.8f)
    val floor = aboveFloor(at)
    if (floor <= 0) return null
    val scale = 28 / max(n, .4)
    val inner = exp(-seed.radius * 3.2)
    val home = if (seed.andromeda) 0xE8DCFF else 0xBFD8FF
    val young = mixColor(home, if (seed.arm > .6 && i % 3 == 0) 0x8FBAFF else 0xFFF4E4, .5)
    val color = mixColor(mixColor(young, 0xFFD69A, inner), 0xFFC987, .85 * calm)
    val bright = i % 17 == 0
    val side = ((if (bright) .0135 else .0072) + .004 * g) * scale
    val glint = .86 + .14 * sin(1.7 * s + i)
    val seen = rise(s, seed.andromeda) * (.42 + .5 * g) * glint
    if (inside <= 0)
        return dot(at, side.coerceIn(.045, .105), color, seen * floor * (1 - .25 * calm), i * .7)

    // 青い星から燃え尽き、長生きの赤い星だけが残って、ひとつずつ消えていく
    val last = 126.5 + 16.0 * ((i * .7548777) % 1).pow(.8)
    val alive = 1 - ramp(s, last - 1.6, last)
    val red = ramp(s, 112.0 + 5 * g, 117.0 + 5 * g)
    val dim = .55 + .45 * sin(.9 * s + i * 1.7) * sin(.37 * s + i)
    val old = .10 + .11 * g * g + if (bright) .05 else .0
    return dot(
        at,
        side.coerceIn(.045, .105) * (1 - inside) + old * inside,
        mixColor(color, DWARF(g), red),
        alive * floor * (seen * (1 - inside) + (.5 + .42 * dim) * inside),
        i * .7,
    )
  }

  /** 腕に沿うガスと塵の帯。引き伸ばされると、そのまま潮汐の尾の淡い光になる。 */
  private fun cloud(m: Merger, s: Double, i: Int, g: Double): Swarm.Pose? {
    if (s < 55.5 || s > 115) return null
    val k = STARS + 2 * i
    val seed = m.seeds[k]
    val t = clock(s)
    val (a, b) = Vector3f() to Vector3f()
    val stream = m.stream(i, t)
    // 1枚だけはぐれた雲は、板の形が見えてしまうので出さない
    if (stream.crowd < (if (t < -.5) .55 else .80)) return null
    val here = m.star(k, t)
    val next = m.star(k + 1, t).sub(here)
    val length = next.length()
    // 引き伸ばされた向きが、まわりの連なりの向きとそろっているか。出会う前の腕はいつもそろっている
    val same = next.dot(stream.along) / max(1e-6, length)
    val flow = max(ramp(-t, -.2, 1.2), ramp(stream.flow * same * same, .25, .8))
    project(next.add(here), s, b)
    val n = project(here, s, a)
    val at = Vector3f(a).mul((29.3 + .6 * g).toFloat())
    val floor = aboveFloor(at)
    if (floor <= 0) return null
    val scale = 28 / max(n, 2.2)
    val calm = settle(s)
    // 引き伸ばされるほど、薄く長くなる
    val stretch = Show.clamp(length / .5)
    val burst = burning(m, k, t)
    val inner = exp(-seed.radius * 2.2)
    val home = if (seed.andromeda) 0x9088E0 else 0x5C94E4
    val color =
        mixColor(mixColor(mixColor(home, 0xE8B070, inner), 0xF0609C, .5 * burst), 0xD89A50, calm)
    val light =
        rise(s, seed.andromeda) *
            (.075 + .085 * seed.arm * (1.15 - .45 * seed.radius) + .05 * burst) *
            stream.crowd.pow(1.5) *
            (1 - .45 * stretch) *
            // 流れとそろわない1枚は、連なりから突き出たとげに見えるので薄める
            (.40 + .60 * max(burst * ramp(stream.crowd, .75, .95), ramp(flow, .0, .6))) *
            (1 - ramp(s, 91.0, 101.0)) *
            // 目の前まで伸びてきたガスは、大きな板に見える前に薄める
            ramp(n, 1.6, 2.5) *
            floor
    // ほとんど見えない板でも奥の光は暗くするので、出さない
    if (light < .028) return null
    // 両端の細い光を、流れの向きに重ねる。向きのそろわない所では、まわりの連なりの向きに従わせる
    val wide = (.056 + .054 * g) * (.45 + .55 * stream.crowd) * (.75 + .25 * flow) * scale
    val long =
        (length * (2.8 + 1.4 * g)).coerceIn(.20, .26 + .22 * flow * stream.crowd.pow(2)) *
            (.55 + .45 * stream.crowd) *
            (.72 + .28 * flow) *
            scale
    val own = b.sub(a)
    if (own.lengthSquared() < 1e-12f) return null
    own.normalize()
    val drift = Vector3f()
    project(Vector3d(stream.along).mul(.05).add(m.star(k, t)), s, drift)
    drift.sub(a)
    if (drift.lengthSquared() > 1e-10f) {
      drift.normalize()
      if (drift.dot(own) < 0) drift.negate()
      own.lerp(drift, (1 - flow).toFloat())
    }
    // 筋がそろいすぎて束に見えないよう、わずかに振る
    val sway = Vector3f(at).normalize()
    own.rotateAxis(((g - .5) * .16).toFloat(), sway.x, sway.y, sway.z)
    return Swarm.Pose(
        Cut.needle(long * 1.8, wide * .92).at(at, Sky.facing(at, own)),
        Swarm.argb(color, light * 1.75 * (.72 + .28 * flow)),
    )
  }

  /** ガスがぶつかり合い、星が一斉に生まれている度合い。相手の銀河に近いほど激しい。 */
  private fun burning(m: Merger, i: Int, t: Double): Double {
    if (t < -.6) return .0
    val near = m.star(i, t).distance(m.heart(!m.seeds[i].andromeda, t))
    val wave = exp(-(t - 1.6) * (t - 1.6) / 4.5) + .9 * exp(-(t - 6.6) * (t - 6.6) / 3.5)
    return Show.clamp(wave * 1.5 * exp(-near * near / 1.3))
  }

  /** 生まれたばかりの星の群れ。薔薇色に光る水素のガスと、青白い芯。 */
  private fun nursery(m: Merger, s: Double, i: Int, delay: Double, k: Int): Swarm.Pose? {
    if (s < 58 || s > 109) return null
    val t = clock(s)
    // まわりにガスがない所の1枚は、四角い板に見えるので出さない
    val stream = m.stream((i - STARS) / 2, t)
    if (stream.crowd < .8) return null
    val seed = m.seeds[i]
    val to = Vector3f()
    val n = project(m.star(i, t), s, to)
    val drift = Vector3f()
    project(Vector3d(stream.along).mul(.05).add(m.star(i, t)), s, drift)
    drift.sub(to)
    val at = to.mul(25.9f - .02f * k)
    val floor = aboveFloor(at)
    val burst = burning(m, i, t - .5 * delay)
    val beat = .8 + .2 * sin(2.3 * s + 9 * delay)
    val light =
        rise(s, seed.andromeda) * (.10 + .90 * burst) * beat * floor * (1 - ramp(s, 91.0, 98.0))
    // 暗いうちに重ねると、明るいガスの上で黒い点になる
    if (light < listOf(.55, .55, .55, .22, .3)[k]) return null
    val scale = 28 / n
    val size = scale * (.022 + .030 * burst) * (.7 + .6 * delay)
    return when (k) {
      0,
      1,
      2 ->
          Swarm.Pose(
              Cut.needle(size * (9.0 - 1.8 * k), size * (2.0 - .35 * k))
                  .at(
                      at,
                      Sky.facing(at, drift).rotateZ(((k - 1) * .38 + .5 * (delay - .5)).toFloat()),
                  ),
              Swarm.argb(
                  if (k < 2) 0xFF4F88 else 0xFF8FB4,
                  light * (.19 + .05 * k) * ramp(light, .5, .75),
              ),
          )
      3 ->
          glow(
              at,
              LEVEL_X,
              size * .75 * light,
              size * .75 * light,
              delay,
              mixColor(0xFF7FA8, 0xE4F0FF, 2 * light),
              .4 + .6 * light,
          )
      else -> {
        val turn = if (i % 4 == 0) 0f else (PI / 2).toFloat()
        Swarm.Pose(
            Cut.needle(size * (3 + 7 * burst), max(.03, size * .16))
                .at(at, Sky.facing(at, LEVEL_X).rotateZ(turn)),
            Swarm.argb(0xCFE4FF, light * burst * .6),
        )
      }
    }
  }

  /** 中心の、年老いた星のにじみ。外から内へ、少しずつ小さい楕円を重ねる。 */
  private fun bulge(m: Merger, s: Double, andromeda: Boolean, k: Int): Swarm.Pose? {
    if (s < 55.5 || s > 121) return null
    val t = clock(s)
    val to = Vector3f()
    val n = project(m.heart(andromeda, t), s, to)
    val calm = settle(s)
    val scale = 28 / max(n, .5)
    // 1枚ごとの明るさの差がどこでも同じになる大きさにする。差が小さいので、板の角が見えない
    val glow = (k + .5) / BULGE
    val edge = (1 + 1 / (.22 * .22)).pow(-.9)
    val share = .22 * sqrt((edge + (1 - edge) * glow).pow(-1 / .9) - 1)
    val size = scale * ((if (andromeda) .62 else .48) + (if (andromeda) 1.75 else 1.35) * calm)
    val w = size * share
    val ink = .11
    val step = glow + (1 / ink - 1) / BULGE
    // 外側のほとんど黒い板は、まわりのガスを隠して黒い輪に見える。ガスがある間は出さない
    if (step < .16 * (1 - calm)) return null
    // いちばん外の数枚は、空の色へ溶かす
    val melt = 1 - .92 * calm * ramp(share, .35, 1.0)
    val light = rise(s, andromeda) * (1 - ramp(s, 112.0, 120.0)) * (.92 - .16 * calm)
    val tone =
        Palette(.0 to 0xD07A34, .3 to 0xFFB05A, .65 to 0xFFDDA0, 1.0 to 0xFFF8E8)(glow.pow(.6))
    val lean = if (andromeda) .7 else -.4
    val along =
        Vector3f(RIGHT)
            .rotateAxis((lean * (1 - calm) + .35 * calm).toFloat(), AHEAD.x, AHEAD.y, AHEAD.z)
    val flat = (if (andromeda) .52 else .66) * (1 - calm) + .74 * calm
    val at = to.mul((26.9 - .007 * k).toFloat())
    return Swarm.Pose(
        Cut.ellipse(w * 1.35, w * 1.35 * flat, 40 * ((k * k * .3797) % 1))
            .at(at, Sky.facing(at, along)),
        Swarm.argb(Projector.dim(tone, Show.clamp(step * melt)), ink * light),
    )
  }

  /** 遠くの銀河。膨張が加速すると、赤く暗くなりながら地平線の外へ去る。 */
  private fun far(s: Double, x: Double, y: Double, g: Double, layer: Int): Swarm.Pose? {
    if (s < 60 || s > 124) return null
    val gone = ramp(s, 104.0 + 4 * g, 121.0 + 2 * g)
    val k = 1 + 1.1 * gone * gone
    val at = spot(x * k, y * k, 28.9 - .05 * layer)
    val floor = aboveFloor(at)
    val size = (.14 + .22 * g * g) * (1 - .45 * gone) * (1 - .24 * layer)
    val along = Vector3f(RIGHT).rotateAxis((x * 40).toFloat(), AHEAD.x, AHEAD.y, AHEAD.z)
    val color = mixColor(mixColor(0xC4D4FF, 0xFFE6BE, (g * 5) % 1), 0xFF3A1C, ramp(gone, .05, .7))
    val light = ramp(s, 60 + 5 * g, 65 + 5 * g) * (1 - ramp(gone, .55, 1.0)) * (.35 + .45 * g)
    return glow(
        at,
        along,
        size * 2,
        size * (.5 + .7 * ((g * 11) % 1)),
        g * 7 + layer * .8,
        color,
        light * floor * (.25 + .22 * layer),
    )
  }

  // ---- 最後の光

  private const val FLASH = 70

  private fun flash(s: Double, i: Int): Swarm.Pose? {
    val j = flashes.indexOfLast { s >= it - 1.3 }
    if (j < 0) return null
    val end = j == flashes.lastIndex
    val age = s - flashes[j]
    if (age > if (end) 3.6 else 1.95) return null
    val a = j * 2.399963 + 1
    val r = if (end) .0 else .22 + .55 * abs(sin(j * 1.9))
    val (x, y) = r * cos(a) to r * sin(a) * .7
    val at = spot(x, y, 27.0)
    // 小さくなるほど熱く、最後の一瞬に弾ける
    val warm = .16 * ramp(age, -1.3, -.1).pow(2.0)
    val pop = if (age < 0) exp(-age * age / .012) else exp(-age * if (end) 1.1 else 2.1)
    val light =
        Show.clamp(warm + pop) * (1 - ramp(age, if (end) 2.6 else 1.4, if (end) 3.6 else 1.95))
    val size = (if (end) .34 else .20) * (.35 + .65 * Show.clamp(warm * 3 + pop))
    if (i < LAYERS)
        return sparkle(
            at,
            i,
            size,
            mixColor(0xFFC890, 0xCFE4FF, pop),
            light,
            if (end) 22.0 else 14.0,
        )
    if (age < .04) return null
    // 広がって消える、細い光の輪
    val ring = (if (end) .55 else .17) * (1 - exp(-1.5 * age))
    val t = 2 * PI * i / (FLASH - LAYERS)
    val span = PI / (FLASH - LAYERS)
    fun edge(q: Double) = spot(x + ring * cos(q), y + ring * sin(q), 27.2)
    // 同じ太さの短い線を、すき間なくつなぐ
    val (from, to) = edge(t - span) to edge(t + span)
    val long = from.distance(to).toDouble()
    val middle = Vector3f(from).add(to).mul(.5f)
    return glow(middle, to.sub(from), long, .07, PI / 4, 0x9CC4FF, .4 * light)
  }
}
