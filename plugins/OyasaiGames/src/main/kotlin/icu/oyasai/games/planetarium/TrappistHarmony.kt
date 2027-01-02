package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Matrix3d
import org.joml.Vector3d
import org.joml.Vector3f

/**
 * 赤い恒星 TRAPPIST-1 をめぐる惑星 e の、永遠の夕暮れから見上げる空。
 *
 * 惑星 e
 * はいつも同じ面を太陽へ向けているので、太陽は動かない。兄弟の惑星は本物の軌道の半径と公転の比で動かし、満ち欠けは太陽との本当の位置から決まる。見かけの大きさと、中盤の上下の散らばりは演出。
 */
internal object TrappistHarmony {
  // ---- 軌道

  /**
   * 兄弟の惑星。[orbit] は惑星 e の軌道を1とした半径、[laps] は惑星 e が6周する間に何周多く回るか（24:15:9:6:4:3:2 の比）、[end] は整列するときの e
   * から見た位置（太陽を中心にした角度、度）。
   *
   * [real] は地球を1とした半径、[stray] は整列する前の、軌道の帯からの散らばり（度）。[scale] は、揃ったときに隣と重ならないように整えた大きさ。
   */
  enum class Planet(
      val orbit: Double,
      val laps: Int,
      val end: Double,
      val real: Double,
      val stray: Double,
      val scale: Double,
  ) {
    B(.3945, 18, 48.7, 1.116, 5.0, .73),
    C(.5402, 9, 67.0, 1.097, 8.0, .80),
    D(.7614, 3, 26.1, .788, 15.0, .88),
    F(1.3159, -2, 59.0, 1.045, -13.0, 1.15),
    G(1.6010, -3, 45.0, 1.129, 12.0, 1.15),
    H(2.1159, -4, 34.6, .755, -15.0, 1.15),
  }

  /** 共鳴の進み具合。6つの比がちょうど一巡すると1進む。0で一列に揃う。 */
  private val clock =
      Curve(
          .0 to -.358,
          20.0 to -.334,
          44.0 to -.322,
          58.0 to -.2457,
          ECLIPSE to -.2429,
          71.0 to -.2400,
          82.0 to -.126,
          112.0 to -.012,
          ALIGNED to -.0010,
          165.0 to -.0006,
      )

  /** 惑星 c が太陽の正面を通る時刻と、全部が弧に揃う時刻。どちらも曲の節目に合わせてある。 */
  const val ECLIPSE = 64.3
  const val ALIGNED = 120.0

  /** 太陽と、惑星の通り道。西南西の低い空から、南の高い空を越えて東北東へ渡る。 */
  private val sun = Vector3d(Sky.horizontal(233.5, 12.5))
  private val summit = Vector3d(Sky.horizontal(150.0, 61.0))
  private val north: Vector3d = Vector3d(sun).cross(summit).normalize()
  private val onward: Vector3d = Vector3d(north).cross(sun)
  private val path = Matrix3d(sun, onward, north)

  /** 太陽の見かけの半径（ラジアン）。本物は1.1度ほどで、大きく見せている。 */
  val SUN_SIZE = Math.toRadians(7.6)

  /** ある時刻の惑星。[far] は客席の中央からの遠さ（ブロック）。 */
  class Body(val sight: Sight, val far: Double, val distance: Double)

  private val bodies = Planet.entries.associateWith { p -> Memo { s -> place(p, s) } }

  fun body(p: Planet, s: Double) = bodies.getValue(p)(s)

  private fun angle(p: Planet, s: Double) =
      Math.toRadians(p.end + 360 * ((p.laps * clock(s)).mod(1.0)))

  private fun place(p: Planet, s: Double): Body {
    val around = angle(p, s)
    // 太陽へ向かう向きを x、通り道に沿う向きを y とする
    val at = Vector3d(1 - p.orbit * cos(around), p.orbit * sin(around), .0)
    val distance = at.length()
    val light = Vector3d(1.0, .0, .0).sub(at).normalize()
    val loose = 1 - ramp(s, 98.0, 117.0)
    // 太陽の前を通るときに外れないよう、正面では散らばりをなくす
    val stray = p.stray * loose * if (p.laps > 0) ramp(abs(sin(around)), .0, .8) else 1.0
    at.z = distance * sin(Math.toRadians(stray))
    at.normalize()
    // 近づくほど大きくなる。本物は満月ほどで、差を縮めて広げてある
    val size = Math.toRadians(7.9 * p.scale * (p.real / distance / 3.3).pow(.18))
    val body = Matrix3d(light, Vector3d(.0, .0, 1.0).cross(light), Vector3d(.0, .0, 1.0))
    val eye = body.transformTranspose(Vector3d(at)).mul(-1 / sin(size))
    val far =
        if (distance < 1) 19.9 + 3.6 * max(.0, ln(distance / .24))
        else 25.0 + 3.6 * ramp(distance, 1.0, 1.3)
    return Body(Sight(eye, Matrix3d(path).mul(body)), far, distance)
  }

