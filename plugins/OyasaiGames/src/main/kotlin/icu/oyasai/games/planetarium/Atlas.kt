package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** 地球の陸と雲の、おおまかな地図。経度と緯度は度。 */
internal object Atlas {
  /** 海岸線。経度・緯度の順に並べる。 */
  private val COASTS =
      listOf(
          // アフリカ
          "-17 15 -16 21 -10 30 -6 35 10 37 11 33 20 31 32 31 35 27 43 12 51 12 41 -2 40 -15 35 -24 31 -30 26 -34 18 -34 12 -17 13 -6 9 2 8 4 -7 4 -13 9",
          // ユーラシア
          "-9 37 -9 43 -1 44 -4 48 2 51 8 54 10 58 5 60 14 67 25 71 40 67 55 69 68 69 73 73 100 77 113 74 140 73 160 70 180 69 178 63 163 60 162 56 156 51 156 57 150 59 142 59 135 54 141 52 139 47 131 43 128 40 129 36 126 35 125 39 121 39 119 37 122 37 121 32 121 28 117 24 110 21 108 19 109 12 105 9 100 13 103 2 100 6 98 9 98 16 94 16 91 22 87 21 80 15 80 10 77 8 73 17 72 21 67 25 57 26 52 28 48 30 51 25 56 25 59 22 52 16 43 13 39 21 35 28 35 31 36 36 27 37 27 41 22 37 19 42 13 45 18 40 16 38 9 44 3 43 0 39 -5 36",
          // 日本
          "129.5 32 130 34.5 133 36 137 38 139.5 41.5 142.5 40 141.5 36 139 34 135 33 131 31",
          "139.5 42 141.5 46 146 43.5 143 41.5",
          // 東南アジアの島々
          "95 6 104 -2 106 -6 101 -3",
          "109 2 117 7 119 1 116 -4 110 -3",
          "131 0 141 -2.5 151 -10 143 -9.5 138 -8",
          "120 18 123 18 127 7 122 7 119.5 14",
          "105 -6 115 -7 115 -9 106 -8",
          // オーストラリアとニュージーランド
          "114 -22 122 -17 130 -12 136 -12 140 -17 142 -11 146 -19 153 -26 150 -37 144 -39 138 -35 131 -31 115 -34",
          "167 -46 173 -35 178 -38 172 -44",
          // 南北アメリカとグリーンランド
          "-168 66 -157 71 -125 70 -95 72 -82 68 -94 60 -80 52 -78 62 -65 59 -56 52 -66 45 -75 38 -81 31 -80 25 -84 30 -97 27 -97 20 -88 21 -83 10 -78 8 -92 15 -105 20 -112 30 -117 33 -124 41 -124 48 -135 58 -152 60 -165 55 -158 59",
          "-78 8 -72 12 -60 9 -50 0 -35 -6 -39 -15 -48 -26 -58 -38 -66 -45 -69 -54 -75 -50 -71 -30 -70 -18 -81 -5 -79 2",
          "-55 60 -43 60 -20 70 -18 80 -40 83 -65 79 -53 70",
      )

  /** 1度ごとの陸の割合。海岸線はにじませてある。 */
  private val lands: Array<DoubleArray> = run {
    val shapes = COASTS.map { line ->
      line.split(' ').map(String::toDouble).chunked(2) { it[0] to it[1] }
    }
    fun inside(shape: List<Pair<Double, Double>>, x: Double, y: Double): Boolean {
      var odd = false
      for (i in shape.indices) {
        val (a, b) = shape[i] to shape[(i + 1) % shape.size]
        if (
            (a.second > y) != (b.second > y) &&
                x < (b.first - a.first) * (y - a.second) / (b.second - a.second) + a.first
        )
            odd = !odd
      }
      return odd
    }
    val sharp =
        Array(180) { j ->
          DoubleArray(360) { i ->
            val (x, y) = i - 179.5 to j - 89.5
            if (y < -70 || shapes.any { inside(it, x, y) }) 1.0 else .0
          }
        }
    Array(180) { j ->
      DoubleArray(360) { i ->
        var sum = .0
        for (v in -1..1) for (u in -1..1) {
          sum += sharp[(j + v).coerceIn(0, 179)][Math.floorMod(i + u, 360)]
        }
        sum / 9
      }
    }
  }

  fun land(lon: Double, lat: Double): Double {
    val (x, y) = lon + 179.5 to (lat + 89.5).coerceIn(.0, 178.99)
    val (i, j) = floor(x).toInt() to floor(y).toInt()
    val (u, v) = x - i to y - j
    fun row(k: Int) =
        lands[k][Math.floorMod(i, 360)] * (1 - u) + lands[k][Math.floorMod(i + 1, 360)] * u
    return row(j) * (1 - v) + row(j + 1) * v
  }

