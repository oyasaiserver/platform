package com.github.sahyuya.oyasaiMusic.gui

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.github.sahyuya.oyasaiMusic.audio.GridRecorder
import com.github.sahyuya.oyasaiMusic.audio.PluginSoundEffect
import com.github.sahyuya.oyasaiMusic.audio.RecordingReplacementTarget
import com.github.sahyuya.oyasaiMusic.audio.SongAudioFile
import com.github.sahyuya.oyasaiMusic.audio.getClipboardOrNotify
import com.github.sahyuya.oyasaiMusic.audio.replaceRecordingAudio
import com.github.sahyuya.oyasaiMusic.audio.rescaleTime
import com.github.sahyuya.oyasaiMusic.audio.submitCircuit
import com.github.sahyuya.oyasaiMusic.model.Song
import com.github.sahyuya.oyasaiMusic.model.SongStatus
import com.github.sahyuya.oyasaiMusic.util.MusicText
import com.sk89q.worldedit.bukkit.BukkitAdapter
import java.io.File
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent

/**
 * ⑦ 楽曲設定画面（作者・OP専用、UI/UX設計書 8章、参照画像7枚目）。 設定可能項目: 公開、題名、BPM、レコードの種類、レコード価格、参考URL、オリジナル審査提出、楽曲削除。
 *
 * 【スロット配置】 slot11: 現在のレコードのプレビュー（クリックで再生） slot12: 公開切替（トグル。ライム/グレー染料） slot14:
 * 参考URLを設定（本、Book-and-Quill入力） slot15:
 * オリジナル審査を提出（OPへ通知＋[com.github.sahyuya.oyasaiMusic.db.SongRepository.requestReview]で
 * 審査キューに登録され、OP専用「審査・履歴管理GUI」([AdminReviewScreen])に表示される） slot20: 題名（サイン、Anvil入力） slot21:
 * BPM（ロケット花火、Anvil数値入力） slot22: レコードの種類（クリックで循環） slot23: レコード価格（エメラルド、Anvil数値入力） slot24:
 * 録音方式を選んで音源を再読み込み／再録音 slot37: 戻る（矢、サヒュヤ氏指定の座標(1,4)＝コンテンツ領域左下） slot44: 楽曲削除（TNT、2回クリックで確定）
 *
 * 【公開とオリジナル審査の関係（サヒュヤ氏の指示により確定）】 「公開」は`songs.published`という審査ステータス(`status`)とは独立したカラムで管理する。
 * 通常公開と限定公開は別フラグで保持する。一覧・検索は作者とレコード所持権限で絞り込む。
 * `status`(下書き/仮OK/永続OK/却下)はOPによる「オリジナル審査」の結果として引き続き別管理し、
 * 収益化（視聴ポイント・レコード売上還元）の可否にのみ使用する（[Song.isMonetizationEligible]）。
 */
