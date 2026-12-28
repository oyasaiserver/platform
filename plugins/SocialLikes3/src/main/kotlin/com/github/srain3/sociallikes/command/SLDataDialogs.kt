@file:Suppress("UnstableApiUsage")

package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.Tools
import com.github.srain3.sociallikes.Tools.color
import com.github.srain3.sociallikes.datas.SLDatabase
import com.github.srain3.sociallikes.stats.SLDataStatsService
import com.github.srain3.sociallikes.stats.SLDataStatsService.LikeSeries
import com.github.srain3.sociallikes.stats.SLDataStatsService.Period
import com.github.srain3.sociallikes.stats.SLDataStatsService.RankingPeriod
import io.papermc.paper.connection.PlayerGameConnection
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.event.player.PlayerCustomClickEvent
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.type.DialogType
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlin.math.max
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.Style
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta

internal object SLDataDialogs {
  private const val DIALOG_BODY_WIDTH = 520
  private const val DIALOG_BUTTON_WIDTH = 130
  private const val DIALOG_ACTION_COLUMNS = 2

  private val activeDialogRequests = mutableMapOf<UUID, DialogRequest>()
  private val activeDialogRankingPeriods = mutableMapOf<UUID, RankingPeriod>()
  private val activeDialogStatsTargets = mutableMapOf<UUID, DialogStatsTarget>()
  private val activeDialogStatsCategories = mutableMapOf<UUID, DialogStatsCategory>()
  private val dialogStatsIncludeLifeWorld = mutableMapOf<UUID, Boolean>()

  private val dialogWeekKey = Key.key("sociallikes3", "sldata_week")
  private val dialogMonthKey = Key.key("sociallikes3", "sldata_month")
  private val dialogYearKey = Key.key("sociallikes3", "sldata_year")
  private val dialogOtherFormatsKey = Key.key("sociallikes3", "sldata_other_formats")
  private val dialogOtherFormatsBackKey = Key.key("sociallikes3", "sldata_other_formats_back")
  private val dialogPreviewGraphKey = Key.key("sociallikes3", "sldata_preview_graph")
  private val dialogRankingKey = Key.key("sociallikes3", "sldata_ranking")
  private val dialogRankingWeekKey = Key.key("sociallikes3", "sldata_ranking_week")
  private val dialogRankingMonthKey = Key.key("sociallikes3", "sldata_ranking_month")
  private val dialogRankingYearKey = Key.key("sociallikes3", "sldata_ranking_year")
  private val dialogRankingAllKey = Key.key("sociallikes3", "sldata_ranking_all")
  private val dialogStatsKey = Key.key("sociallikes3", "sldata_stats2")
  private val dialogStatsReloadKey = Key.key("sociallikes3", "sldata_stats2_reload")
  private val dialogStatsPeriodKey = Key.key("sociallikes3", "sldata_stats2_period")
  private val activeDialogStatsPeriods =
      java.util.concurrent.ConcurrentHashMap<UUID, RankingPeriod>()
  private val dialogStatsWorldFilterKey = Key.key("sociallikes3", "sldata_stats2_world_filter")
  private val dialogStatsSettingsKey = Key.key("sociallikes3", "sldata_stats2_settings")
  private val dialogStatsSettingsBackKey = Key.key("sociallikes3", "sldata_stats2_settings_back")

  private val dialogCloseKey = Key.key("sociallikes3", "sldata_close")

