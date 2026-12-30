@file:Suppress("UnstableApiUsage")

package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.Tools
import com.github.srain3.sociallikes.Tools.color
import com.github.srain3.sociallikes.datas.SLDatabase
import com.github.srain3.sociallikes.stats.SLDataStatsService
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
import java.util.UUID
import java.util.logging.Level
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.Style
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerQuitEvent

internal object SLDataDialogs {
  private const val DIALOG_BODY_WIDTH = 520
  private const val DIALOG_BUTTON_WIDTH = 130
  private const val DIALOG_ACTION_COLUMNS = 2

  private val latestRequests = java.util.concurrent.ConcurrentHashMap<UUID, Any>()
  private val activeDialogStatsTargets = mutableMapOf<UUID, DialogStatsTarget>()
  private val activeDialogStatsCategories = mutableMapOf<UUID, DialogStatsCategory>()
  private val dialogStatsIncludeLifeWorld = mutableMapOf<UUID, Boolean>()

  private val dialogStatsReloadKey = Key.key("sociallikes3", "sldata_stats2_reload")
  private val dialogStatsPeriodKey = Key.key("sociallikes3", "sldata_stats2_period")
  private val activeDialogStatsPeriods =
      java.util.concurrent.ConcurrentHashMap<UUID, RankingPeriod>()
  private val dialogStatsWorldFilterKey = Key.key("sociallikes3", "sldata_stats2_world_filter")
  private val dialogStatsSettingsKey = Key.key("sociallikes3", "sldata_stats2_settings")
  private val dialogStatsSettingsBackKey = Key.key("sociallikes3", "sldata_stats2_settings_back")

  private val dialogStatsHomeKey = Key.key("sociallikes3", "sldata_stats2_home")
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

