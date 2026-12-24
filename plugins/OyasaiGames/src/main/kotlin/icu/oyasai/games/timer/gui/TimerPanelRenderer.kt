package icu.oyasai.games.timer.gui

import icu.oyasai.games.timer.TimerManager
import icu.oyasai.games.timer.group.TimerGroupManager
import icu.oyasai.games.timer.util.Messages
import icu.oyasai.games.timer.util.TimeText
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory

/** コントロールパネルの見た目を作る。押したときの処理は [TimerGui] が担当する。 */
class TimerPanelRenderer(private val groupManager: TimerGroupManager) {
  /** パネルを、開いている人のグループの最新の状態で描き直す。 */
  fun render(inv: Inventory, player: Player) {
    val timer = groupManager.groupFor(player.uniqueId)
    inv.clear()

    val filler = TimerGuiItems.createItem(Material.GRAY_STAINED_GLASS_PANE, "<gray> </gray>")
    for (slot in 0 until TimerSlots.SIZE) {
      inv.setItem(slot, filler)
    }

    renderTimeButtons(inv, timer)
    renderControlButtons(inv, timer)
    renderSettingButtons(inv, player, timer)
    renderBottomRow(inv, timer)
  }

  /** 2行目: 時間設定ボタン・クリア・ポモドーロ */
  private fun renderTimeButtons(inv: Inventory, timer: TimerManager) {
    val setupText = TimeText.japanese(timer.setupSeconds)
    for (button in TimeButtons.all) {
      inv.setItem(
          button.slot,
          TimerGuiItems.createItem(
              button.material,
              "<${button.color}><bold>+${button.label}</bold></${button.color}>",
              TimerGuiItems.createTimeAdjustLore(
                  setupText,
                  "+${button.label}",
                  "${button.amountText}追加",
                  "-${button.label}",
                  "${button.amountText}減算",
              ),
          ),
      )
    }

    inv.setItem(
        TimerSlots.CLEAR,
        TimerGuiItems.createItem(
            Material.STRUCTURE_VOID,
            "<red><bold>✖ クリア</bold></red>",
            listOf(
                "<gray>セット時間を <yellow>0秒</yellow> にリセットします</gray>",
                "<gray>動いている最中は、足し引きした時間を取り消します</gray>",
                TimerGuiItems.DIVIDER,
                "<yellow>クリックでクリア</yellow>",
            ),
        ),
    )

    inv.setItem(
        TimerSlots.POMODORO,
        TimerGuiItems.createItem(
            Material.APPLE,
            "<red><bold>🍅 ポモドーロタイマー</bold></red>",
            listOf(
                TimerGuiItems.DIVIDER,
                "<yellow>・ 作業: 25分</yellow>",
                "<yellow>・ 短い休憩: 5分</yellow>",
                "<gray>上記を <gold>4セット</gold> 繰り返した後、</gray>",
                "<aqua>・ 長い休憩: 20〜30分</aqua>",
                TimerGuiItems.DIVIDER,
                "<green><bold>クリックでポモドーロを準備</bold></green>",
                "<gray>スタートを押すと始まります。</gray>",
            ),
        ),
    )
  }

  /** 3行目: 一時停止/再開・終了・リセット */
  private fun renderControlButtons(inv: Inventory, timer: TimerManager) {
    val pauseResume =
        when {
          timer.isPaused ->
              TimerGuiItems.createItem(
                  Material.DIAMOND_BLOCK,
                  "<aqua><bold>▶ 再開 (Resume)</bold></aqua>",
                  listOf("<gray>一時停止中のタイマーを再開します</gray>"),
              )
          timer.isRunning ->
              TimerGuiItems.createItem(
                  Material.GOLD_BLOCK,
                  "<yellow><bold>⏸ 一時停止 (Pause)</bold></yellow>",
                  listOf("<gray>稼働中のタイマーを一時停止します</gray>"),
              )
          else ->
              TimerGuiItems.createItem(
                  Material.IRON_BLOCK,
                  "<gray>⏸ 一時停止 (停止中)</gray>",
                  listOf("<gray>現在タイマーは稼働していません</gray>"),
              )
        }
    inv.setItem(TimerSlots.PAUSE_RESUME, pauseResume)

    inv.setItem(
        TimerSlots.STOP,
        TimerGuiItems.createItem(
            Material.REDSTONE_BLOCK,
            "<red><bold>⏹ 終了 (Stop)</bold></red>",
            listOf("<gray>タイマーを終了します</gray>"),
        ),
    )
    inv.setItem(
        TimerSlots.RESET,
        TimerGuiItems.createItem(
            Material.LEVER,
            "<yellow><bold>🔄 リセット (Reset)</bold></yellow>",
            listOf("<gray>現在のタイマーを初期値で再スタートします</gray>"),
        ),
    )
  }