  /**
   * Public, friction-free aggregate. Unlike /sldata dialog stats2 it contains no player-specific
   * behavioural ranking, so every player may open it.
   */
  internal fun openServerPublicityStats(player: Player) {
    val stats = SLDataStatsService.loadServerPublicityStats(5)
    val palette = dialogTextPalette(player)
    val rows =
        listOf(
            DialogBody.plainMessage(
                Component.text()
                    .style(Style.style().font(DIALOG_FONT).build())
                    .append(Component.text("サーバー公開統計: 宣伝効果\n", NamedTextColor.LIGHT_PURPLE))
                    .append(
                        Component.text(
                            "対象: いいね時刻が揃った建築 ${formatCount(stats.targetBuildCount)}件・リポスト ${formatCount(stats.totalReposts)}回\nリポスト前平均 ${formatAverageCount(stats.normalReactionAverage)}件 → リポスト後平均 ${formatAverageCount(stats.publicityReactionAverage)}件（${formatSignedAverage(stats.reactionDelta)}件）",
                            palette.secondary,
                        )
                    )
                    .build(),
                560,
            ),
            dialogStatsRowsBody(
                palette,
                "宣伝回数ランキング Top5",
                stats.topBuilds.mapIndexed { index, row ->
                  "${index + 1}. ${dialogBuildTitleLabel(row.title, 20)} ${formatCount(row.publicityCount)}回"
                },
                "まだ宣伝履歴はありません。",
            ),
            dialogStatsRowsBody(
                palette,
                "複数回宣伝された建築のイベント分析",
                stats.recurringBuilds.map { row ->
                  "${dialogBuildTitleLabel(row.title, 16)}: リポスト前平均 ${formatAverageCount(row.normalReactionAverage)}件 → リポスト後平均 ${formatAverageCount(row.publicityReactionAverage)}件（${formatSignedAverage(row.reactionDelta)}件）"
                },
                "複数回宣伝された建築はまだありません。",
            ),
        )
    val dialog = Dialog.create { builder ->
      builder
          .empty()
          .base(
              DialogBase.builder(Component.text("SocialLikes サーバー統計", NamedTextColor.LIGHT_PURPLE))
                  .canCloseWithEscape(true)
                  .afterAction(DialogBase.DialogAfterAction.CLOSE)
                  .body(rows)
                  .build()
          )
          .type(
              DialogType.multiAction(listOf(dialogButton("閉じる", "閉じます", dialogCloseKey)))
                  .columns(1)
                  .build()
          )
    }
    player.showDialog(dialog)
    player.sendMessage(Tools.socialLikesLOGO + " &fserver: 宣伝の公開集計を送信しました。".color())
  }

  internal fun openDialog(player: Player, request: DialogRequest) {
    openDialog(player, request.period)
  }

  internal fun openDialog(player: Player, period: Period) {
    // The dialog graph is intentionally fixed at 2x with the low-block axis.
    val size = DialogGraphSize.LARGE
    val config = currentDialogRenderConfig().withWidthStyle(DialogWidthStyle.ASCII_LOW)
    activeDialogRequests[player.uniqueId] = DialogRequest(period)
    val palette = dialogTextPalette(player)
    val series = SLDataStatsService.loadSeries(period, 9)
    val subtitle = dialogSubtitle(series, size, config)
    val graph = buildDialogGraph(series, size, config)
    val bodyWidth = dialogBodyWidth(graph)
    val playerHeadBody = dialogPlayerHeadBody(player, series, bodyWidth, 32, 32)

    val actions =
        listOf(
            dialogButton("週間", "週次に切替", dialogWeekKey),
            dialogButton("月間", "月次に切替", dialogMonthKey),
            dialogButton("年間", "年次に切替", dialogYearKey),
            dialogButton(
                stats2Text("Section.stats2.actions.details_label", "詳細統計"),
                stats2Text(
                    "Section.stats2.actions.details_tooltip",
                    "交流・応援・一番乗りの詳細を表示",
                ),
                dialogStatsKey,
            ),
            dialogButton(
                stats2Text("Section.stats2.actions.other_formats_label", "他の形式で見る"),
                "ランキング",
                dialogOtherFormatsKey,
            ),
        )
    val dialog = Dialog.create { builder ->
      builder
          .empty()
          .base(
              DialogBase.builder(Component.text(summaryTitle(series), NamedTextColor.LIGHT_PURPLE))
                  .canCloseWithEscape(true)
                  .afterAction(DialogBase.DialogAfterAction.CLOSE)
                  .body(
                      listOf(
                          playerHeadBody,
                          DialogBody.plainMessage(
                              Component.text(
                                      subtitle,
                                      palette.secondary,
                                  )
                                  .font(DIALOG_FONT),
                              bodyWidth,
                          ),
                          DialogBody.plainMessage(
                              graph.component,
                              bodyWidth,
                          ),
                      )
                  )
                  .build()
          )
          .type(
              DialogType.multiAction(actions)
                  .columns(2)
                  .exitAction(dialogButton("閉じる", "閉じます", dialogCloseKey))
                  .build()
          )
    }
    player.showDialog(dialog)
    player.sendMessage(
        Tools.socialLikesLOGO + " &fdialog: Paper Dialog APIで送信しました。統合版は不可見込みです。".color()
    )
  }

