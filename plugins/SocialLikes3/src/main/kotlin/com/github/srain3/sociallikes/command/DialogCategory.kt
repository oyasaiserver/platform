package com.github.srain3.sociallikes.command

import net.kyori.adventure.key.Key

private val dialogStatsOverviewKey = Key.key("sociallikes3", "sldata_stats2_overview")
private val dialogStatsPersonalKey = Key.key("sociallikes3", "sldata_stats2_personal")
private val dialogStatsSocialKey = Key.key("sociallikes3", "sldata_stats2_social")
private val dialogStatsServerKey = Key.key("sociallikes3", "sldata_stats2_server")

internal enum class DialogStatsCategory(
    val textId: String,
    val defaultLabel: String,
    val defaultTooltip: String,
    val key: Key,
) {
  OVERVIEW("overview", "概要", "主要指標の比較表を見る", dialogStatsOverviewKey),
  PERSONAL("personal", "あなたのデータ", "建築Top5、築日数、活動リズム、継続日数", dialogStatsPersonalKey),
  SOCIAL("social", "交流と宣伝", "相互、リピーター、最速サポーター、宣伝効果", dialogStatsSocialKey),
  SERVER("server", "サーバー全体", "ワールド別比率、週次推移、全体一番乗り", dialogStatsServerKey);

  companion object {
    fun byKey(key: Key): DialogStatsCategory? = entries.firstOrNull { it.key == key }

    fun parse(raw: String?): DialogStatsCategory? =
        when (raw?.lowercase(java.util.Locale.ROOT)) {
          "overview",
          "0",
          "top" -> OVERVIEW
          "personal",
          "builds",
          "given",
          "1",
          "my",
          "own",
          "me" -> PERSONAL
          "social",
          "publicity",
          "2",
          "community",
          "share" -> SOCIAL
          "server",
          "global",
          "3",
          "all" -> SERVER
          else -> entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        }
  }
}

internal fun dialogStatsCategoryLabel(category: DialogStatsCategory): String =
    stats2Text(
        "Section.stats2.category.${category.textId}.label",
        category.defaultLabel,
    )

internal fun dialogStatsCategoryTooltip(category: DialogStatsCategory): String =
    stats2Text(
        "Section.stats2.category.${category.textId}.tooltip",
        category.defaultTooltip,
    )
