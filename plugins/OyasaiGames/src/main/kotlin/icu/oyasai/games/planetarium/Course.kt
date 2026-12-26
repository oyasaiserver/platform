package icu.oyasai.games.planetarium

import java.io.File
import java.util.logging.Logger
import kotlin.math.min
import kotlin.math.roundToInt
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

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
    /** 全部の星座線が出きるまで。 */
    val allFiguresFade: Double,
    val guides: List<Guide>,
    val captions: List<Caption>,
) {
  class Key(val at: Double, val hour: Double, val latitude: Double)

  class Span(val from: Double, val to: Double)

  /** 「冬の大三角」のように、星座とは別に星を結ぶ図形。 */
  class Guide(val stars: List<String>, val span: Span)

  class Caption(val at: Double, val text: String)

  val seconds = (minutes * 60 / speed).roundToInt()

  val ticks
    get() = seconds * 20

  val length = "約${seconds / 60}分" + if (seconds % 60 == 0) "" else "${seconds % 60}秒"

  /** 開始から [ticks] たったときのコース内の時刻。 */
  fun timeAt(ticks: Int) = min(minutes, speed * ticks / 1200)

  companion object {
    /** 設定を読む。書き間違いは、直せるように場所を添えて [IllegalArgumentException] にする。 */
    fun parse(id: String, values: Map<String, Any?>): Course {
      val root = Fields("", values)
      val minutes = root.number("minutes", .5..60.0)
      val sunset = root.numberOrNull("sunset", 0.0..360.0)
      val sunrise = root.numberOrNull("sunrise", 0.0..360.0)
      require((sunset == null && sunrise == null) || minutes >= 3) {
        "sunset か sunrise を使うなら minutes は3以上にしてください"
      }
      val sky = root.entries("sky")
      val tonight = sky.any { it.has("tonight") }
      val keys = sky.map {
        Key(
                it.number("at", 0.0..minutes),
                it.number(if (tonight) "tonight" else "hour", -240.0..240.0),
                it.number("latitude", -90.0..90.0),
            )
            .also { _ -> it.finish() }
      }
      require(keys.isNotEmpty()) { "sky がありません" }
      require(keys[0].at == 0.0) { "sky は at: 0 から始めてください" }
      require(keys.zipWithNext().all { (a, b) -> a.at < b.at }) { "sky は at の小さい順に書いてください" }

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
              all?.number("fade", .05..5.0, .4) ?: .4,
              guides,
              captions.sortedBy { it.at },
          )
      all?.finish()
      root.finish()
      return course
    }

    private fun requireStar(where: String, name: String) =
        require(name in Catalog.named) { "$where: 星「$name」はありません" }
  }

  /** 設定の1かたまり。読まなかった項目が残っていれば、書き間違いとみなす。 */
  private class Fields(val where: String, private val values: Map<*, *>) {
    private val used = HashSet<String>()

    private fun path(key: String) = if (where.isEmpty()) key else "$where の $key"

    private fun raw(key: String): Any? {
      used += key
      return values[key]
    }

    fun has(key: String) = values[key] != null

    fun numberOrNull(key: String, range: ClosedRange<Double>): Double? {
      val value = raw(key) ?: return null
      val n = (value as? Number)?.toDouble()
      require(n != null && n in range) {
        "${path(key)} は ${range.start}〜${range.endInclusive} の数字にしてください"
      }
      return n
    }

    fun number(key: String, range: ClosedRange<Double>, default: Double? = null): Double =
        requireNotNull(numberOrNull(key, range) ?: default) { "${path(key)} がありません" }

    fun text(key: String): String {
      val value = raw(key)
      require(value != null && value !is Collection<*> && value !is Map<*, *>) {
        "${path(key)} がありません"
      }
      return value.toString()
    }

    fun texts(key: String): List<String> {
      val value = raw(key) ?: return emptyList()
      require(value is List<*>) { "${path(key)} は [ ] で囲んでください" }
      return value.map { it.toString() }
    }

    fun flag(key: String, default: Boolean): Boolean {
      val value = raw(key) ?: return default
      require(value is Boolean) { "${path(key)} は true か false にしてください" }
      return value
    }

    fun child(key: String): Fields? {
      val value = raw(key) ?: return null
      val map = (value as? ConfigurationSection)?.getValues(false) ?: value as? Map<*, *>
      return Fields(path(key), requireNotNull(map) { "${path(key)} の書き方が違います" })
    }

    fun entries(key: String): List<Fields> {
      val value = raw(key) ?: return emptyList()
      require(value is List<*>) { "${path(key)} は - で始まる行を並べてください" }
      return value.withIndex().map { (i, v) ->
        val name = "${path(key)} の${i + 1}番目"
        Fields(name, requireNotNull(v as? Map<*, *>) { "$name の書き方が違います" })
      }
    }

    fun finish() {
      val unknown = values.keys.map { it.toString() } - used
      require(unknown.isEmpty()) {
        "知らない項目です: ${unknown.joinToString()}" + if (where.isEmpty()) "" else "（$where）"
      }
    }
  }
}