  private fun dialogTextPalette(player: Player): DialogTextPalette = DialogTextPalette.DEFAULT

  private fun openDialogOtherFormats(player: Player) {
    val actions =
        listOf(
            dialogButton("ランキング", "制作者別いいね数 Top5", dialogRankingKey),
            dialogButton("グラフへ戻る", "通常のグラフへ戻る", dialogOtherFormatsBackKey),
        )
    player.showDialog(
        Dialog.create { builder ->
          builder
              .empty()
              .base(
                  DialogBase.builder(Component.text("他の形式で見る", NamedTextColor.LIGHT_PURPLE))
                      .canCloseWithEscape(true)
                      .afterAction(DialogBase.DialogAfterAction.CLOSE)
                      .body(
                          listOf(
                              DialogBody.plainMessage(
                                  Component.text(
                                          "ランキングや別の表示方式を選べます。",
                                          dialogTextPalette(player).secondary,
                                      )
                                      .font(DIALOG_FONT),
                                  DIALOG_BODY_WIDTH,
                              )
                          )
                      )
                      .build()
              )
              .type(
                  DialogType.multiAction(actions)
                      .columns(2)
                      .exitAction(dialogButton("閉じる", "閉じます", dialogCloseKey))
                      .build()
              )
        }
    )
  }

  internal fun openDialogRanking(
      player: Player,
      period: RankingPeriod = activeDialogRankingPeriods[player.uniqueId] ?: RankingPeriod.WEEK,
  ) {
    activeDialogRankingPeriods[player.uniqueId] = period
    val ranking = SLDataStatsService.loadOwnerLikeRanking(period)
    val rows = ranking.leaders
    val playerNames = SLDatabase.loadPlayerNamesBlocking(rows.map { it.ownerUuid })
    val maxCount = rows.maxOfOrNull { it.currentCount } ?: 0
    val palette = dialogTextPalette(player)
    val bodyWidth = 250
    val body = mutableListOf<DialogBody>()
    body +=
        DialogBody.plainMessage(
            Component.text(
                    "${dialogRankingPeriodLabel(ranking.period, ranking.startDate)}に押された全いいね ／ 合計 ${formatDialogCount(ranking.total, DialogLabelStyle.FULLWIDTH)}",
                    dialogTextPalette(player).secondary,
                )
                .font(DIALOG_FONT),
            bodyWidth,
        )
    body +=
        DialogBody.plainMessage(
            Component.text("制作者ごとの受信いいね数", palette.secondary).font(DIALOG_FONT),
            bodyWidth,
        )
    if (rows.isEmpty()) {
      body +=
          DialogBody.plainMessage(
              Component.text(
                      "${ranking.period.label}のいいねデータはまだありません。",
                      dialogTextPalette(player).secondary,
                  )
                  .font(DIALOG_FONT),
              bodyWidth,
          )
    } else {
      rows.forEachIndexed { index, summary ->
        body +=
            dialogRankingRowBody(
                index,
                summary,
                playerNames,
                maxCount,
                bodyWidth,
            )
      }
    }

    val actions =
        listOf(
            dialogButton("週間", "今週の制作者別いいね数", dialogRankingWeekKey),
            dialogButton("月間", "今月の制作者別いいね数", dialogRankingMonthKey),
            dialogButton("年間", "今年の制作者別いいね数", dialogRankingYearKey),
            dialogButton("全期間", "全いいね（いいね時刻を問わない）", dialogRankingAllKey),
            dialogButton("再読込", "ランキングを再表示", dialogRankingKey),
            dialogButton(
                stats2Text("Section.stats2.actions.graph_label", "通常グラフ"),
                stats2Text("Section.stats2.actions.graph_tooltip", "週次グラフへ戻る"),
                dialogPreviewGraphKey,
            ),
            dialogButton(
                stats2Text("Section.stats2.actions.details_label", "詳細統計"),
                stats2Text(
                    "Section.stats2.actions.details_tooltip",
                    "交流・応援・一番乗りの詳細を表示",
                ),
                dialogStatsKey,
            ),
            dialogButton(
                stats2Text("Section.stats2.actions.other_formats_label", "他の形式で見る"),
                stats2Text(
                    "Section.stats2.actions.other_formats_tooltip",
                    "ランキングを選択",
                ),
                dialogOtherFormatsKey,
            ),
        )
    val dialog = Dialog.create { builder ->
      builder
          .empty()
          .base(
              DialogBase.builder(
                      Component.text(
                          "いいね数 Top5 — ${ranking.period.label}",
                          NamedTextColor.LIGHT_PURPLE,
                      )
                  )
                  .canCloseWithEscape(true)
                  .afterAction(DialogBase.DialogAfterAction.CLOSE)
                  .body(body)
                  .build()
          )
          .type(
              DialogType.multiAction(actions)
                  .columns(2)
                  .exitAction(dialogButton("閉じる", "閉じます", dialogCloseKey))
                  .build()
          )
    }
    player.showDialog(dialog)
    player.sendMessage(
        Tools.socialLikesLOGO + " &fdialog ranking: ヘッド付きTop5をPaper Dialog APIで送信しました。".color()
    )
  }