  // ---- 空の色

  /** 幕開けと幕切れの明るさ。濃さではなく色で暗くして、板の重なりをひびに見せない。 */
  private fun dawn(s: Double) = ramp(s, 4.5, 13.0) * (1 - ramp(s, 152.0, 162.5))

  /** 太陽がどれだけ惑星 c に隠れているか。 */
  fun covered(s: Double): Double {
    val c = body(Planet.C, s)
    if (c.distance > 1) return .0
    val away = c.sight.ahead.angle(sun)
    return 1 - ramp(away, .25 * SUN_SIZE, 1.7 * SUN_SIZE)
  }

  private val dims = Memo { s -> dawn(s) * (1 - .52 * covered(s)) }

  /** 太陽から [away] 度離れた所の、夕空の色。 */
  private fun air(away: Double) = AIR(away)

  private val AIR =
      Palette(
          .0 to 0xE45A30,
          9.0 to 0xDB5430,
          17.0 to 0xC2452C,
          28.0 to 0x9E3730,
          42.0 to 0x772C38,
          60.0 to 0x532340,
          80.0 to 0x371A3E,
          102.0 to 0x231236,
          128.0 to 0x1E102E,
          172.0 to 0x301632,
      )

  private fun sky(d: Vector3d, s: Double) = tone(air(Math.toDegrees(d.angle(sun))), dims(s))

  /** 空を埋める、不透明な板。太陽を囲む輪に並べる。 */
  private fun backdrop(): List<Swarm.Part> =
      rings(Vector3f(sun), steps(5.0, 172.0, 1.8, ::air), SKY).map { plate ->
        val color = air(Math.toDegrees(plate.angle))
        Swarm.Part { scene ->
          val light = dims(scene.t * 60)
          if (light <= .004) null else plate.pose(tone(color, light))
        }
      }

  private const val OPAQUE = 255 shl 24
  private const val SKY = 30.0

  // ---- 太陽

  /** 太陽のまわりのにじみと、縁ほど暗い円盤。同じ大きさの板を回して重ね、角をならす。 */
  private fun star(): List<Swarm.Part> {
    val at = Vector3f(sun)
    val halo =
        List(HALO) { i ->
          val grow = 1 - (i / 6) / (HALO / 6 - 1.0)
          val wide = 2 * SUN_SIZE * (1.02 + 1.5 * grow.pow(1.4)) * SUN
          val turn = PI / 2 * (i % 6 + i / 6 * .37) / 6
          Swarm.Part { scene ->
            val light = dims(scene.t * 60)
            if (light < .12 + .6 * grow) null
            else
                glow(
                    Vector3f(at).mul((SUN + 3.0 - .004 * i).toFloat()),
                    LEVEL_X,
                    wide,
                    wide,
                    turn,
                    tone(mixColor(0xF0683A, 0xC44428, grow), light),
                    .13,
                )
          }
        }
    val disc =
        List(DISC) { i ->
          val ring = i / RING
          val grow = 1 - ring / (DISC / RING.toDouble())
          val wide = 2 * .985 * SUN_SIZE * sqrt(1 - (1 - grow) * (1 - grow)).pow(.9) * SUN
          val turn = PI / 2 * (i % RING + ring * .41) / RING
          Swarm.Part { scene ->
            val light = dawn(scene.t * 60)
            if (light < .02) null
            else
                glow(
                    Vector3f(at).mul((SUN + .6 - .004 * i).toFloat()),
                    LEVEL_X,
                    wide,
                    wide,
                    turn,
                    tone(mixColor(0xFF9650, 0xDE5029, grow.pow(2.2)), light),
                    if (ring == 0) 1.0 else .45,
                )
          }
        }
    // 円盤の角を、縁に沿わせた短い帯でそろえる
    val rim =
        List(RIM) { i ->
          val around = 2 * PI * i / RIM
          val right = Vector3d(sun).cross(.0, 1.0, .0).normalize()
          val up = Vector3d(right).cross(sun)
          val out = Vector3d(right).mul(cos(around)).add(Vector3d(up).mul(sin(around)))
          val p = Vector3d(sun).mul(cos(.94 * SUN_SIZE)).add(Vector3d(out).mul(sin(.94 * SUN_SIZE)))
          val along = Vector3d(sun).cross(out)
          Swarm.Part { scene ->
            val light = dawn(scene.t * 60)
            if (light < .02) null
            else
                stroke(
                    p,
                    along,
                    2.2 * 2 * PI / RIM * SUN_SIZE,
                    .125 * SUN_SIZE,
                    SUN - .02,
                    tone(0xE0562C, light),
                    .9,
                    false,
                )
          }
        }
    return halo + disc + rim
  }

