package icu.oyasai.games.planetarium

import java.io.File
import java.util.logging.Logger
import org.bukkit.configuration.file.YamlConfiguration

/**
 * 選べるコース。同梱のものに、サーバーの [folder] にある `<ID>.yml` を足す。同じ ID なら置き換える。
 *
 * 曲も同じで、同梱の `<名前>.oyasai` より、サーバーの [scores] にあるものを先に使う。
 *
 * [isIcon] はアイテムとして出せる名前かを答える。
 */
class CourseLibrary(
    private val folder: File,
    private val scores: File,
    private val logger: Logger,
    private val isIcon: (String) -> Boolean,
) {
  var all: List<Course> = emptyList()
    private set

  /** 読み込んだ曲。 */
  private val music = HashMap<String, ByteArray>()

  /** コースが使う曲 [name] の中身。読めなかったものは null。 */
  fun score(name: String): ByteArray? = music[name]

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
    for (f in files) {
      val id = f.nameWithoutExtension
      val replaced = sources[id]
      read(id) { f.readText() }
      // base に自分の ID を書いたら、同梱のコースの一部だけを変える
      val own = sources[id]
      if (replaced != null && own != null && own["base"] == id)
          sources[id] = replaced + own - "base"
    }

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
    if (sorted.size > MAX) problems += "読み込めるのは${MAX}本までです。残りは出しません"
    all = sorted.take(MAX)
    music.clear()
    for (name in all.mapNotNull { (it.music as? Music.Score)?.name }.distinct()) {
      try {
        music[name] = readScore(name)
      } catch (e: Exception) {
        // 曲だけの問題なら、上映は無音で続けられる
        problems += "$name.oyasai: ${e.message}"
      }
    }
    problems.forEach { logger.warning("プラネタリウムの $it") }
    return problems
  }

  private fun readScore(name: String): ByteArray {
    val own = File(scores, "$name.oyasai")
    val bytes =
        if (own.isFile) own.readBytes()
        else
            javaClass.getResourceAsStream("/planetarium/music/$name.oyasai")?.use { it.readBytes() }
    requireNotNull(bytes) { "曲がありません" }
    require(bytes.size > 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "OYMI") {
      "OyasaiMusic で書き出した .oyasai ではありません"
    }
    return bytes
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
    val BUNDLED =
        listOf(
            // 1段目は、字幕で案内する7本
            "main",
            "spring_autumn",
            "summer",
            "star_cluster",
            "trails_and_time",
            "lost_and_light",
            "aurora",
            // 2段目は、宇宙の旅と言葉の少ないショーと、自由に眺めるもの
            "gargantua",
            "universe_history",
            "pillars_of_creation",
            "cosmic_web",
            "supernova_pulsar",
            "binary_sun",
            "meteor_storm",
            "tonight",
            "winter",
            "oyasai_sky",
            "fast",
            // 3段目の続きは、星空に模式図を重ねるもの
            "comet_tails",
            "ring_occultation",
            // 太陽と彗星の物語
            "solar_heart",
            "halley_2000",
        )

    /** 読み込む本数の上限。操作パネルに並ぶのは、先頭の [Panel.SHOWN] 本まで。 */
    const val MAX = 64

    fun bundled(id: String): String =
        checkNotNull(javaClass.getResourceAsStream("/planetarium/courses/$id.yml")) { "$id がありません" }
            .bufferedReader()
            .use { it.readText() }
  }
}