  internal fun currentCategory(player: Player) =
      activeDialogStatsCategories[player.uniqueId] ?: DialogStatsCategory.OVERVIEW

  internal fun currentPeriod(player: Player) =
      activeDialogStatsPeriods[player.uniqueId] ?: RankingPeriod.ALL

  internal fun openDialogStats(
      player: Player,
      targetUuid: UUID = player.uniqueId,
      targetName: String = player.name,
      category: DialogStatsCategory = currentCategory(player),
      period: RankingPeriod = currentPeriod(player),
  ) {
    activeDialogStatsTargets[player.uniqueId] = DialogStatsTarget(targetUuid, targetName)
    activeDialogStatsCategories[player.uniqueId] = category
    activeDialogStatsPeriods[player.uniqueId] = period
    val tStart = System.currentTimeMillis()

    Bukkit.getScheduler()
        .runTaskAsynchronously(
            Tools.plugin,
            Runnable {
              val tAsyncStart = System.currentTimeMillis()
              val statsContent =
                  buildDialogStatsContent(player, targetUuid, targetName, category, period)
              val includeLifeWorld = statsContent.includeLifeWorld
              val tContentDone = System.currentTimeMillis()

              val currentPeriod = activeDialogStatsPeriods[player.uniqueId] ?: RankingPeriod.ALL
              val periodLabel =
                  when (currentPeriod) {
                    RankingPeriod.WEEK -> "期間: 今週 ▾"
                    RankingPeriod.MONTH -> "期間: 今月 ▾"
                    RankingPeriod.YEAR -> "期間: 今年 ▾"
                    RankingPeriod.ALL -> "期間: 全期間 ▾"
                  }
              val actions =
                  DialogStatsCategory.entries.map { entry ->
                    dialogButton(
                        dialogStatsCategoryLabel(entry),
                        dialogStatsCategoryTooltip(entry),
                        entry.key,
                    )
                  } +
                      listOf(
                          dialogButton(
                              periodLabel,
                              "集計期間を切り替えます（今週/今月/全期間）",
                              dialogStatsPeriodKey,
                          ),
                          dialogButton(
                              stats2Text("Section.stats2.actions.settings_label", "設定・出力... ▾"),
                              stats2Text(
                                  "Section.stats2.actions.settings_tooltip",
                                  "フィルター設定や別形式での出力を選択",
                              ),
                              dialogStatsSettingsKey,
                          ),
                          dialogButton(
                              stats2Text("Section.stats2.actions.reload_label", "再読込 ⟳"),
                              stats2Text("Section.stats2.actions.reload_tooltip", "詳細統計を再表示"),
                              dialogStatsReloadKey,
                          ),
                      )
              val dialog = Dialog.create { builder ->
                builder
                    .empty()
                    .base(
                        DialogBase.builder(
                                Component.text(
                                    statsContent.title,
                                    NamedTextColor.LIGHT_PURPLE,
                                )
                            )
                            .canCloseWithEscape(true)
                            .afterAction(DialogBase.DialogAfterAction.CLOSE)
                            .body(statsContent.bodies)
                            .build()
                    )
                    .type(
                        DialogType.multiAction(actions)
                            .columns(DIALOG_ACTION_COLUMNS)
                            .exitAction(
                                dialogButton(
                                    stats2Text("Section.stats2.actions.close_label", "閉じる"),
                                    stats2Text("Section.stats2.actions.close_tooltip", "閉じます"),
                                    dialogCloseKey,
                                )
                            )
                            .build()
                    )
              }
              val tDialogCreated = System.currentTimeMillis()
              Bukkit.getScheduler()
                  .runTask(
                      Tools.plugin,
                      Runnable {
                        val tMainThread = System.currentTimeMillis()
                        if (player.isOnline) {
                          player.showDialog(dialog)
                          player.sendMessage(
                              Tools.socialLikesLOGO +
                                  " &fdialog stats2: $targetName の詳細統計をPaper Dialog APIで送信しました。"
                                      .color()
                          )
                        }
                        Tools.plugin.logger.info(
                            "[SLData Profiler] openDialogStats total=${tMainThread - tStart}ms (async_wait=${tAsyncStart - tStart}ms, content=${tContentDone - tAsyncStart}ms, dialog_build=${tDialogCreated - tContentDone}ms, dispatch=${tMainThread - tDialogCreated}ms)"
                        )
                      },
                  )
            },
        )
  }

