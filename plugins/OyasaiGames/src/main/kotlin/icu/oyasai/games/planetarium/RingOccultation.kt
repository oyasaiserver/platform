package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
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
 * 架空の惑星の環の裏を、シリウスが通り抜ける。環に入ると弱まり、すき間で輝き、濃い環と惑星の裏で消える。
 *
 * 惑星は球、環は傾いた円盤として空間に置く。
 *
 * どの席から見ても環の中心は惑星と重なり、手前の環は惑星の前を、奥の環は裏を通る。
 *
 * 星を隠す計算（[veil]）も、同じ球と円盤に視線を当てて求める。
 */
internal object RingOccultation {
  /**
   * 環の帯。半径は惑星の半径を1とする。[passing] は、裏の星の光が通り抜ける割合。
   *
   * [HAZE] と [CREAM] の境目は溶け合い、[CREAM] と [ICE] の間が、星の輝くすき間になる。
   */
  enum class Band(val inner: Double, val outer: Double, val passing: Double, val color: Int) {
    HAZE(1.28, 1.52, .62, 0x8F8C92),
    CREAM(1.50, 1.92, .0, 0xFFF1DC),
    ICE(2.10, 2.50, .30, 0xB4D6F4),
  }

  /** 惑星の中心までの隔たりと、惑星の半径（ブロック）。星の板のすぐ奥に置き、端の席でも星との重なりがずれないようにする。 */
  private const val FAR = 22.9
  const val SIZE = 2.4

  /** 環の面を見下ろす角度と、画面の中での傾き。 */
  private val OPEN = Math.toRadians(21.0)
  private val ROLL = Math.toRadians(12.0)

  /** 惑星の見える方位と高さ（度）。シリウスが環の長いほうの端から入り、惑星の裏を通るように決めた。 */
  private val azimuth =
      Curve(
          .0 to 189.9,
          18.0 to 192.3,
          50.0 to 193.6,
          77.0 to 194.2,
          87.0 to 193.5,
          100.0 to 190.0,
          113.0 to 186.6,
          124.0 to 185.5,
          142.0 to 184.5,
          162.0 to 184.4,
      )
  private val altitude =
      Curve(
          .0 to 33.6,
          18.0 to 34.6,
          36.0 to 35.3,
          64.0 to 35.9,
          87.0 to 36.2,
          100.0 to 36.8,
          113.0 to 37.8,
          133.0 to 38.5,
          162.0 to 39.2,
      )

  /** ある時刻の惑星の置き方。同じ時刻の板で使い回す。 */
  private class Frame(val s: Double) {
    val ahead = Vector3d(Sky.horizontal(azimuth(s), altitude(s)))
    val center: Vector3d = Vector3d(ahead).mul(FAR)
    private val east = Vector3d(.0, 1.0, .0).cross(ahead).normalize()
    private val up = Vector3d(ahead).cross(east)

    /** 環の長いほうの向き。 */
    val side: Vector3d = Vector3d(east).mul(cos(ROLL)).add(Vector3d(up).mul(sin(ROLL)))
    private val top = Vector3d(up).mul(cos(ROLL)).sub(Vector3d(east).mul(sin(ROLL)))

    /** 環の面に直角で、見る人のいる側。惑星の軸でもある。 */
    val pole: Vector3d = Vector3d(top).mul(cos(OPEN)).sub(Vector3d(ahead).mul(sin(OPEN)))

    /** 環の面の上で、見る人へ向かう向き。 */
    val front: Vector3d = Vector3d(ahead).mul(-cos(OPEN)).sub(Vector3d(top).mul(sin(OPEN)))

    /** 光の来る向き。奥の環に影が落ち、惑星の縁からのぞくように決めた。 */
    val sun: Vector3d =
        Vector3d(pole)
            .mul(.36)
            .add(Vector3d(front).mul(.933 * cos(SLANT)))
            .add(Vector3d(side).mul(.933 * sin(SLANT)))

    fun around(angle: Double): Vector3d =
        Vector3d(side).mul(cos(angle)).add(Vector3d(front).mul(sin(angle)))
  }

  private val SLANT = Math.toRadians(25.0)

  @Volatile private var last: Frame? = null

  private fun frame(s: Double): Frame = last?.takeIf { it.s == s } ?: Frame(s).also { last = it }

  /** 惑星の中心の位置。 */
  fun center(s: Double) = Vector3d(frame(s).center)

  // ---- 現れ方と、星の隠れ方

  /** 惑星と、環の角 [angle]（手前が π/2）の所の濃さ。惑星、手前の弧、奥の弧の順に現れる。 */
  private fun planet(s: Double) = ramp(s, 2.0, 6.5) * (1 - ramp(s, 154.0, 160.0))