/**
 * 選べるコース。同梱のものに、サーバーの [folder] にある `<ID>.yml` を足す。同じ ID なら置き換える。
 *
 * [isIcon] はアイテムとして出せる名前かを答える。
 */
class CourseLibrary(
    private val folder: File,
    private val logger: Logger,
    private val isIcon: (String) -> Boolean,
) {
  var all: List<Course> = emptyList()
    private set

  /** 読み直し、読めなかったファイルの説明を返す。読めなかったコースだけを外し、残りは使う。 */
  fun load(): List<String> {
    val problems = ArrayList<String>()
    val sources = LinkedHashMap<String, Map<String, Any?>>()
    fun read(id: String, text: () -> String) {
      try {
        require(Theater.validId(id)) { "ファイル名は半角の英小文字・数字・_・- にしてください" }
        sources[id] = YamlConfiguration().apply { loadFromString(text()) }.getValues(false)
      } catch (e: Exception) {
        sources.remove(id)
        problems += "$id.yml: ${e.message}"
      }
    }
    for (id in BUNDLED) read(id) { bundled(id) }
    val files = folder.listFiles { f -> f.isFile && f.extension == "yml" }.orEmpty().sorted()
    for (f in files) read(f.nameWithoutExtension) { f.readText() }

    val courses = ArrayList<Course>()
    for ((id, own) in sources) {
      if (own["enabled"] == false) continue
      try {
        val course = Course.parse(id, resolve(own, sources) - "enabled")
        require(isIcon(course.icon)) { "icon「${course.icon}」というアイテムはありません" }
        courses += course
      } catch (e: IllegalArgumentException) {
        problems += "$id.yml: ${e.message}"
      }
    }
    val sorted = courses.sortedWith(compareBy(Course::order, Course::id))
    if (sorted.size > MAX) problems += "操作パネルに出せるのは${MAX}本までです。残りは出しません"
    all = sorted.take(MAX)
    problems.forEach { logger.warning("プラネタリウムのコース $it") }
    return problems
  }

  /** `base` があれば、そのコースの内容を土台にして、書いてある項目だけ置き換える。 */
  private fun resolve(
      own: Map<String, Any?>,
      sources: Map<String, Map<String, Any?>>,
  ): Map<String, Any?> {
    val base = own["base"]?.toString() ?: return own
    val parent = requireNotNull(sources[base]) { "base「$base」を読めません" }
    require("base" !in parent) { "base「$base」も base を使っています。元のコースを指定してください" }
    return parent + own - "base"
  }

  companion object {
    val BUNDLED = listOf("main", "short", "winter", "summer", "tonight")

    /** 操作パネルの3段分。 */
    const val MAX = 21

    fun bundled(id: String): String =
        checkNotNull(javaClass.getResourceAsStream("/planetarium/courses/$id.yml")) { "$id がありません" }
            .bufferedReader()
            .use { it.readText() }
  }
}