  private fun openDialogStatsSettings(player: Player) {
    val includeLifeWorld = dialogStatsIncludeLifeWorld[player.uniqueId] == true
    val actions = buildList {
      add(
          dialogButton(
              if (includeLifeWorld)
                  stats2Text("Section.stats2.actions.world_exclude_label", "ライフ: 除外 ▾")
              else stats2Text("Section.stats2.actions.world_include_label", "ライフ: 含む ▾"),
              stats2Text(
                  "Section.stats2.actions.world_filter_tooltip",
                  "ワールド別反応のライフワールド表示を切替",
              ),
              dialogStatsWorldFilterKey,
          )
      )
      add(
          dialogButton(
              "戻る ↩",
              "詳細統計へ戻る",
              dialogStatsSettingsBackKey,
          )
      )
    }
    val dialog = Dialog.create { builder ->
      builder
          .empty()
          .base(
              DialogBase.builder(Component.text("設定・エクスポート", NamedTextColor.LIGHT_PURPLE))
                  .canCloseWithEscape(true)
                  .afterAction(DialogBase.DialogAfterAction.CLOSE)
                  .body(
                      listOf(
                          DialogBody.plainMessage(
                              Component.text(
                                      "フィルター設定や、別の形式でのデータ出力を選択できます。",
                                      dialogTextPalette(player).secondary,
                                  )
                                  .font(DIALOG_FONT),
                              DIALOG_BODY_WIDTH,
                          )
                      )
                  )
                  .build()
          )
          .type(
              DialogType.multiAction(actions)
                  .columns(DIALOG_ACTION_COLUMNS)
                  .exitAction(
                      dialogButton(
                          stats2Text("Section.stats2.actions.close_label", "閉じる"),
                          stats2Text("Section.stats2.actions.close_tooltip", "閉じます"),
                          dialogCloseKey,
                      )
                  )
                  .build()
          )
    }
    player.showDialog(dialog)
  }