  private const val SUN = 26.4
  private const val HALO = 60
  private const val RIM = 96
  private const val RING = 14
  private const val DISC = 126

  /** 太陽の表面の、濃淡の筋と黒点。 */
  private fun speck(rng: Random, i: Int): Swarm.Part {
    val spot = i < 26
    val around = rng.nextDouble(2 * PI)
    val out = .86 * sqrt(rng.nextDouble())
    val (x, y) =
        if (spot) {
          val (cx, cy) = SPOTS[i % SPOTS.size]
          cx + rng.nextDouble(-.05, .05) to cy + rng.nextDouble(-.025, .025)
        } else out * cos(around) to out * sin(around)
    val length = if (spot) rng.nextDouble(.10, .20) else rng.nextDouble(.16, .42)
    val width = if (spot) rng.nextDouble(.05, .09) else rng.nextDouble(.03, .08)
    val color = if (spot) 0x6E1408 else if (rng.nextDouble() < .5) 0xFFB070 else 0xD8481E
    val right = Vector3d(sun).cross(.0, 1.0, .0).normalize()
    val up = Vector3d(right).cross(sun)
    val at =
        Vector3d(sun)
            .add(Vector3d(right).mul(x * SUN_SIZE))
            .add(Vector3d(up).mul(y * SUN_SIZE))
            .normalize()
    val along = Vector3d(right).add(Vector3d(up).mul(rng.nextDouble(-.3, .3))).normalize()
    val alpha = if (spot) .38 else .16
    val lift = rng.nextDouble(.1)
    return Swarm.Part { scene ->
      val light = dawn(scene.t * 60)
      if (light < .1) null
      else
          stroke(
              at,
              along,
              length * SUN_SIZE,
              width * SUN_SIZE,
              SUN + .1 - lift,
              tone(color, light),
              alpha,
          )
    }
  }

  private val SPOTS = listOf(-.34 to .30, -.20 to .26, .38 to -.22)

  // ---- 惑星の表面（想像図）

  private fun rough(n: Vector3d, scale: Double, seed: Double): Double {
    var (x, y, z) = Triple(n.x * scale + seed, n.y * scale - seed, n.z * scale + 2 * seed)
    var sum = .0
    var weight = 1.0
    repeat(4) {
      val a =
          sin(x + 1.3 * sin(y * .9 + seed)) + sin(y + 1.1 * sin(z * 1.1)) + sin(z + 1.2 * sin(x))
      sum += weight * a / 3
      weight *= .55
      val t = x
      x = 1.9 * y + 1.7
      y = 1.9 * z - .8
      z = 1.9 * t + .4
    }
    return sum
  }