class SongSettingsScreen(
    private val plugin: OyasaiMusic,
    private val menuManager: MenuManager,
    viewer: Player,
    initialSong: Song,
) : BaseGridMenu(viewer, Component.text("楽曲設定")), SongUpdateAware {

  private val previewSlot = 11
  private val publishSlot = 12
  private val urlSlot = 14
  private val submitReviewSlot = 15
  private val titleSlot = 20
  private val bpmSlot = 21
  private val recordTypeSlot = 22
  private val priceSlot = 23
  private val reloadClipboardSlot = 24
  private val backSlot = 37
  private val deleteSlot = 44

  private var song: Song = initialSong
  private var pendingDeleteConfirm = false

  companion object {
    // vanilla音楽レコードの循環候補。存在しないバージョンでは自動的に読み飛ばす。
    private val RECORD_MATERIAL_CYCLE =
        listOf(
            "MUSIC_DISC_13",
            "MUSIC_DISC_CAT",
            "MUSIC_DISC_BLOCKS",
            "MUSIC_DISC_CHIRP",
            "MUSIC_DISC_FAR",
            "MUSIC_DISC_MALL",
            "MUSIC_DISC_MELLOHI",
            "MUSIC_DISC_STAL",
            "MUSIC_DISC_STRAD",
            "MUSIC_DISC_WARD",
            "MUSIC_DISC_11",
            "MUSIC_DISC_WAIT",
            "MUSIC_DISC_PIGSTEP",
            "MUSIC_DISC_OTHERSIDE",
            "MUSIC_DISC_5",
            "MUSIC_DISC_RELIC",
            "MUSIC_DISC_CREATOR",
            "MUSIC_DISC_CREATOR_MUSIC_BOX",
            "MUSIC_DISC_PRECIPICE",
            "MUSIC_DISC_TEARS",
            "MUSIC_DISC_LAVA_CHICKEN",
            "MUSIC_DISC_BOUNCE",
        )
  }

  init {
    render()
  }

  override fun refresh() = render()

  override fun onSongUpdated(updatedSong: Song) {
    if (song.id == updatedSong.id && song.recordIdentity == updatedSong.recordIdentity) {
      song = updatedSong
      render()
    }
  }

  private fun hasAccess(): Boolean =
      song.authorUuid == viewer.uniqueId || viewer.hasPermission("oyasaimusic.admin")

  private fun render() {
    val state = plugin.controllerStateService.stateFor(viewer.uniqueId)
    GuiChrome.render(
        inventory,
        null,
        state,
        sortLabel = "-",
        viewer = viewer,
        plugin = plugin,
        actionModeCategory = ActionModeCategory.SONG_SETTINGS,
    )

    if (!hasAccess()) {
      inventory.setItem(
          previewSlot,
          GuiItemBuilder(Material.BARRIER)
              .name(Component.text("編集権限がありません", NamedTextColor.RED))
              .build(),
      )
      inventory.setItem(backSlot, backButton())
      ContentGrid.fillBorderIfEmpty(inventory, Material.LIGHT_BLUE_STAINED_GLASS_PANE)
      return
    }

    inventory.setItem(previewSlot, previewItem())
    inventory.setItem(publishSlot, publishItem())
    inventory.setItem(
        13,
        if (song.limitedPublication)
            GuiItemBuilder(if (song.collectible) Material.SOUL_LANTERN else Material.LANTERN)
                .name(Component.text(if (song.collectible) "限定品" else "個人用", NamedTextColor.AQUA))
                .lore(Component.text("クリックで個人用／限定品を切替", NamedTextColor.GRAY))
                .build()
        else null,
    )
    inventory.setItem(
        urlSlot,
        GuiItemBuilder(Material.WRITTEN_BOOK)
            .name(Component.text("参考URLを設定", NamedTextColor.YELLOW))
            .lore(Component.text("現在: ${song.referenceUrl ?: "未設定"}", NamedTextColor.GRAY))
            .build(),
    )
    inventory.setItem(submitReviewSlot, submitReviewItem())
    inventory.setItem(
        titleSlot,
        GuiItemBuilder(Material.NAME_TAG)
            .name(Component.text("題名を変更", NamedTextColor.YELLOW))
            .lore(Component.text("現在: ", NamedTextColor.GRAY).append(songTitle(song)))
            .build(),
    )
    inventory.setItem(
        bpmSlot,
        GuiItemBuilder(Material.REPEATER)
            .name(Component.text("BPM(再生速度)を変更", NamedTextColor.YELLOW))
            .lore(
                Component.text("現在: ${song.bpm}", NamedTextColor.GRAY),
                Component.text("クリックで金床入力", NamedTextColor.GOLD),
            )
            .build(),
    )
    inventory.setItem(recordTypeSlot, recordTypeItem())
    inventory.setItem(
        priceSlot,
        GuiItemBuilder(Material.EMERALD)
            .name(Component.text("レコード価格を変更", NamedTextColor.YELLOW))
            .lore(
                Component.text(
                    if (song.price < 0) "現在: 非売品" else "現在: " + song.price + "円",
                    NamedTextColor.GRAY,
                ),
                Component.text("0以上で販売", NamedTextColor.GRAY),
                Component.text("-1で非売化", NamedTextColor.GRAY),
            )
            .build(),
    )
    val prefix = plugin.config.getString("bedrock.name-prefix", ".") ?: "."
    inventory.setItem(
        reloadClipboardSlot,
        GuiItemBuilder(Material.IRON_NAUTILUS_ARMOR)
            .name(Component.text("FAWEクリップボードを再読み込み", NamedTextColor.YELLOW))
            .lore(
                Component.text(
                    if (viewer.hasPermission("oyasaimusic.record")) "現在の音源ファイルを上書きします"
                    else "録音権限が必要です",
                    NamedTextColor.RED,
                ),
                *ActionLoreBuilder.build(
                        viewer,
                        prefix,
                        ActionModeCategory.SONG_SETTINGS,
                        "/rec we grid",
                        "/rec live",
                        "/rec we start",
                        "/rec we default",
                    )
                    .toTypedArray(),
            )
            .build(),
    )
    inventory.setItem(backSlot, backButton())
    inventory.setItem(deleteSlot, deleteItem())
    ContentGrid.fillBorderIfEmpty(inventory, Material.LIME_STAINED_GLASS_PANE)
  }

  private fun previewItem() =
      GuiItemBuilder(Material.matchMaterial(song.recordMaterial) ?: Material.MUSIC_DISC_13)
          .name(songTitle(song))
          .lore(
              Component.text("ステータス: ${statusLabel(song.status)}", NamedTextColor.GRAY),
              SongLoreComponents.statistics(song.likes, song.views),
          )
          .build()

  private fun submitReviewItem() =
      when {
        song.status == SongStatus.TEMP_OK && song.reviewRequestedAt != null ->
            GuiItemBuilder(Material.BARRIER)
                .name(Component.text("審査申請を取り消す", NamedTextColor.RED))
                .lore(Component.text("クリックでOP審査への申請を取り消します", NamedTextColor.GRAY))
                .build()
        !song.released ->
            GuiItemBuilder(Material.GRAY_DYE)
                .name(Component.text("オリジナル審査を提出", NamedTextColor.DARK_GRAY))
                .lore(Component.text("公開後に審査へ提出できます", NamedTextColor.GRAY))
                .build()
        else ->
            GuiItemBuilder(Material.PAPER)
                .name(Component.text("オリジナル審査を提出", NamedTextColor.LIGHT_PURPLE))
                .lore(
                    Component.text("クリックでOPへ審査依頼を通知します", NamedTextColor.GRAY),
                    Component.text("結果は「審査・履歴管理GUI」で確認できます", NamedTextColor.DARK_GRAY),
                )
                .build()
      }

  private fun recordTypeItem(): org.bukkit.inventory.ItemStack {
    val prefix = plugin.config.getString("bedrock.name-prefix", ".") ?: "."
    return GuiItemBuilder(Material.matchMaterial(song.recordMaterial) ?: Material.MUSIC_DISC_13)
        .name(Component.text("レコードの種類を変更", NamedTextColor.YELLOW))
        .lore(
            Component.text("現在: ${song.recordMaterial}", NamedTextColor.GRAY),
            *ActionLoreBuilder.build(
                    viewer,
                    prefix,
                    ActionModeCategory.SONG_SETTINGS,
                    "次の種類",
                    "-",
                    "前の種類",
                    "-",
                )
                .toTypedArray(),
        )
        .build()
  }

  private fun publishItem(): org.bukkit.inventory.ItemStack {
    val label =
        when {
          song.published -> "公開中"
          song.limitedPublication -> "限定公開中"
          else -> "非公開(下書き)"
        }
    val prefix = plugin.config.getString("bedrock.name-prefix", ".") ?: "."
    return GuiItemBuilder(
            if (song.limitedPublication) Material.CYAN_DYE
            else if (song.published) Material.LIME_DYE else Material.GRAY_DYE
        )
        .name(
            Component.text(label, if (song.released) NamedTextColor.GREEN else NamedTextColor.GRAY)
        )
        .lore(
            *ActionLoreBuilder.build(
                    viewer,
                    prefix,
                    ActionModeCategory.SONG_SETTINGS,
                    if (song.released) "下書きに戻す" else "公開",
                    "-",
                    if (song.released) "下書きに戻す" else "限定公開",
                    "-",
                )
                .toTypedArray()
        )
        .glint(song.released)
        .build()
  }

  private fun backButton() = GuiChrome.contentBackButton()

  private fun deleteItem(): org.bukkit.inventory.ItemStack {
    val builder = GuiItemBuilder(Material.TNT)
    return if (pendingDeleteConfirm) {
      builder
          .name(Component.text("本当に削除しますか？", NamedTextColor.RED))
          .lore(Component.text("もう一度クリックで削除確定", NamedTextColor.RED))
          .glint(true)
          .build()
    } else {
      builder
          .name(Component.text("楽曲を削除", NamedTextColor.RED))
          .lore(Component.text("クリックで削除確認へ", NamedTextColor.GRAY))
          .build()
    }
  }

  private fun statusLabel(status: SongStatus): String =
      when (status) {
        SongStatus.DRAFT -> "下書き"
        SongStatus.TEMP_OK -> "仮OK"
        SongStatus.PERMANENT_OK -> "永続OK"
        SongStatus.REJECTED -> "却下"
      }

  override fun onClick(event: InventoryClickEvent) {
    if (!hasAccess()) {
      if (event.rawSlot == backSlot) menuManager.openPrevious(viewer)
      return
    }
    val slot = event.rawSlot
    if (slot != deleteSlot) pendingDeleteConfirm = false
    if (
        NavTabRouter.handle(
            slot,
            null,
            ActionModeCategory.SONG_SETTINGS,
            plugin,
            menuManager,
            viewer,
        )
    )
        return
    if (plugin.playbackController.handleControllerClick(slot, viewer)) return

    when (slot) {
      previewSlot -> plugin.playbackController.play(viewer, song)
      backSlot -> menuManager.openPrevious(viewer)
      submitReviewSlot -> submitForReview()
      titleSlot -> editTitle()
      bpmSlot -> editBpm()
      recordTypeSlot ->
          when (resolveAction(event)) {
            ActionMode.PRIMARY -> cycleRecordType(1)
            ActionMode.TERTIARY -> cycleRecordType(-1)
            else -> GuiFeedback.invalid(viewer, "この操作は割り当てられていません")
          }
      priceSlot -> editPrice()
      reloadClipboardSlot ->
          if (!viewer.hasPermission("oyasaimusic.record")) {
            GuiFeedback.invalid(viewer, "録音権限がありません。")
          } else
              when (resolveAction(event)) {
                ActionMode.PRIMARY -> reloadFromClipboard(grid = true)
                ActionMode.SECONDARY -> startLiveReplacement()
                ActionMode.TERTIARY -> startCircuitReplacement()
                ActionMode.QUATERNARY -> reloadFromClipboard(grid = false)
              }
      urlSlot ->
          Bukkit.getScheduler()
              .runTask(
                  plugin,
                  Runnable {
                    if (viewer.isOnline && viewer.openInventory.topInventory === inventory)
                        editUrl()
                  },
              )
      publishSlot ->
          when (resolveAction(event)) {
            ActionMode.PRIMARY -> togglePublish(false)
            ActionMode.TERTIARY -> togglePublish(true)
            else -> {}
          }
      13 -> if (song.limitedPublication) toggleCollectible()
      deleteSlot -> handleDeleteClick()
    }
  }

  private fun resolveAction(event: InventoryClickEvent): ActionMode {
    val prefix = plugin.config.getString("bedrock.name-prefix", ".") ?: "."
    return resolveActionMode(viewer, event, ActionModeCategory.SONG_SETTINGS, prefix)
  }

  private fun editTitle() {
    AnvilTextInputSession.open(
        plugin,
        viewer,
        Component.text("題名を変更"),
        initialText = song.title,
        formattedName = true,
    ) { newTitle ->
      Bukkit.getScheduler()
          .runTaskAsynchronously(
              plugin,
              Runnable {
                if (
                    !plugin.songRepository.updateSettings(
                        id = requireNotNull(song.id),
                        expectedIdentity = song.recordIdentity,
                        title = newTitle,
                    )
                ) {
                  Bukkit.getScheduler()
                      .runTask(
                          plugin,
                          Runnable { viewer.sendMessage("§c楽曲が変更されました。画面を開き直してください。") },
                      )
                  return@Runnable
                }
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        Runnable {
                          applyUpdatedSong(
                              song.copy(title = newTitle),
                              "題名を変更しました: ${MusicText.legacy(newTitle)}",
                          )
                        },
                    )
              },
          )
    }
  }

  private fun editBpm() {
    val selected = song
    val target =
        RecordingReplacementTarget(
            requireNotNull(selected.id),
            selected.fileName,
            selected.recordIdentity,
        )
    AnvilTextInputSession.open(
        plugin,
        viewer,
        Component.text("BPMを変更"),
        initialText = selected.bpm.toString(),
    ) { text ->
      val bpm = text.toIntOrNull()
      if (bpm == null || bpm !in 1..60_000) {
        Bukkit.getScheduler()
            .runTask(
                plugin,
                Runnable {
                  viewer.sendMessage("§cBPMは1〜60000の整数で入力してください。")
                  menuManager.open(viewer, this, rememberAsPrevious = false)
                },
            )
        return@open
      }
      Bukkit.getScheduler()
          .runTaskAsynchronously(
              plugin,
              Runnable {
                val updated = runCatching {
                  val audio = SongAudioFile.read(File(plugin.audioDirectory, target.fileName))
                  val notes =
                      audio.notes.map {
                        it.copy(timeMs = rescaleTime(it.timeMs, selected.bpm, bpm))
                      }
                  plugin.replaceRecordingAudio(target, notes, bpm)
                }
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        Runnable {
                          val latest = updated.getOrNull()
                          if (latest == null) {
                            viewer.sendMessage("§cBPMを変更できませんでした。画面を開き直してください。")
                          } else {
                            applyUpdatedSong(latest, "BPMを変更しました: $bpm")
                          }
                        },
                    )
              },
          )
    }
  }

  private fun editPrice() {
    AnvilTextInputSession.open(
        plugin,
        viewer,
        Component.text("レコード価格を変更"),
        initialText = song.price.toString(),
    ) { text ->
      val price = text.toIntOrNull()
      if (price == null || price < -1) {
        Bukkit.getScheduler()
            .runTask(
                plugin,
                Runnable {
                  viewer.sendMessage("§c価格は-1以上の整数で入力してください。")
                  menuManager.open(viewer, this, rememberAsPrevious = false)
                },
            )
        return@open
      }
      Bukkit.getScheduler()
          .runTaskAsynchronously(
              plugin,
              Runnable {
                if (
                    !plugin.songRepository.updateSettings(
                        id = requireNotNull(song.id),
                        expectedIdentity = song.recordIdentity,
                        price = price,
                    )
                ) {
                  Bukkit.getScheduler()
                      .runTask(
                          plugin,
                          Runnable { viewer.sendMessage("§c楽曲が変更されました。画面を開き直してください。") },
                      )
                  return@Runnable
                }
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        Runnable {
                          applyUpdatedSong(song.copy(price = price), "価格を変更しました: $price 円")
                        },
                    )
              },
          )
    }
  }

  private fun editUrl() {
    BookQuillUrlInput.open(plugin, viewer) { url ->
      Bukkit.getScheduler()
          .runTaskAsynchronously(
              plugin,
              Runnable {
                if (
                    !plugin.songRepository.updateSettings(
                        id = requireNotNull(song.id),
                        expectedIdentity = song.recordIdentity,
                        referenceUrl = url,
                    )
                ) {
                  Bukkit.getScheduler()
                      .runTask(
                          plugin,
                          Runnable { viewer.sendMessage("§c楽曲が変更されました。画面を開き直してください。") },
                      )
                  return@Runnable
                }
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        Runnable {
                          applyUpdatedSong(song.copy(referenceUrl = url), "参考URLを設定しました。")
                        },
                    )
              },
          )
    }
  }

  /** 現在のFAWEクリップボードを、既存曲の音源ファイルへ安全に上書きする。 */
  private fun reloadFromClipboard(grid: Boolean) {
    val clipboard = getClipboardOrNotify(viewer) ?: return
    val selected = song
    val target = replacementTarget()

    fun analysisFailed(error: Throwable) {
      plugin.logger.warning("楽曲ID ${target.songId} のクリップボード再読み込みに失敗しました: ${error.message}")
      viewer.sendMessage("§cクリップボードの解析中にエラーが発生しました。")
    }

    fun report(result: Result<Song>, count: Int) {
      result.fold(
          onSuccess = { viewer.sendMessage("§aFAWEクリップボードから${count}音を再読み込みしました。") },
          onFailure = { error ->
            plugin.logger.warning("楽曲ID ${target.songId} の音源上書きに失敗しました: ${error.message}")
            viewer.sendMessage("§c音源ファイルの上書きに失敗しました。")
          },
      )
    }

    if (!grid) {
      val pending = menuManager.trackRecording(selected)
      plugin.submitCircuit(
          player = viewer,
          clipboard = clipboard,
          target = target,
          authorized = ::hasAccess,
          targetCurrent = { target.matches(pending.current) },
          onError = ::analysisFailed,
          save = { ticket, notes -> plugin.replaceRecordingAudio(target, notes, ticket = ticket) },
          onCommitted = { updated ->
            target.committedUpdate(selected, pending.current, updated)?.let(plugin::applySongUpdate)
          },
          onSaved = ::report,
      )
      return
    }
    plugin.recordingSessionManager.circuitJobs.cancelReplacement(viewer.uniqueId, target)
    val notes =
        try {
          GridRecorder.record(
              clipboard = clipboard,
              bpm = selected.bpm,
              timeAxisFacing = GridRecorder.horizontalFacingFromYaw(viewer.location.yaw),
              world = viewer.world,
          )
        } catch (error: Exception) {
          analysisFailed(error)
          return
        }
    if (notes.isEmpty()) {
      viewer.sendMessage("§c録音対象のノートブロックが見つかりませんでした。")
      return
    }
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val result = runCatching { plugin.replaceRecordingAudio(target, notes) }
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        result.onSuccess(plugin::applySongUpdate)
                        report(result, notes.size)
                      },
                  )
            },
        )
  }

  /** `/rec live` 相当: 実際に鳴らしたノートを、停止時にこの楽曲へ上書きする。 */
  private fun startLiveReplacement() {
    if (plugin.recordingSessionManager.isRecording(viewer.uniqueId)) {
      GuiFeedback.invalid(viewer, "既に録音中です。先に /rec stop で終了してください")
      return
    }
    plugin.recordingSessionManager.startDynamic(viewer.uniqueId, replacementTarget())
    viewer.sendMessage("§a生演奏録音を開始しました。§7終了時にこの楽曲の音源を更新します。終了は /rec stop")
  }

  /** `/rec we start` 相当: コピー元の現地回路を実演奏で録音して、この楽曲へ上書きする。 */
  private fun startCircuitReplacement() {
    if (plugin.recordingSessionManager.isRecording(viewer.uniqueId)) {
      GuiFeedback.invalid(viewer, "既に録音中です。先に /rec stop で終了してください")
      return
    }
    val clipboard = getClipboardOrNotify(viewer) ?: return
    val region = clipboard.region
    val copiedWorld = runCatching { BukkitAdapter.adapt(region.world) }.getOrNull()
    if (copiedWorld != null && copiedWorld.uid != viewer.world.uid) {
      GuiFeedback.invalid(viewer, "コピー元のワールド（${copiedWorld.name}）へ移動してから実行してください")
      return
    }
    val quantizationMs =
        plugin.recordingSessionManager.preferredCircuitQuantization(viewer.uniqueId) ?: 100
    plugin.recordingSessionManager.startLiveCircuit(
        playerUuid = viewer.uniqueId,
        worldUuid = viewer.world.uid,
        minimum = region.minimumPoint,
        maximum = region.maximumPoint,
        quantizationMs = quantizationMs,
        replacement = replacementTarget(),
    )
    viewer.sendMessage(
        "§a現地回路録音を開始しました。§eコピー元の回路を起動してください。" +
            "§7現在${quantizationMs / 100.0}RStick。起動前なら /rec we start <RStick> で変更できます。終了は /rec stop"
    )
  }

  private fun replacementTarget(): RecordingReplacementTarget =
      RecordingReplacementTarget(requireNotNull(song.id), song.fileName, song.recordIdentity)

  private fun cycleRecordType(direction: Int) {
    val validMaterials = RECORD_MATERIAL_CYCLE.filter { Material.matchMaterial(it) != null }
    if (validMaterials.isEmpty()) return
    val currentIndex = validMaterials.indexOf(song.recordMaterial)
    val next =
        when {
          currentIndex < 0 && direction < 0 -> validMaterials.last()
          currentIndex < 0 -> validMaterials.first()
          else ->
              validMaterials[(currentIndex + direction + validMaterials.size) % validMaterials.size]
        }
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              if (
                  !plugin.songRepository.updateSettings(
                      id = requireNotNull(song.id),
                      expectedIdentity = song.recordIdentity,
                      recordMaterial = next,
                  )
              ) {
                Bukkit.getScheduler()
                    .runTask(plugin, Runnable { viewer.sendMessage("§c楽曲が変更されました。画面を開き直してください。") })
                return@Runnable
              }
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable { applyUpdatedSong(song.copy(recordMaterial = next), null) },
                  )
            },
        )
  }

  /** 新曲公開時は通知権限を持つプレイヤーへチャット通知を行い、クリックで即座に その曲の詳細GUIを開いて再生できる。通知対象と効果音の対象は同じ権限で統一する。 */
  private var changingPublication = false

  private fun togglePublish(limited: Boolean) {
    if (changingPublication) return
    val selectedSong = song
    changingPublication = true
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val result = runCatching {
                plugin.songRepository.togglePublication(
                    requireNotNull(selectedSong.id),
                    limited,
                    selectedSong.recordIdentity,
                )
              }
              if (!plugin.isEnabled) return@Runnable
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        changingPublication = false
                        result
                            .onSuccess { (updated, notify) ->
                              applyUpdatedSong(
                                  updated,
                                  when {
                                    updated.published -> "公開しました。"
                                    updated.limitedPublication -> "限定公開しました。"
                                    else -> "下書きに戻しました。"
                                  },
                              )
                              Bukkit.getOnlinePlayers().forEach {
                                SongAccess.upgrade(plugin, it, listOf(updated))
                              }
                              if (notify) broadcastNewSong()
                            }
                            .onFailure { viewer.sendMessage("§c公開状態を保存できませんでした。") }
                      },
                  )
            },
        )
  }

  private fun toggleCollectible() {
    if (changingPublication) return
    val selectedSong = song
    changingPublication = true
    val value = !song.collectible
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val result = runCatching {
                check(
                    plugin.songRepository.updateSettings(
                        requireNotNull(song.id),
                        song.recordIdentity,
                        collectible = value,
                    )
                ) {
                  "楽曲が変更されました。"
                }
                requireNotNull(plugin.songRepository.findById(requireNotNull(song.id)))
              }
              if (!plugin.isEnabled) return@Runnable
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        changingPublication = false
                        result
                            .onSuccess { updated ->
                              applyUpdatedSong(
                                  updated,
                                  if (updated.collectible) "限定品に変更しました。" else "個人用に変更しました。",
                              )
                              Bukkit.getOnlinePlayers().forEach {
                                SongAccess.upgrade(plugin, it, listOf(updated))
                              }
                            }
                            .onFailure { viewer.sendMessage("§c限定公開モードを保存できませんでした。") }
                      },
                  )
            },
        )
  }

  private fun broadcastNewSong() {
    val authorName = viewer.name
    val message =
        Component.text("♪ 新曲公開: ", NamedTextColor.LIGHT_PURPLE)
            .append(
                Component.text("「", NamedTextColor.AQUA)
                    .append(MusicText.display(song.title, NamedTextColor.AQUA))
                    .append(Component.text("」"))
            )
            .append(Component.text(" by $authorName ", NamedTextColor.GRAY))
            .append(
                Component.text("[クリックで再生]", NamedTextColor.GREEN)
                    .clickEvent(
                        net.kyori.adventure.text.event.ClickEvent.runCommand("/mm open ${song.id}")
                    ),
            )
            .append(Component.text("  /mm open ${song.id}", NamedTextColor.GRAY))
    val recipients = Bukkit.getOnlinePlayers().filter { it.hasPermission("oyasaimusic.notify") }
    recipients.forEach { it.sendMessage(message) }
    plugin.soundEffectService.play(PluginSoundEffect.NEW_SONG, recipients)
  }

  private fun submitForReview() {
    val songId = song.id ?: return
    val identity = song.recordIdentity
    val cancelling = song.status == SongStatus.TEMP_OK && song.reviewRequestedAt != null
    if (!song.released && !cancelling) {
      GuiFeedback.invalid(viewer, "公開後にオリジナル審査へ提出できます")
      return
    }
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val changed =
                  if (cancelling) plugin.songRepository.cancelReviewRequest(songId, identity)
                  else plugin.songRepository.requestReview(songId, identity)
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        if (!changed) {
                          GuiFeedback.invalid(viewer, "審査申請の状態が変更されているため、画面を更新してください")
                          render()
                          return@Runnable
                        }
                        if (cancelling) {
                          applyUpdatedSong(
                              song.copy(status = SongStatus.DRAFT, reviewRequestedAt = null),
                              "OP審査への申請を取り消しました。",
                          )
                        } else {
                          viewer.sendMessage("§aOPへ審査依頼を送信しました: ${MusicText.legacy(song.title)}")
                          val notice =
                              "§d[OyasaiMusic] §f${viewer.name} が「${MusicText.legacy(song.title, 'f')}」の審査を依頼しました。(楽曲ID: $songId)"
                          Bukkit.getOnlinePlayers()
                              .filter { it.hasPermission("oyasaimusic.admin") }
                              .forEach { it.sendMessage(notice) }
                          applyUpdatedSong(
                              song.copy(
                                  status = SongStatus.TEMP_OK,
                                  reviewRequestedAt = System.currentTimeMillis() / 1000,
                              ),
                              null,
                          )
                        }
                      },
                  )
            },
        )
  }

  private fun handleDeleteClick() {
    if (!pendingDeleteConfirm) {
      pendingDeleteConfirm = true
      render()
      return
    }
    val songId = requireNotNull(song.id)
    val recordIdentity = song.recordIdentity
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val deleted = runCatching {
                plugin.songRepository.deleteMatching(songId, recordIdentity)
              }
              val fileName = deleted.getOrNull()
              if (fileName != null) runCatching { File(plugin.audioDirectory, fileName).delete() }
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        if (fileName == null) {
                          pendingDeleteConfirm = false
                          viewer.sendMessage(
                              "§c" +
                                  (deleted
                                      .exceptionOrNull()
                                      ?.takeIf { it is IllegalStateException }
                                      ?.message ?: "楽曲を削除できませんでした。画面を開き直してください。")
                          )
                          render()
                          return@Runnable
                        }
                        plugin.rankingCacheService.hideSong(recordIdentity)
                        plugin.playbackPreparation.invalidate()
                        plugin.menuManager.refreshForSongUpdate(song, deleted = true)
                        viewer.sendMessage("§a楽曲を削除しました: ${MusicText.legacy(song.title)}")
                        menuManager.openPrevious(viewer)
                      },
                  )
            },
        )
  }

  /** DB保存済みの更新を、編集画面・他プレイヤーのGUI・再生中ボスバーへ即時配信する。 */
  private fun applyUpdatedSong(updatedSong: Song, message: String?) {
    song = updatedSong
    if (message != null) viewer.sendMessage("§a$message")
    plugin.applySongUpdate(updatedSong)
    // 金床入力では元のインベントリが閉じるため、保存完了後にこの設定画面を再表示する。
    menuManager.open(viewer, this, rememberAsPrevious = false)
  }
}