  private fun buildDialogStatsContent(
      player: Player?,
      targetUuid: UUID,
      targetName: String,
      category: DialogStatsCategory = DialogStatsCategory.OVERVIEW,
      period: RankingPeriod =
          player?.let { activeDialogStatsPeriods[it.uniqueId] } ?: RankingPeriod.ALL,
      forceReload: Boolean = false,
  ): DialogStatsContent {
    val includeLifeWorld = player?.let { dialogStatsIncludeLifeWorld[it.uniqueId] == true } ?: false
    val stats = getOrLoadExtendedStats(targetUuid, includeLifeWorld, period, forceReload)
    val palette = player?.let(::dialogTextPalette) ?: DialogTextPalette.DEFAULT

    val categories =
        linkedMapOf(
            DialogStatsCategory.OVERVIEW to dialogComparisonTableSections(palette, stats),
            DialogStatsCategory.PERSONAL to dialogPersonalSections(palette, stats, targetName),
            DialogStatsCategory.SOCIAL to dialogSocialSections(palette, stats, targetName),
            DialogStatsCategory.SERVER to dialogServerSections(palette, stats, includeLifeWorld),
        )
    val sections = categories[category] ?: categories.getValue(DialogStatsCategory.OVERVIEW)

    return DialogStatsContent(
        title =
            stats2Text(
                "Section.stats2.window.title",
                "SocialLikes 詳細統計: $targetName / ${dialogStatsCategoryLabel(category)}",
                mapOf(
                    "target_name" to targetName,
                    "category_label" to dialogStatsCategoryLabel(category),
                ),
            ),
        includeLifeWorld = includeLifeWorld,
        category = category,
        categories = categories,
        sections = sections,
        defaultDumpColorValues =
            setOf(
                palette.primary.value(),
                palette.secondary.value(),
                NamedTextColor.BLACK.value(),
                NamedTextColor.WHITE.value(),
            ),
    )
  }

  internal fun writeDialogStatsDump(player: Player?, targetUuid: UUID, targetName: String): File {
    val statsContent = buildDialogStatsContent(player, targetUuid, targetName)
    return saveDialogStatsDump(statsContent)
  }

  private fun dialogRankingPeriodLabel(
      period: RankingPeriod,
      startDate: java.time.LocalDate?,
  ): String =
      when (period) {
        RankingPeriod.ALL -> "全期間（いいね時刻を問わない）"
        else ->
            "${period.label}（${startDate?.year}/${startDate?.monthValue}/${startDate?.dayOfMonth}〜）"
      }

  private fun dialogBodyWidth(graph: DialogGraph): Int = max(DIALOG_BODY_WIDTH, graph.width)

  private fun dialogButton(label: String, tooltip: String, key: Key): ActionButton =
      ActionButton.builder(Component.text(label))
          .tooltip(Component.text(tooltip))
          .width(DIALOG_BUTTON_WIDTH)
          .action(DialogAction.customClick(key, null))
          .build()

  private fun dialogPlayerHeadBody(
      player: Player,
      series: LikeSeries,
      bodyWidth: Int,
      iconWidth: Int,
      iconHeight: Int,
  ): DialogBody {
    val head = ItemStack(Material.PLAYER_HEAD)
    val meta = head.itemMeta as? SkullMeta
    if (meta != null) {
      meta.owningPlayer = player
      head.itemMeta = meta
    }
    val latest = series.latest?.count ?: 0
    val description =
        Component.text(
                "${player.name} ／ ${iconWidth}x${iconHeight} ／ 合計 ${formatDialogCount(series.total, DialogLabelStyle.FULLWIDTH)} ／ 最新 ${formatDialogCount(latest, DialogLabelStyle.FULLWIDTH)}",
                NamedTextColor.GRAY,
            )
            .font(DIALOG_FONT)
    return DialogBody.item(head)
        .description(DialogBody.plainMessage(description, bodyWidth))
        .showTooltip(true)
        .showDecorations(false)
        .width(iconWidth.coerceIn(1, 256))
        .height(iconHeight)
        .build()
  }