  private fun surface(p: Planet, n: Vector3d, grain: Double): Int {
    val lat = Math.toDegrees(asin(n.z.coerceIn(-1.0, 1.0)))
    val noon = Math.toDegrees(kotlin.math.acos(n.x.coerceIn(-1.0, 1.0)))
    val g = .25 * (grain - .5)
    return when (p) {
      // 厚い雲に包まれた、熱い惑星
      Planet.B -> {
        val band = sin(lat * .16 + 1.5 * rough(n, 2.0, 1.0)) + 2 * g
        mixColor(mixColor(0xE8B98A, 0xB8703E, ramp(band, -.3, .9)), 0xFFE9C8, ramp(-band, .2, 1.0))
      }
      // 乾いた岩の惑星。黒い溶岩の平原が残る
      Planet.C -> {
        val r = rough(n, 2.3, 4.0) + g
        mixColor(mixColor(0xC4875E, 0x6B3A2A, ramp(r, .0, .55)), 0xE8BC90, ramp(-r, .3, .9))
      }
      // 浅い海と陸
      Planet.D -> {
        val r = rough(n, 2.1, 7.5) + g
        val land = mixColor(0xB89A5C, 0x6F8048, ramp(r, .25, .8))
        val sea = mixColor(0x2A8FA8, 0x56C0B8, ramp(r, -.5, .05))
        mixColor(
            mixColor(sea, land, ramp(r, .05, .16)),
            0xFFF2E6,
            ramp(rough(n, 3.2, 2.2), .45, .8),
        )
      }
      // 全体が深い海。白い雲が渦を巻く
      Planet.F -> {
        val r = rough(n, 2.0, 11.0)
        val swirl = rough(Vector3d(n).add(.25 * r, -.2 * r, .0), 2.8, 5.0) + g
        mixColor(mixColor(0x1746A8, 0x2F86D8, ramp(r, -.6, .7)), 0xF6F4FF, ramp(swirl, .18, .62))
      }
      // 太陽の真下だけ氷が解けた、目玉のような惑星
      Planet.G -> {
        val shore = noon + 9 * rough(n, 2.6, 3.0)
        val ice = mixColor(0xDCE8F4, 0x9FB6D2, ramp(rough(n, 3.4, 8.0) + g, .05, .7))
        val sea = mixColor(0x1E5FA8, 0x3FA6C8, ramp(shore, 18.0, 46.0))
        mixColor(sea, ice, ramp(shore, 43.0, 52.0))
      }
      // 氷の殻と、赤茶けた割れ目
      Planet.H -> {
        val crack = abs(sin(3.1 * n.x + 4.4 * n.y + 1.3 * rough(n, 2.0, 6.0)))
        val cross = abs(sin(4.2 * n.z - 2.7 * n.y + 1.2 * rough(n, 2.2, 9.0)))
        val line = max(1 - ramp(crack, .03, .16), 1 - ramp(cross, .03, .14))
        mixColor(
            mixColor(0xF4F1EE, 0xC9D3E2, ramp(rough(n, 2.5, 1.0) + g, -.1, .7)),
            0xA4644E,
            .75 * line,
        )
      }
    }
  }

  private fun paint(p: Planet, s: Double, n: Vector3d, facing: Double, grain: Double): Int? {
    val light = dawn(s) * ramp(s, 11.0 + 2.2 * p.ordinal, 17.0 + 2.2 * p.ordinal)
    if (light < .01) return null
    val f = body(p, s).sight
    val behind = sky(f.look(n), s)
    // 太陽のほぼ正面へ来ると、光る縁は細すぎて板の形が見えるので、影だけにする
    val thin = ramp(f.eye.x / f.eye.length(), -.94, -.62)
    val day = ramp(n.x, -.10, .42) * thin
    val face = max(.0, facing)
    val ground = mixColor(surface(p, n, grain), 0xFF8A50, .13)
    // 縁では、空気の層を長く通った夕日の色がにじむ
    val edge = (1 - ramp(face, .0, .42)) * day
    val lit =
        mixColor(
            tone(ground, (.34 + .72 * max(.0, n.x).pow(.55)) * (.66 + .34 * face.pow(.5))),
            0xFFB08A,
            .38 * edge,
        )
    // 夜の側は、手前の空気に溶けて空の色に近づく
    val dark = mixColor(tone(behind, .70), 0x0C0716, .22)
    return mixColor(behind, mixColor(dark, lit, day), light)
  }

  // ---- 地上の景色

