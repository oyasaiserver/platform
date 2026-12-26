package icu.oyasai.games.planetarium

import java.io.File
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.joml.Vector3f

/** プレイヤーが描いて名前を付けた星座。[lines] は両端の星の [Star.id]。 */
class Drawing(
    val author: UUID,
    val owner: String,
    val name: String,
    val lines: List<Pair<String, String>>,
    /** 描いた時刻（1970年からの秒）。 */
    val at: Long,
) {
  /** 線の両端。知らない星があれば空。 */
  val segments: List<Pair<Body, Body>> by lazy {
    val ends = lines.flatMap { listOf(it.first, it.second) }.distinct()
    val bodies = ends.associateWith(Resident::body)
    if (bodies.values.any { it == null }) emptyList()
    else lines.map { (a, b) -> bodies.getValue(a)!! to bodies.getValue(b)!! }
  }

  /** 線の端になっている点。 */
  val corners: List<Body> by lazy { segments.flatMap { listOf(it.first, it.second) }.distinct() }

  /** 星座の中ほどの向き（赤道座標）。 */
  val middle: Vector3f by lazy {
    corners.fold(Vector3f()) { sum, b -> sum.add(b.direction) }.normalize()
  }

  companion object {
    const val MOST_LINES = 48
    private const val LONGEST_NAME = 12
    private val FORBIDDEN =
        setOf(
            CharCategory.CONTROL,
            CharCategory.FORMAT,
            CharCategory.PRIVATE_USE,
            CharCategory.SURROGATE,
            CharCategory.UNASSIGNED,
            CharCategory.LINE_SEPARATOR,
            CharCategory.PARAGRAPH_SEPARATOR,
            // 文字の上下に積み重なって、ほかの表示を塗りつぶすもの
            CharCategory.NON_SPACING_MARK,
            CharCategory.ENCLOSING_MARK,
        )

    /** 入力 [text] を「○○座」に整える。使えない文字があるか、1〜12文字に収まらなければ null。 */
    fun nameOf(text: String): String? {
      val tidy = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
      // 絵文字などは2つの組で1文字になるので、文字の種類は組にしてから調べる
      val points = tidy.codePoints().toArray()
      if (points.any { CharCategory.valueOf(Character.getType(it)) in FORBIDDEN || it == '§'.code })
          return null
      val body = tidy.trim().replace(Regex("\\s+"), " ").removeSuffix("座").trim()
      return if (body.codePointCount(0, body.length) in 1..LONGEST_NAME) "${body}座" else null
    }
  }
}

/** みんなの星座の保存先（constellations.yml）。1人1つで、描き直すと置き換わる。 */
class Drawings(private val file: File, private val logger: Logger) {
  private val drawings = LinkedHashMap<UUID, Drawing>()

  val all: Collection<Drawing>
    get() = drawings.values

  operator fun get(author: UUID) = drawings[author]

  /** 読めないものがあれば、上書きで失わないようファイルの控えを残して、読めたものだけを使う。 */
  fun load() {
    drawings.clear()
    val broken =
        readEntries(file, logger) { id, s ->
          val lines =
              s.getStringList("lines").map { row ->
                val (a, b) = row.split(" ")
                a to b
              }
          require(lines.size in 1..Drawing.MOST_LINES) { "線の数" }
          val author = UUID.fromString(id)
          drawings[author] =
              Drawing(
                  author,
                  requireNotNull(s.getString("owner")),
                  requireNotNull(s.getString("name")),
                  lines,
                  s.getLong("at"),
              )
        }
    if (broken) file.copyTo(File(file.path + ".broken"), overwrite = true)
  }

  fun put(d: Drawing) {
    drawings[d.author] = d
    save()
  }

  fun remove(author: UUID): Drawing? = drawings.remove(author)?.also { save() }