  /** 5行目: 設置型タイマー・目盛りの向き・点滅・グループ・抜ける・全体表示 */
  private fun renderSettingButtons(inv: Inventory, player: Player, timer: TimerManager) {
    inv.setItem(
        TimerSlots.WORLD_TIMER,
        TimerGuiItems.createDisplayModeItem(timer.displayManager.mode),
    )

    val direction = timer.barDirection
    inv.setItem(
        TimerSlots.BAR_DIRECTION,
        TimerGuiItems.createItem(
            Material.COMPASS,
            "<gold><bold>目盛りの減る向き</bold></gold>",
            listOf(
                "<gray>目盛りゲージの減る向き</gray>",
                "<gray>現在: <gold><bold>${direction.displayName}</bold></gold></gray>",
                TimerGuiItems.DIVIDER,
                "<gray>・ 右から減る: 目盛りが右から左へ減る</gray>",
                "<gray>・ 左から減る: 目盛りが左から右へ減る</gray>",
                TimerGuiItems.DIVIDER,
                "<yellow>クリックで <aqua>${direction.toggle().displayName}</aqua> に連動切り替え</yellow>",
            ),
        ),
    )

    val blinkOn = timer.blinkEnabled
    inv.setItem(
        TimerSlots.BLINK_EFFECT,
        TimerGuiItems.createLightItem(
            level = if (blinkOn) 15 else 0,
            name = "<light_purple><bold>赤ゾーン点滅演出</bold></light_purple>",
            lore =
                listOf(
                    "<gray>赤ゾーン（残り25%以下）突入時の点滅演出</gray>",
                    "<gray>現在: ${if (blinkOn) "<green>有効 (ON / 明るさ15)</green>" else "<red>無効 (OFF / 明るさ0)</red>"}</gray>",
                    TimerGuiItems.DIVIDER,
                    "<yellow>クリックで切り替え</yellow>",
                ),
        ),
    )

    inv.setItem(TimerSlots.NAME, TimerGuiItems.createNameItem(timer.name))
    inv.setItem(TimerSlots.GROUP, TimerGuiItems.createGroupItem(player, memberNames(timer)))
    inv.setItem(TimerSlots.LEAVE, TimerGuiItems.createLeaveItem(timer.members().size > 1))
    inv.setItem(
        TimerSlots.GLOBAL,
        TimerGuiItems.createGlobalItem(
            isGlobal = groupManager.isGlobal(timer),
            isHidden = groupManager.isGlobalHidden(player.uniqueId),
        ),
    )
  }

  /** 6行目: 閉じる・ステータス・スタート */
  private fun renderBottomRow(inv: Inventory, timer: TimerManager) {
    inv.setItem(
        TimerSlots.CLOSE,
        TimerGuiItems.createItem(Material.BARRIER, "<red><bold>閉じる</bold></red>"),
    )
    inv.setItem(
        TimerSlots.STATUS,
        TimerGuiItems.createItem(
            Material.BOOK,
            "<gold><bold>現在のタイマーステータス</bold></gold>",
            statusLore(timer),
        ),
    )
    inv.setItem(
        TimerSlots.START,
        TimerGuiItems.createItem(
            Material.REDSTONE_TORCH,
            "<green><bold>▶ スタート (Start)</bold></green>",
            startLore(timer),
        ),
    )
  }

  private fun startLore(timer: TimerManager): List<String> =
      if (timer.setupSeconds > 0L) {
        listOf(
            "<gray>セット時間: <yellow><bold>${TimeText.japanese(timer.setupSeconds)}</bold></yellow></gray>",
            TimerGuiItems.DIVIDER,
            "<green><bold>クリックでタイマーを開始！</bold></green>",
        )
      } else {
        listOf(
            "<gray>セット時間: <yellow>未設定 (0秒)</yellow></gray>",
            TimerGuiItems.DIVIDER,
            "<red>上のボタン（1時間/10分/1分/1秒）で</red>",
            "<red>時間を合算セットしてください</red>",
        )
      }

  private fun statusLore(timer: TimerManager): List<String> {
    val lore = mutableListOf<String>()
    val status =
        when {
          timer.isPaused -> "<yellow>一時停止中</yellow>"
          timer.isRunning -> "<green>稼働中</green>"
          else -> "<gray>停止中</gray>"
        }
    lore.add("<gray>状態: $status</gray>")
    timer.name?.let { lore.add("<gray>名前: <yellow>${Messages.escape(it)}</yellow></gray>") }

    timer.pomodoroSession?.let { pomodoro ->
      lore.add(
          "<gray>ポモドーロ: <red>${pomodoro.currentPhase.label}</red>" +
              " (${pomodoro.currentCycle}/${pomodoro.totalCycles}セット)</gray>"
      )
    }

    if (timer.isRunning) {
      val remaining = TimeText.clock(timer.remainingSeconds)
      val total = TimeText.clock(timer.totalSeconds)
      lore.add("<gray>残り時間: <gold>$remaining</gold> / <gray>$total</gray></gray>")
      lore.add("<gray>現在のゾーン: <yellow>${timer.currentZone.displayName}</yellow></gray>")
    }

    lore.add("<gray>目盛りの方向: <gold>${timer.barDirection.displayName}</gold></gray>")
    lore.add(
        "<gray>現在のセット時間: <yellow><bold>${TimeText.japanese(timer.setupSeconds)}</bold></yellow></gray>"
    )
    lore.add(
        "<gray>赤ゾーン点滅: ${if (timer.blinkEnabled) "<green>有効</green>" else "<red>無効</red>"}</gray>"
    )

    val memberCount = timer.members().size
    val group =
        if (memberCount > 1) "<green><bold>${memberCount}人で共有中</bold></green>"
        else "<aqua><bold>自分専用</bold></aqua>"
    lore.add("<gray>グループ: $group</gray>")
    return lore
  }

  /** メンバーの (名前, オンラインか) の一覧。オンラインの人を先に並べる。 */
  private fun memberNames(timer: TimerManager): List<Pair<String, Boolean>> =
      timer
          .members()
          .map { uuid ->
            val online = Bukkit.getPlayer(uuid)
            val name = online?.name ?: Bukkit.getOfflinePlayer(uuid).name ?: "不明なプレイヤー"
            name to (online != null)
          }
          .sortedByDescending { it.second }
}