  /** 夕日に照らされた、細く長い雲。 */
  private fun cloud(rng: Random): Swarm.Part {
    val azimuth = 233.5 + rng.nextDouble(-1.0, 1.0).let { 75 * it * abs(it) }
    val height = 4.0 + 17 * rng.nextDouble().pow(1.5)
    val length = Math.toRadians(rng.nextDouble(7.0, 24.0))
    val width = Math.toRadians(rng.nextDouble(.25, 1.1))
    val (drift, late) = rng.nextDouble(.02, .05) to rng.nextDouble()
    val lit = rng.nextDouble()
    val alpha = rng.nextDouble(.15, .34)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val light = dims(s)
      if (light < .1 + .3 * late) return@Part null
      val az = azimuth + drift * s
      val d = Vector3d(Sky.horizontal(az, height))
      val near = exp(-(Math.toDegrees(d.angle(sun)) / 24).pow(2))
      val color = mixColor(0x5A1F34, mixColor(0xE8683C, 0xFFAE78, lit), .25 + .7 * near * lit)
      stroke(
          d,
          Vector3d(Sky.horizontal(az + 90, .0)),
          length,
          width,
          19.0 - .2 * late,
          tone(color, light),
          alpha,
      )
    }
  }

  /** 稜線の高さ（度）。 */
  private fun ridge(azimuth: Double, near: Boolean): Double {
    val a = Math.toRadians(azimuth)
    return if (near) 1.2 + 1.1 * sin(3 * a + 1) + .7 * sin(7 * a + 2) + .35 * sin(17 * a)
    else 3.4 + 1.5 * sin(4 * a + 2.4) + .9 * sin(9 * a) + .45 * sin(23 * a + 1)
  }

  /** 隣とぴったり辺を合わせた、遠くの山なみ。沈む惑星の下の端を隠す。 */
  private fun hill(i: Int, near: Boolean): Swarm.Part {
    val (from, to) = 360.0 * i / HILLS to 360.0 * (i + 1) / HILLS
    val (a, b) =
        Vector3d(Sky.horizontal(from, ridge(from, near))) to
            Vector3d(Sky.horizontal(to, ridge(to, near)))
    val deep = Vector3d(.0, -.24, .0)
    val middle = Vector3d(a).add(b).mul(.5).add(.0, -.12, .0)
    val away = Math.toDegrees(Vector3d(middle).normalize().angle(sun))
    val color =
        if (near) mixColor(0x100610, 0x1E0A10, exp(-away / 40))
        else mixColor(0x1E0C1E, 0x5A1C1A, exp(-away / 38))
    return Swarm.Part { scene ->
      val light = dims(scene.t * 60)
      if (light <= .004) return@Part null
      val u = Vector3d(b).sub(a).mul(1.03)
      tile(middle, u, deep, if (near) 18.2 else 18.6, tone(color, light), 1.0)?.let {
        Swarm.Pose(it.at, it.argb or OPAQUE, solid = true)
      }
    }
  }

  private const val HILLS = 84

  // ---- 星

  /** 夕空に残る、明るい星だけ。 */
  fun stars(s: Double) = .85 * (1 - ramp(s, 153.0, 161.0))

  fun veil(p: Vector3f, s: Double): Double {
    val d = Vector3d(p)
    val high = ramp(Math.toDegrees(asin(d.y.coerceIn(-1.0, 1.0))), 12.0, 50.0)
    val away = ramp(Math.toDegrees(d.angle(sun)), 30.0, 70.0)
    val day = 1 - .45 * ramp(s, 6.0, 13.0) * (1 - covered(s))
    if (high * away <= .0) return .0
    // 星を送り直す間にも惑星は動くので、少し先まで見て隠す
    val hidden =
        s > 10 &&
            (0..1).any { k ->
              Planet.entries.any {
                body(it, s + .6 * k).sight.let { f -> d.angle(f.ahead) < f.disc * 1.04 }
              }
            }
    return if (hidden) .0 else high * away * day
  }

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_700_222)
    return buildList<List<Swarm.Part>> {
      // 空は継ぎ目が見えないよう、同じ tick に送る
      add(backdrop())
      add(List(HILLS) { hill(it, false) } + List(HILLS) { hill(it, true) })
      add(star() + List(110) { speck(rng, it) })
      for (p in Planet.entries) {
        val globe =
            Globe(
                Vector3d(1.0, .0, .0),
                { s -> body(p, s).sight.takeIf { up(p, s) } },
                { s -> body(p, s).far },
                true,
                axis = Vector3d(.0, .0, 1.0),
                deep = .9,
            ) { s, n, facing, grain ->
              paint(p, s, n, facing, grain)
            }
        // 1つの惑星は同じ tick に送り、速く動いても形を崩さない
        add(globe.parts(rng, 24, 330, 120).flatten())
      }
      repeat(110) { add(listOf(cloud(rng))) }
    }
  }

  /** 山なみの上に、少しでも出ているか。 */
  private fun up(p: Planet, s: Double): Boolean {
    val f = body(p, s).sight
    return Math.toDegrees(asin(f.ahead.y.coerceIn(-1.0, 1.0)) + f.disc) > .5
  }
}