  private fun save() {
    val yaml = YamlConfiguration()
    for (d in all) {
      val s = yaml.createSection(d.author.toString())
      s["owner"] = d.owner
      s["name"] = d.name
      s["at"] = d.at
      s["lines"] = d.lines.map { (a, b) -> "$a $b" }
    }
    yaml.replace(file)
  }
}

/** ドームを訪れたことのある人の、最後の名前と日時（visitors.yml）。新しい順に [MOST] 人まで覚える。 */
class Visitors(private val file: File, private val logger: Logger) {
  class Visitor(val name: String, val last: Long)

  private val visitors = HashMap<UUID, Visitor>()
  private var dirty = false

  /** 最近来た順。 */
  val recent: List<Pair<UUID, String>>
    get() = visitors.entries.sortedByDescending { it.value.last }.map { it.key to it.value.name }

  fun load() {
    visitors.clear()
    readEntries(file, logger) { id, s ->
      visitors[UUID.fromString(id)] =
          Visitor(requireNotNull(s.getString("name")), s.getLong("last"))
    }
  }

  /** [now]（秒）にドームの中にいた。 */
  fun visit(who: UUID, name: String, now: Long) {
    val before = visitors[who]
    if (before != null && before.name == name && now - before.last < FRESH) return
    visitors[who] = Visitor(name, now)
    if (visitors.size > MOST) visitors.remove(visitors.minBy { it.value.last }.key)
    dirty = true
  }

  /** 変わっていれば書き出す。 */
  fun save() {
    if (!dirty) return
    dirty = false
    val yaml = YamlConfiguration()
    for ((id, v) in visitors) {
      val s = yaml.createSection(id.toString())
      s["name"] = v.name
      s["last"] = v.last
    }
    yaml.replace(file)
  }

  companion object {
    const val MOST = 250

    /** 同じ人の日時は、これだけたつまで書き直さない（秒）。 */
    private const val FRESH = 600
  }
}

/** [file] の1人ずつを [read] に渡す。読めないものは飛ばし、1つでもあれば true。 */
private fun readEntries(
    file: File,
    logger: Logger,
    read: (String, ConfigurationSection) -> Unit,
): Boolean {
  if (!file.exists()) return false
  val yaml = YamlConfiguration()
  try {
    yaml.load(file)
  } catch (e: Exception) {
    logger.log(Level.WARNING, "${file.name} を読めません", e)
    return true
  }
  var broken = false
  for (id in yaml.getKeys(false)) {
    try {
      read(id, requireNotNull(yaml.getConfigurationSection(id)))
    } catch (e: RuntimeException) {
      broken = true
      logger.warning("${file.name} の $id を読めません: ${e.message}")
    }
  }
  return broken
}

/** 『おやさいの空』に集まる、プレイヤーの星とみんなの星座。すべてのドームで共通。 */
class Community(
    val visitors: Visitors,
    val drawings: Drawings,
    /** サーバーにいて、姿を隠していない人。 */
    private val online: () -> Collection<Player>,
) {
  private val stars = HashMap<UUID, Resident>()

  /** 星座を描いている最中で、アクションバーを操作の案内に使っている人。 */
  val drawing = HashSet<UUID>()

  fun star(who: UUID) = stars[who]

  /** 今夜の空に出すプレイヤーの星。オンラインの全員と、最近来た人から合わせて [MOST] 人ほど。 */
  fun gather(): List<Resident> {
    val here = online().associate { it.uniqueId to it.name }
    val rest = visitors.recent.filter { it.first !in here }.take(maxOf(0, MOST - here.size))
    val shown =
        (here.toList() + rest).map { (who, name) ->
          stars.getOrPut(who) { Resident(who, name) }.also { it.owner = name }
        }
    for (s in stars.values) {
      s.online = s.who in here
      s.figure = drawings[s.who]?.name
    }
    return shown
  }

  companion object {
    const val MOST = 220

    /** 運営が姿を隠していることが、星から分からないようにする。 */
    fun isHidden(player: Player) = player.getMetadata("vanished").any { it.asBoolean() }
  }
}