  private fun ring(angle: Double, s: Double): Double {
    val start = 4.0 + 5.0 * (1 - sin(angle))
    return ramp(s, start, start + 4) * (1 - ramp(s, 150.0, 157.0))
  }

  private const val EDGE = .012

  /** 半径 [r] の環を、裏の星の光がどれだけ通り抜けるか。 */
  fun passing(r: Double) =
      Band.entries.minOf { b ->
        val inside =
            ramp(r, b.inner - EDGE, b.inner + EDGE) * (1 - ramp(r, b.outer - EDGE, b.outer + EDGE))
        1 - inside * (1 - b.passing)
      }

  /** 中心から向き [p] への視線が、環の面のどの半径を通るか。通らなければ null。 */
  fun radius(p: Vector3f, s: Double): Double? = cross(p, s)?.let { it.length() / SIZE }

  private fun cross(p: Vector3f, s: Double): Vector3d? {
    val f = frame(s)
    val far = f.pole.dot(f.center) / f.pole.dot(Vector3d(p))
    // 環より遠くで面に当たるのは、空のほかの所を見ているとき
    return if (far <= 0 || far > 2 * FAR) null else Vector3d(p).mul(far).sub(f.center)
  }

  /** 視線 [p] が惑星の中心からどれだけ離れて通るか（惑星の半径が1）。反対側の空なら null。 */
  fun miss(p: Vector3f, s: Double): Double? {
    val c = frame(s).center
    val along = c.dot(Vector3d(p))
    return if (along <= 0) null else sqrt(max(.0, c.lengthSquared() - along * along)) / SIZE
  }

  /** 向き [p] の星が、環と惑星に隠されずに残る割合。 */
  fun veil(p: Vector3f, s: Double): Double {
    val away = miss(p, s) ?: return 1.0
    val body = 1 - planet(s) * (1 - ramp(away, 1.0, 1.04))
    val q = cross(p, s) ?: return body
    val f = frame(s)
    val on = ring(atan2(q.dot(f.front), q.dot(f.side)), s)
    return min(body, 1 - on * (1 - passing(q.length() / SIZE)))
  }

  // ---- 板