  private val noise = Noise(1_972)

  private fun grain(lon: Double, lat: Double, scale: Double, octaves: Int): Double {
    val (a, b) = Math.toRadians(lon) to Math.toRadians(lat)
    return noise.rough(
        scale * cos(b) * cos(a) + 31,
        scale * sin(b) + 31,
        scale * cos(b) * sin(a) + 31,
        octaves,
    )
  }

  /** 陸の色。砂漠、森、雪と氷。 */
  fun soil(lon: Double, lat: Double): Int {
    fun near(x: Double, y: Double, w: Double, h: Double): Double {
      val dx = (lon - x + 540).mod(360.0) - 180
      return exp(-(dx / w) * (dx / w) - ((lat - y) / h) * ((lat - y) / h))
    }
    val dry =
        near(12.0, 23.0, 32.0, 9.0) +
            near(47.0, 24.0, 14.0, 9.0) +
            near(85.0, 41.0, 30.0, 7.0) +
            near(132.0, -25.0, 15.0, 8.0) +
            .6 * near(-110.0, 33.0, 10.0, 9.0)
    val rough = grain(lon, lat, 7.0, 3)
    val green = mixColor(0x3C6B36, 0x6B7A42, .5 + rough)
    val earth = mixColor(green, 0xC79E66, Show.clamp(1.25 * dry + .4 * rough))
    val cold = ramp(abs(lat) + 9 * rough, 58.0, 72.0)
    return mixColor(earth, 0xEFF5FA, cold)
  }

  /** 渦を巻く低気圧。中心の経度・緯度・広がり（度）・腕の巻き。 */
  private val STORMS =
      listOf(
          doubleArrayOf(150.0, 24.0, 10.0),
          doubleArrayOf(172.0, 46.0, 17.0),
          doubleArrayOf(112.0, -47.0, 17.0),
          doubleArrayOf(160.0, -50.0, 15.0),
          doubleArrayOf(70.0, -44.0, 16.0),
          doubleArrayOf(82.0, 12.0, 8.0),
          doubleArrayOf(206.0, 36.0, 16.0),
          doubleArrayOf(222.0, -42.0, 17.0),
          doubleArrayOf(32.0, 54.0, 14.0),
          doubleArrayOf(20.0, -46.0, 15.0),
      )

  private inline fun storms(lon: Double, lat: Double, each: (Double, Double, Double) -> Unit) {
    for ((x, y, size) in STORMS) {
      val dx = ((lon - x + 540).mod(360.0) - 180) * cos(Math.toRadians(lat))
      val dy = lat - y
      val d = hypot(dx, dy) / size
      // 北半球は左巻き、南半球は右巻き
      if (d < 1.8) each(d, atan2(dy, dx) * if (y > 0) 1 else -1, if (y > 0) 1.0 else -1.0)
    }
  }

  /** 雲の厚さ（0〜1）。赤道の帯、中緯度の長い筋、渦。 */
  fun cloud(lon: Double, lat: Double): Double {
    val warp = 14 * grain(lon, lat, 2.3, 2)
    val patch = grain(lon + 1.5 * warp, lat + warp, 4.2, 4)
    val belt =
        .30 * exp(-((lat - 6) / 7) * ((lat - 6) / 7)) +
            .30 * exp(-((abs(lat) - 50) / 15) * ((abs(lat) - 50) / 15)) -
            .17 * exp(-((abs(lat) - 23) / 9) * ((abs(lat) - 23) / 9))
    var thick = ramp(patch + belt, .07, .48)
    storms(lon, lat) { d, angle, _ ->
      val arm = .5 + .5 * cos(2 * angle - 7.5 * d)
      val swirl = exp(-1.6 * d * d) * ramp(arm, .18 + .25 * d, .78) * ramp(d, .03, .10)
      thick = thick * ramp(d, .7, 1.5) + swirl * (1 - ramp(d, 1.3, 1.8))
    }
    return Show.clamp(thick)
  }

  /** 雲の流れる向き（ラジアン、東が0、北が π/2）。 */
  fun flow(lon: Double, lat: Double): Double {
    var way = .9 * grain(lon, lat, 3.0, 2) + .25 * sin(4 * PI * lon / 180)
    storms(lon, lat) { d, angle, turn -> if (d < 1.2) way = turn * (angle + PI / 2 - .35) }
    return way
  }
}