  internal fun onDialogClick(event: PlayerCustomClickEvent) {
    val player = (event.commonConnection as? PlayerGameConnection)?.player ?: return
    val current = activeDialogRequests[player.uniqueId] ?: DialogRequest(Period.WEEK)
    DialogStatsCategory.byKey(event.identifier)?.let { category ->
      val target = activeDialogStatsTargets[player.uniqueId]
      if (target == null) openDialogStats(player, category = category)
      else openDialogStats(player, target.uuid, target.name, category)
      return
    }
    when (event.identifier) {
      dialogWeekKey -> openDialog(player, Period.WEEK)
      dialogMonthKey -> openDialog(player, Period.MONTH)
      dialogYearKey -> openDialog(player, Period.YEAR)
      dialogOtherFormatsKey -> openDialogOtherFormats(player)
      dialogOtherFormatsBackKey -> openDialog(player, current.period)
      dialogPreviewGraphKey -> openDialog(player, current)
      dialogRankingWeekKey -> openDialogRanking(player, RankingPeriod.WEEK)
      dialogRankingMonthKey -> openDialogRanking(player, RankingPeriod.MONTH)
      dialogRankingYearKey -> openDialogRanking(player, RankingPeriod.YEAR)
      dialogRankingAllKey -> openDialogRanking(player, RankingPeriod.ALL)
      dialogRankingKey -> openDialogRanking(player)
      dialogStatsKey -> openDialogStats(player)
      dialogStatsSettingsKey -> openDialogStatsSettings(player)
      dialogStatsSettingsBackKey -> {
        val target = activeDialogStatsTargets[player.uniqueId]
        val category = activeDialogStatsCategories[player.uniqueId] ?: DialogStatsCategory.OVERVIEW
        if (target == null) openDialogStats(player, category = category)
        else openDialogStats(player, target.uuid, target.name, category)
      }
      dialogStatsReloadKey -> {
        val target = activeDialogStatsTargets[player.uniqueId]
        val category = activeDialogStatsCategories[player.uniqueId] ?: DialogStatsCategory.OVERVIEW
        if (target == null) openDialogStats(player, category = category)
        else openDialogStats(player, target.uuid, target.name, category)
      }
      dialogStatsPeriodKey -> {
        val currentPeriod = activeDialogStatsPeriods[player.uniqueId] ?: RankingPeriod.ALL
        val nextPeriod =
            when (currentPeriod) {
              RankingPeriod.ALL -> RankingPeriod.WEEK
              RankingPeriod.WEEK -> RankingPeriod.MONTH
              RankingPeriod.MONTH -> RankingPeriod.ALL
              RankingPeriod.YEAR -> RankingPeriod.ALL
            }
        activeDialogStatsPeriods[player.uniqueId] = nextPeriod
        val target = activeDialogStatsTargets[player.uniqueId]
        val category = activeDialogStatsCategories[player.uniqueId] ?: DialogStatsCategory.OVERVIEW
        if (target == null) openDialogStats(player, category = category, period = nextPeriod)
        else openDialogStats(player, target.uuid, target.name, category, nextPeriod)
      }
      dialogStatsWorldFilterKey -> {
        dialogStatsIncludeLifeWorld[player.uniqueId] =
            !(dialogStatsIncludeLifeWorld[player.uniqueId] == true)
        openDialogStatsSettings(player)
      }
      dialogCloseKey -> {
        activeDialogRequests.remove(player.uniqueId)
        activeDialogRankingPeriods.remove(player.uniqueId)
        activeDialogStatsTargets.remove(player.uniqueId)
        activeDialogStatsCategories.remove(player.uniqueId)
        dialogStatsIncludeLifeWorld.remove(player.uniqueId)
        player.closeInventory()
      }
    }
  }

  internal fun onQuit(event: PlayerQuitEvent) {
    activeDialogRequests.remove(event.player.uniqueId)
    activeDialogRankingPeriods.remove(event.player.uniqueId)
    activeDialogStatsTargets.remove(event.player.uniqueId)
    activeDialogStatsCategories.remove(event.player.uniqueId)
    dialogStatsIncludeLifeWorld.remove(event.player.uniqueId)
  }

  internal data class DialogStatsTarget(
      val uuid: UUID,
      val name: String,
  )
}