  fun targets(s: Double) = buildList {
    if (planet(s) > .5)
        add(
            Hotspot(
                "rings.planet",
                Vector3f(center(s)),
                5.8,
                0x8ACAF6,
                1,
                "氷巨星",
                "環を持つ架空の惑星",
                "惑星の向こうへ星が隠れる現象を",
                "掩蔽（えんぺい）と呼びます",
            )
        )
    if (ring(.0, s) > .6) {
      val gap = (Band.CREAM.outer + Band.ICE.inner) / 2
      add(
          Hotspot(
              "rings.gap",
              Vector3f(position(frame(s), gap, .0)),
              2.8,
              0xFFE8CB,
              4,
              "二重の環の間隙",
              "内と外の環のすき間",
              "この場所では星の光が通り抜けます",
              "環の向こうのシリウスを探してみて",
          )
      )
    }
  }

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_610)
    val body = core(rng) + limb(rng) + skin(rng)
    val rings =
        Band.entries.flatMap { b ->
          val area = b.outer * b.outer - b.inner * b.inner
          val thin = b == Band.HAZE
          val beds =
              scatter(rng, (area * if (thin) 210 else 460).toInt()) {
                val r = sqrt(rng.nextDouble(b.inner * b.inner, b.outer * b.outer))
                val angle = rng.nextDouble(2 * PI)
                Vector2d(r * cos(angle), r * sin(angle))
              }
          beds.map { strand(rng, b, it.length(), atan2(it.y, it.x), true) } +
              List((area * if (thin) 110 else 340).toInt()) {
                val r = sqrt(rng.nextDouble(b.inner * b.inner, b.outer * b.outer))
                strand(rng, b, r, rng.nextDouble(2 * PI), false)
              }
        }
    // 惑星は1枚ずつの形が見えないよう、下地を同じ tick に送る
    return listOf(body.take(CORES)) +
        glint(rng).let(::listOf) +
        (body.drop(CORES) + rings.shuffled(rng) + List(SPARKS) { spark(rng) }).map(::listOf)
  }

  /**
   * [pick] で散らした点を [count] 個。いくつか引いた中から、ほかの点といちばん離れたものを選ぶ。
   *
   * 並びは不揃いのまま、穴や固まりができない。面の下地に使う。
   */
  private fun scatter(rng: Random, count: Int, pick: () -> Vector2d): List<Vector2d> {
    val chosen = ArrayList<Vector2d>(count)
    repeat(count) {
      chosen +=
          List(TRIES) { pick() }.maxBy { p -> chosen.minOfOrNull { it.distanceSquared(p) } ?: .0 }
    }
    return chosen
  }

  private const val TRIES = 10

  private fun position(f: Frame, r: Double, angle: Double): Vector3d =
      f.around(angle).mul(r * SIZE).add(f.center)

  /** 惑星の影と、そのやわらかい縁。影の中は0。 */
  private fun daylight(f: Frame, r: Double, angle: Double): Double {
    val p = f.around(angle).mul(r)
    val toward = p.dot(f.sun)
    if (toward >= 0) return 1.0
    return ramp(sqrt(max(.0, r * r - toward * toward)), .93, 1.05)
  }

  /** 半径ごとの明るさ。同じ半径の筋がそろって明るくなり、細い輪の濃淡に見える。 */
  private fun groove(r: Double) =
      .84 + .12 * sin(37 * r + .4) + .11 * sin(83 * r + 2) + .08 * sin(171 * r + 1)

  /**
   * 環の面に寝かせた、接線方向の光。[bed] は面を作る広く淡い板、そうでなければ細い筋。
   *
   * 帯の縁に近いほど細く短くするので、板の先がすき間へはみ出さず、縁は細い線にほどけて空へ溶ける。
   */
  private fun strand(rng: Random, band: Band, r: Double, phase: Double, bed: Boolean): Swarm.Part {
    val thin = band == Band.HAZE
    val room = min(r - band.inner, band.outer - r)
    val width =
        min(
            if (bed) rng.nextDouble(.08, .16) * (if (thin) .5 else 1.0)
            else rng.nextDouble(.009, .026),
            1.7 * room,
        )
    val reach = 1.9 * sqrt(max(.0, band.outer * band.outer - r * r))
    val length = min(if (bed) rng.nextDouble(.34, .62) else rng.nextDouble(.16, .58), reach)
    val grain = rng.nextDouble()
    val late = rng.nextDouble()
    val alpha =
        when {
          bed && band == Band.CREAM -> rng.nextDouble(.22, .34)
          bed && !thin -> rng.nextDouble(.18, .28)
          bed -> rng.nextDouble(.13, .19)
          thin -> rng.nextDouble(.12, .24)
          else -> rng.nextDouble(.14, .34)
        }
    val bright =
        groove(r) *
            (.88 + .16 * grain) *
            (.50 + .50 * ramp(room, .0, .07)) *
            (if (bed) .88 else 1.05)
    val warm =
        mixColor(band.color, if (grain < .5) 0xCDB9A0 else 0xDCEBFF, .20 * abs(2 * grain - 1))
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val f = frame(s)
      // 内側ほど速く回る
      val angle = phase + .115 * r.pow(-1.5) * s
      val day = daylight(f, r, angle)
      // 影は、暗い板を重ねずに板を減らして作る
      if (day < .25 + .4 * late) return@Part null
      val light = alpha * Show.clamp(1.5 * ring(angle, s) - .5 * late)
      if (light < Swarm.FAINTEST) return@Part null
      val along = f.around(angle + PI / 2)
      Swarm.Pose(
          Cut.needle(length * SIZE, max(.022, width * SIZE))
              .at(
                  Vector3f(position(f, r, angle)),
                  Sky.facing(Vector3f(f.pole).negate(), Vector3f(along)),
              ),
          Swarm.argb(Projector.dim(warm, bright * (.35 + .65 * day)), light),
      )
    }
  }

  private const val SPARKS = 46

  /** たまに小さくきらめく氷。 */
  private fun spark(rng: Random): Swarm.Part {
    val band = if (rng.nextDouble() < .55) Band.CREAM else Band.ICE
    val r = rng.nextDouble(band.inner + .04, band.outer - .04)
    val (phase, start) = rng.nextDouble(2 * PI) to rng.nextDouble(20.0)
    val (every, size) = rng.nextDouble(9.0, 21.0) to rng.nextDouble(.035, .06)
    val turn = rng.nextDouble(PI)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val f = frame(s)
      val angle = phase + .115 * r.pow(-1.5) * s
      val light = .5 * bell((s + start) % every, 1.6, .7) * ring(angle, s) * daylight(f, r, angle)
      if (light < Swarm.FAINTEST) null
      else dot(Vector3f(position(f, r, angle)).mul(.995f), size, 0xEAF4FF, light, turn)
    }
  }

  // ---- 惑星

  private const val CORES = 16
  private const val LIMBS = 440
  private const val SKIN = 990
  private const val SKIN_BASE = 390
  private const val SKIN_BEDS = 780

  private val SHADE =
      Palette(
          .0 to 0x050818,
          .16 to 0x0B1638,
          .36 to 0x1C3A78,
          .58 to 0x3F72B4,
          .80 to 0x86B4DE,
          1.05 to 0xD6E8F6,
      )

  /** 惑星の表面の、外向き [n] の所の色。 */
  private fun color(f: Frame, n: Vector3d, grain: Double): Int {
    val up = n.dot(f.pole)
    val day = max(.0, n.dot(f.sun))
    val mu = max(.0, -n.dot(f.ahead))
    // 緯度に沿った、にじんだ縞
    val belt = 1 + .13 * sin(7 * up + .6) + .08 * sin(17 * up + 2) + .04 * sin(39 * up)
    // 環が光をさえぎって落とす、細い影
    val far = -up / f.sun.dot(f.pole)
    val shade = if (far <= 0) 1.0 else .66 + .34 * passing(Vector3d(f.sun).mul(far).add(n).length())
    return SHADE(.90 * day.pow(.80) * (.42 + .58 * mu.pow(.55)) * belt * shade + .05 * (grain - .5))
  }

  /**
   * 奥の環と星を隠す、不透明な下地。向きを散らした四角を重ねて丸くする。
   *
   * 重なる順は板の真ん中までの遠さで決まる。端の席でも表面の板より手前に来ないよう、少し奥へ置く。
   */
  private fun core(rng: Random) =
      List(CORES) {
        val turn = rng.nextDouble(PI / 2)
        val late = rng.nextDouble()
        Swarm.Part { scene ->
          val s = scene.t * 60
          val f = frame(s)
          val light = .96 * Show.clamp(1.3 * planet(s) - .3 * late)
          if (light < Swarm.FAINTEST) null
          else {
            val p = Vector3f(Vector3d(f.ahead).mul(.35).add(f.center))
            glow(p, Vector3f(f.side), 1.84 * SIZE, 1.84 * SIZE, turn, 0x0A1630, light)
          }
        }
      }

  /** 縁に沿わせた光。輪郭を角のない円にそろえる。 */
  private fun limb(rng: Random) =
      List(LIMBS) { i ->
        // 外側の細い列と、その内側を埋める太い板
        val outer = i % 2 == 0
        val at = if (outer) rng.nextDouble(.955, .982) else rng.nextDouble(.79, .95)
        val length = min(rng.nextDouble(.26, .50), 1.96 * sqrt(1 - at * at))
        val width = if (outer) rng.nextDouble(.022, .034) else min(.18, 1.8 * (1 - at))
        val angle = 2 * PI * (i + rng.nextDouble(-1.0, 1.0)) / LIMBS
        val (grain, late) = rng.nextDouble() to rng.nextDouble()
        Swarm.Part { scene ->
          val s = scene.t * 60
          val f = frame(s)
          val light = (if (outer) .55 else .66) * Show.clamp(1.5 * planet(s) - .5 * late)
          if (light < Swarm.FAINTEST) return@Part null
          val up = Vector3d(f.ahead).cross(f.side)
          val out = Vector3d(f.side).mul(cos(angle)).add(Vector3d(up).mul(sin(angle)))
          val along = Vector3d(up).mul(cos(angle)).sub(Vector3d(f.side).mul(sin(angle)))
          val normal = Vector3d(out).mul(at).sub(Vector3d(f.ahead).mul(sqrt(1 - at * at)))
          val p = Vector3d(out).mul(at * SIZE).add(f.center).sub(Vector3d(f.ahead).mul(.38))
          Swarm.Pose(
              Cut.needle(length * SIZE, width * SIZE)
                  .at(Vector3f(p), Sky.facing(Vector3f(f.ahead), Vector3f(along))),
              Swarm.argb(color(f, normal, grain), light),
          )
        }
      }

  /**
   * 緯度に沿わせた、淡い光。広い板で陰影のなめらかな面を作り、細い筋で縞をのせる。
   *
   * 見る人との向きは変わらないので、置き方は初めに決めておく。[out] と [up] は画面の上での位置（惑星の半径が1）。
   */
  private fun skin(rng: Random): List<Swarm.Part> {
    fun anywhere(): Vector2d {
      val a = rng.nextDouble(2 * PI)
      return Vector2d(cos(a), sin(a)).mul(.955 * sqrt(rng.nextDouble()))
    }
    val spots =
        scatter(rng, SKIN_BASE, ::anywhere) +
            scatter(rng, SKIN_BEDS - SKIN_BASE, ::anywhere) +
            List(SKIN - SKIN_BEDS) { anywhere() }
    return spots.mapIndexed { i, spot ->
      val fine = i >= SKIN_BEDS
      // 濃い板で隙間なく埋めた上に淡い板を重ね、1枚ごとの角を溶かす
      val soft = i >= SKIN_BASE
      val (px, py) = spot.x to spot.y
      val d = spot.length()
      val near = sqrt(1 - d * d)
      // 軸を画面に写すと真上に cos、手前に sin。緯線の接線は、軸と外向きの両方に直角
      val (tx, ty) = (cos(OPEN) * near - sin(OPEN) * py) to sin(OPEN) * px
      val size = max(1e-6, hypot(tx, ty))
      // 淡い板は向きも少し散らし、先のとがりがそろわないようにする
      val sway = if (fine) .0 else rng.nextDouble(-.45, .45)
      val (dx, dy) =
          (tx * cos(sway) - ty * sin(sway)) / size to (tx * sin(sway) + ty * cos(sway)) / size
      val width = if (fine) rng.nextDouble(.012, .040) else rng.nextDouble(.16, .27)
      var length = if (fine) rng.nextDouble(.25, .80) else rng.nextDouble(.26, .44)
      // 先が輪郭の外へ出ないところまで縮める
      while (
          length > .05 &&
              max(
                  hypot(px + dx * length / 2, py + dy * length / 2),
                  hypot(px - dx * length / 2, py - dy * length / 2),
              ) > .975
      ) length *= .92
      val wide = min(width, if (fine) length / 5 else min(.75 * length, 1.9 * (.985 - d)))
      val alpha = if (soft) rng.nextDouble(.13, .25) else rng.nextDouble(.50, .64)
      val (grain, late) = rng.nextDouble() to rng.nextDouble()
      Swarm.Part { scene ->
        val s = scene.t * 60
        val f = frame(s)
        val light = alpha * Show.clamp(1.5 * planet(s) - .5 * late)
        if (light < Swarm.FAINTEST) return@Part null
        val up = Vector3d(f.ahead).cross(f.side)
        val out = Vector3d(f.side).mul(px).add(Vector3d(up).mul(py))
        val along = Vector3d(f.side).mul(dx).add(Vector3d(up).mul(dy))
        val normal = Vector3d(out).sub(Vector3d(f.ahead).mul(near))
        // 重なる順を散らし、うろこのような並びを作らない
        val shift = (if (soft) .50 else .38) + (if (soft) .24 else .12) * late
        val p = Vector3d(out).mul(SIZE).add(f.center).sub(Vector3d(f.ahead).mul(shift))
        Swarm.Pose(
            Cut.needle(length * SIZE, wide * SIZE)
                .at(Vector3f(p), Sky.facing(Vector3f(f.ahead), Vector3f(along))),
            Swarm.argb(color(f, normal, if (fine) 2.4 * grain - .7 else grain), light),
        )
      }
    }
  }

  // ---- シリウスの輝き

  private const val GLINT = 18

  /** 星のまわりの小さなにじみ。星と同じ割合で隠し、すき間では少し強く光らせる。 */
  private fun glint(rng: Random): List<Swarm.Part> {
    val star = Catalog.named.getValue("シリウス")
    return List(GLINT) { i ->
      val turn = rng.nextDouble(PI)
      val grow = (i + 1.0) / GLINT
      Swarm.Part { scene ->
        val s = scene.t * 60
        val at = Projector.direction(scene, star.body)
        val seen = veil(at, s) * ramp(s, 1.0, 3.0)
        val gap = radius(at, s)?.let { bell(it, 2.01, .07) } ?: .0
        // 弱まるときは、薄くせずに外側のにじみから消していく
        if (seen < .15 + .8 * grow) return@Part null
        val p = Vector3f(at).mul(21.3f + .003f * i)
        if (i < 2) {
          val ray = 1.0 + 1.5 * gap
          return@Part Swarm.Pose(
              Cut.needle(ray, .045).at(p, Sky.facing(p, LEVEL_X).rotateZ((i * PI / 2).toFloat())),
              Swarm.argb(0xDCEBFF, .42 + .3 * gap),
          )
        }
        // 芯は星の板と同じくらいの四角を回して重ね、角を丸める
        if (i < 7) return@Part glow(p, LEVEL_X, .40, .40, i * PI / 10, 0xE6F1FF, .55)
        val size = (.30 + .65 * grow) * (1 + .6 * gap)
        glow(
            p,
            LEVEL_X,
            size,
            size,
            turn,
            mixColor(0x9CC4FF, 0x16305F, grow.pow(.8)),
            .13 + .04 * gap,
        )
      }
    }
  }
}
