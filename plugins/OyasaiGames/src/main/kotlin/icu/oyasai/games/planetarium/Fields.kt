package icu.oyasai.games.planetarium

import org.bukkit.configuration.ConfigurationSection
import org.joml.Vector3f

/** 設定の1かたまり。読まなかった項目が残っていれば、書き間違いとみなす。 */
class Fields(val where: String, private val values: Map<*, *>) {
  private val used = HashSet<String>()

  private fun path(key: String) = if (where.isEmpty()) key else "$where の $key"

  private fun raw(key: String): Any? {
    used += key
    return values[key]
  }

  fun has(key: String) = values[key] != null

  fun isList(key: String) = values[key] is List<*>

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

  /** 曲。数字なら OyasaiMusic の曲 ID、文字なら `.oyasai` ファイルの名前。 */
  fun musicOrNull(key: String): Music? {
    val value = raw(key) ?: return null
    if (value is Int && value > 0) return Music.Song(value)
    require(value is String && Theater.validId(value)) {
      "${path(key)} は1以上の整数（曲の ID）か、.oyasai の名前（半角の英小文字・数字・_・-）にしてください"
    }
    return Music.Score(value)
  }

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

  /** `[方位, 高度]`（度）。 */
  fun heightOrNull(key: String): Vector3f? {
    val (azimuth, altitude) = pairOrNull(key, "方位, 高度", 0.0..90.0) ?: return null
    return Sky.horizontal(azimuth, altitude)
  }

  /** `[赤経, 赤緯]`（度）。 */
  fun placeOrNull(key: String): Vector3f? {
    val (ra, dec) = pairOrNull(key, "赤経, 赤緯", -90.0..90.0) ?: return null
    return Sky.equatorial(ra, dec)
  }

  private fun pairOrNull(
      key: String,
      names: String,
      heights: ClosedRange<Double>,
  ): Pair<Double, Double>? {
    val value = raw(key) ?: return null
    val (a, b) =
        (value as? List<*>)?.map { (it as? Number)?.toDouble() }?.takeIf { it.size == 2 }
            ?: listOf(null, null)
    require(a != null && b != null && a in -360.0..360.0 && b in heights) {
      "${path(key)} は [$names] を度で書いてください"
    }
    return a to b
  }

  fun textOrNull(key: String): String? = if (has(key)) text(key) else null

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
