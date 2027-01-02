package icu.oyasai.games.planetarium

import kotlin.math.roundToInt
import org.joml.Vector3f

/** 上映に合わせて流す曲。 */
sealed interface Music {
  /** OyasaiMusic に登録された曲。 */
  data class Song(val id: Int) : Music

  /** 同梱か、サーバーに置いた `<名前>.oyasai`。 */
  data class Score(val name: String) : Music
}

/** 上映できる内容1つ。時刻はすべて [speed] を掛ける前の分。 */
class Course(
    val id: String,
    val title: String,
    val description: List<String>,
    val icon: String,
    val order: Int,
    val minutes: Double,
    val speed: Double,
    /** 日没・日の出の方位（北0、東90）。null なら夜から始まる・夜のまま終わる。 */
    val sunset: Double?,
    val sunrise: Double?,
    val milkyWay: Boolean,
    val sky: List<Key>,
    /** true なら [Key.hour] は恒星時ではなく、今夜の始まりから何時間後か。 */
    val tonight: Boolean,
    val starNames: Set<String>,
    /** 星座の略号ごとの、線と名前を出す時間。 */
    val figures: Map<String, List<Span>>,
    val allFigures: Span?,
    val guides: List<Guide>,
    val captions: List<Caption>,
    val travel: List<Waypoint>,
    val showers: List<Shower>,
    /** 時刻と道筋を決めた流れ星。 */
    val streaks: List<Streak>,
    val aurora: List<Aurora.Key>,
    val cluster: Cluster?,
    /** 天の川の外の銀河を、明るいほうからどこまで出すか（0〜1）。空ならなし。 */
    val galaxies: List<Level>,
    val marks: List<Mark>,
    /** 太陽系から何光年までの星を出すか。空なら全部。 */
    val horizon: List<Level>,
    /** 街明かりの強さ（0〜1）。空ならなし。 */
    val cityLight: List<Level>,
    /** 星の通った跡を残す間。 */
    val trails: Span?,
    val music: Music?,
    val musicLoop: Boolean,
    /** プレイヤーの星と、みんなが描いた星座を出す。 */
    val players: Boolean,
    val cosmos: Cosmos?,
    category: Category? = null,
) {
  /** [year] は西暦で、星の動きを決める。[axisYear] は地球の軸の向きを決める年。 */
  class Key(
      val at: Double,
      val hour: Double,
      val latitude: Double,
      val year: Double,
      val axisYear: Double,
  )

  /** 時刻 [at] の値。 */
  class Level(val at: Double, val value: Double)

  class Span(val from: Double, val to: Double)

  /** 「冬の大三角」のように、星座とは別に星を結ぶ図形。 */
  class Guide(val stars: List<String>, val span: Span)

  class Caption(val at: Double, val text: String)

  /** 空の1点 [place] に付ける、印と名前。 */
  class Mark(val place: Vector3f, val text: String, val span: Span)

  val seconds = (minutes * 60 / speed).roundToInt()

  val category = category ?: Category.defaultFor(id, cosmos?.key, players, tonight)

  val ticks
    get() = seconds * 20

  /** このコースだけで使う板。作るのに時間がかかるので、読み込んだときに用意して使い回す。 */
  val swarms = Swarm.of(this)

  val length = "約${seconds / 60}分" + if (seconds % 60 == 0) "" else "${seconds % 60}秒"

  /** 開始から [ticks] たったときのコース内の時刻。 */
  fun timeAt(ticks: Int) = (speed * ticks / 1200).coerceIn(0.0, minutes)

  /** コース内の時刻 [t] は、開始から何 tick か。 */
  fun tickAt(t: Double) = (t * 1200 / speed).roundToInt()

  /** 星座の略号 [id] の線と名前を出す時間。 */
  fun spans(id: String) = figures[id].orEmpty() + listOfNotNull(allFigures)

  companion object {
    /** 設定を読む。書き間違いは、直せるように場所を添えて [IllegalArgumentException] にする。 */
    fun parse(id: String, values: Map<String, Any?>): Course {
      val root = Fields("", values)
      val minutes = root.number("minutes", .5..60.0)
      val sunset = root.numberOrNull("sunset", 0.0..360.0)
      val sunrise = root.numberOrNull("sunrise", 0.0..360.0)
      require((sunset == null && sunrise == null) || minutes >= 1) {
        "sunset か sunrise を使うなら minutes は1以上にしてください"
      }
      val sky = root.entries("sky")
      val tonight = sky.any { it.has("tonight") }
      val keys = sky.map {
        val year = it.number("year", YEARS, PRESENT)
        Key(
                it.number("at", 0.0..minutes),
                it.number(if (tonight) "tonight" else "hour", -240.0..240.0),
                it.number("latitude", -90.0..90.0),
                year,
                it.number("axis-year", YEARS, year),
            )
            .also { _ -> it.finish() }
      }
      require(keys.isNotEmpty()) { "sky がありません" }
      require(keys[0].at == 0.0) { "sky は at: 0 から始めてください" }
      requireSorted("sky", keys.map { it.at })

      fun Fields.span() =
          Span(number("from", 0.0..minutes), number("to", 0.0..minutes)).also {
            require(it.from < it.to) { "$where: from は to より小さくしてください" }
          }
      val figures = HashMap<String, MutableList<Span>>()
      for (f in root.entries("figures")) {
        val span = f.span()
        for (name in f.texts("constellations")) {
          val key = requireNotNull(Catalog.constellations[name]) { "${f.where}: 星座「$name」はありません" }
          figures.getOrPut(key) { ArrayList() } += span
        }
        f.finish()
      }
      val guides =
          root.entries("guides").map { g ->
            val stars = g.texts("stars").onEach { requireStar(g.where, it) }
            require(stars.size >= 2) { "${g.where}: stars は2つ以上書いてください" }
            Guide(stars, g.span()).also { g.finish() }
          }
      val travel =
          root.entries("travel").map { w ->
            val star = w.textOrNull("toward")?.also { requireStar(w.where, it) }
            val place = w.placeOrNull("place")
            require((star == null) != (place == null)) {
              "${w.where}: toward か place のどちらか1つを書いてください"
            }
            val direction = place ?: Catalog.named.getValue(star!!).direction
            val distance = w.number("light-years", 0.0..FARTHEST)
            Waypoint(w.number("at", 0.0..minutes), Vector3f(direction).mul(distance.toFloat()))
                .also { w.finish() }
          }
      requireSorted("travel", travel.map { it.at })
      val showers =
          root.entries("meteors").map { m ->
            val radiant = requireNotNull(m.placeOrNull("radiant")) { "${m.where} の radiant がありません" }
            val span = m.span()
            // 数字1つなら一定、並べて書けば増減する
            val rate =
                if (!m.isList("per-minute"))
                    listOf(Level(span.from, m.number("per-minute", .1..MOST_METEORS)))
                else
                    m.entries("per-minute").map { l ->
                      Level(l.number("at", 0.0..minutes), l.number("count", 0.0..MOST_METEORS))
                          .also { l.finish() }
                    }
            require(rate.isNotEmpty()) { "${m.where} の per-minute がありません" }
            requireSorted("${m.where} の per-minute", rate.map { it.at })
            Shower(span, radiant, rate).also { m.finish() }
          }
      val streaks =
          root.entries("streaks").map { s ->
            val from = requireNotNull(s.heightOrNull("from")) { "${s.where} の from がありません" }
            val to = requireNotNull(s.heightOrNull("to")) { "${s.where} の to がありません" }
            require(from.dot(to) in 0f..<1f) { "${s.where}: from と to は90度までの別の向きにしてください" }
            Streak(s.number("at", 0.0..minutes), from, to).also { s.finish() }
          }
      val aurora =
          root.entries("aurora").map { a ->
            Aurora.Key(
                    a.number("at", 0.0..minutes),
                    a.number("light", 0.0..1.0),
                    a.number("rise", 0.0..1.0),
                )
                .also { a.finish() }
          }
      requireSorted("aurora", aurora.map { it.at })
      val cluster =
          root.child("cluster")?.let { c ->
            val place = requireNotNull(c.placeOrNull("place")) { "${c.where} の place がありません" }
            val distance = c.number("light-years", 100.0..FARTHEST).toFloat()
            Cluster(place.mul(distance), c.number("stars", 1.0..3000.0, 1500.0).toInt()).also {
              c.finish()
            }
          }
      val marks =
          root.entries("marks").map { m ->
            val place = requireNotNull(m.placeOrNull("place")) { "${m.where} の place がありません" }
            Mark(place, m.text("text"), m.span()).also { m.finish() }
          }
      fun levels(key: String, value: String, range: ClosedRange<Double>) =
          root
              .entries(key)
              .map { l ->
                Level(l.number("at", 0.0..minutes), l.number(value, range)).also { l.finish() }
              }
              .also { found -> requireSorted(key, found.map { it.at }) }
      val trails = root.child("trails")
      val all = root.child("all-figures")
      val captions =
          root.entries("captions").map { c ->
            val text = c.text("text")
            val clock = "{date}" in text || "{time}" in text
            require(tonight || !clock) {
              "${c.where}: {date} と {time} は sky に tonight を書いたときだけ使えます"
            }
            Caption(c.number("at", 0.0..minutes), text).also { c.finish() }
          }
      val course =
          Course(
              id,
              root.text("title"),
              root.texts("description"),
              root.text("icon"),
              root.number("order", -1000.0..1000.0, 100.0).toInt(),
              minutes,
              root.number("speed", .1..10.0, 1.0),
              sunset,
              sunrise,
              root.flag("milky-way", true),
              keys,
              tonight,
              root.texts("star-names").onEach { requireStar("star-names", it) }.toSet(),
              figures,
              all?.span(),
              guides,
              captions.sortedBy { it.at },
              travel,
              showers,
              streaks,
              aurora,
              cluster,
              levels("galaxies", "level", 0.0..1.0),
              marks,
              levels("horizon-distance", "limit", 0.0..100_000.0),
              levels("city-light", "level", 0.0..1.0),
              trails?.span(),
              root.musicOrNull("music"),
              root.flag("music-loop", false),
              root.flag("players", false),
              root.textOrNull("cosmos")?.let { key ->
                requireNotNull(Cosmos.entries.find { it.key == key }) { "cosmos「$key」はありません" }
              },
              root.textOrNull("category")?.let { key ->
                requireNotNull(Category.entries.find { it.key == key }) { "category「$key」はありません" }
              },
          )
      all?.finish()
      trails?.finish()
      root.finish()
      return course
    }

    /** 星の表の基準の年。 */
    const val PRESENT = 2000.0

    /** 太陽系から離れられる距離（光年）。 */
    private const val FARTHEST = 50_000.0

    /** 1分に流せる流れ星の数。 */
    private const val MOST_METEORS = 10_000.0

    /** 今の動きのまま延ばして見せる範囲。 */
    private val YEARS = -2_000_000.0..2_000_000.0

    private fun requireSorted(where: String, times: List<Double>) =
        require(times.zipWithNext().all { (a, b) -> a < b }) { "$where は時刻の小さい順に書いてください" }

    private fun requireStar(where: String, name: String) =
        require(name in Catalog.named) { "$where: 星「$name」はありません" }
  }
}