  /** `/sldata` の4画面を開く。集計は別スレッドで行い、続けて押されたときは最後の1回だけ表示する。 */
  internal fun open(
      player: Player,
      view: SLDataView,
      target: DialogStatsTarget = DialogStatsTarget(player.uniqueId, player.name),
  ) {
    val request = Any()
    latestRequests[player.uniqueId] = request
    activeDialogStatsTargets[player.uniqueId] = target
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            Tools.plugin,
            Runnable {
              val dialog =
                  try {
                    buildScreen(player.uniqueId, view, target)
                  } catch (e: Exception) {
                    Tools.plugin.logger.log(Level.SEVERE, "[SLData] 画面を作れませんでした: $view", e)
                    null
                  }
              Bukkit.getScheduler()
                  .runTask(
                      Tools.plugin,
                      Runnable {
                        if (!player.isOnline || !latestRequests.remove(player.uniqueId, request))
                            return@Runnable
                        if (dialog != null) player.showDialog(dialog)
                        else player.sendMessage(Tools.socialLikesLOGO + " &c統計を表示できませんでした。".color())
                      },
                  )
            },
        )
  }

  private fun buildScreen(viewer: UUID, view: SLDataView, target: DialogStatsTarget): Dialog {
    val body =
        when (view.tab) {
          SLDataTab.TREND ->
              SLDataScreens.trend(
                  SLDataStatsService.loadSeries(
                      when (view.period) {
                        RankingPeriod.WEEK -> Period.WEEK
                        RankingPeriod.YEAR -> Period.YEAR
                        RankingPeriod.MONTH,
                        RankingPeriod.ALL -> Period.MONTH
                      },
                      SLDataScreens.CHART_BUCKETS,
                  )
              )
          SLDataTab.RANKING -> rankingScreen(viewer, view.period)
          SLDataTab.YOU -> SLDataScreens.you(getOrLoadExtendedStats(target.uuid, false))
          SLDataTab.RHYTHM -> SLDataScreens.rhythm(getOrLoadExtendedStats(target.uuid, false))
        }
    val title =
        when (view.tab) {
          SLDataTab.TREND,
          SLDataTab.RANKING -> "みんなのいいね"
          SLDataTab.YOU,
          SLDataTab.RHYTHM -> "${target.name} のいいね"
        }
    return Dialog.create { builder ->
      builder
          .empty()
          .base(
              DialogBase.builder(Component.text(title).font(DIALOG_FONT))
                  .canCloseWithEscape(true)
                  .pause(false)
                  .afterAction(DialogBase.DialogAfterAction.CLOSE)
                  .body(listOf(DialogBody.plainMessage(body, PIXEL_ROW_WIDTH + 10)))
                  .build()
          )
          .type(
              DialogType.notice(
                  ActionButton.builder(Component.text("閉じる").font(DIALOG_FONT)).width(120).build()
              )
          )
    }
  }

  private fun rankingScreen(viewer: UUID, period: RankingPeriod): Component {
    val ranking = SLDataStatsService.loadOwnerLikeRanking(period, Int.MAX_VALUE)
    val shown =
        ranking.leaders
            .withIndex()
            .filter {
              it.index < SLDataScreens.RANKING_ROWS || it.value.ownerUuid == viewer.toString()
            }
            .let { rows ->
              // 見ている人が圏外なら、最後の1行をその人の順位にする。
              if (rows.size > SLDataScreens.RANKING_ROWS)
                  rows.take(SLDataScreens.RANKING_ROWS - 1) + rows.last()
              else rows
            }
    val names = SLDatabase.loadPlayerNamesBlocking(shown.map { it.value.ownerUuid })
    return SLDataScreens.ranking(
        period,
        ranking.total,
        shown.map { (index, row) ->
          SLDataScreens.RankingEntry(
              index + 1,
              UUID.fromString(row.ownerUuid),
              names[row.ownerUuid] ?: row.ownerUuid.take(8),
              row.currentCount,
          )
        },
        viewer,
    )
  }

  private fun dialogTextPalette(player: Player): DialogTextPalette = DialogTextPalette.DEFAULT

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
                          dialogButton("‹ もどる", "「あなた」の画面へ戻る", dialogStatsHomeKey),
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

  private fun dialogButton(label: String, tooltip: String, key: Key): ActionButton =
      ActionButton.builder(Component.text(label))
          .tooltip(Component.text(tooltip))
          .width(DIALOG_BUTTON_WIDTH)
          .action(DialogAction.customClick(key, null))
          .build()

  internal fun onDialogClick(event: PlayerCustomClickEvent) {
    val player = (event.commonConnection as? PlayerGameConnection)?.player ?: return
    val shownTarget =
        activeDialogStatsTargets[player.uniqueId] ?: DialogStatsTarget(player.uniqueId, player.name)
    SLDataView.byKey(event.identifier)?.let { view ->
      open(player, view, shownTarget)
      return
    }
    DialogStatsCategory.byKey(event.identifier)?.let { category ->
      val target = activeDialogStatsTargets[player.uniqueId]
      if (target == null) openDialogStats(player, category = category)
      else openDialogStats(player, target.uuid, target.name, category)
      return
    }
    when (event.identifier) {
      slDataDetailsKey -> openDialogStats(player, shownTarget.uuid, shownTarget.name)
      dialogStatsHomeKey -> open(player, SLDataView(SLDataTab.YOU, RankingPeriod.ALL), shownTarget)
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
        activeDialogStatsTargets.remove(player.uniqueId)
        activeDialogStatsCategories.remove(player.uniqueId)
        dialogStatsIncludeLifeWorld.remove(player.uniqueId)
        player.closeInventory()
      }
    }
  }

  internal fun onQuit(event: PlayerQuitEvent) {
    latestRequests.remove(event.player.uniqueId)
    activeDialogStatsTargets.remove(event.player.uniqueId)
    activeDialogStatsCategories.remove(event.player.uniqueId)
    dialogStatsIncludeLifeWorld.remove(event.player.uniqueId)
  }

  internal data class DialogStatsTarget(
      val uuid: UUID,
      val name: String,
  )
}
