package io.oyasai.directstate.whisk.input

import io.oyasai.directstate.whisk.WhiskPreviewMode
import io.oyasai.directstate.whisk.WhiskToolType
import io.oyasai.directstate.whisk.tool.ScaleAnchor
import java.time.Duration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.title.Title
import org.bukkit.Axis
import org.bukkit.entity.Player

// サブタイトル（短いイベント通知）とチャット（履歴が必要な情報）の統一窓口
internal object WhiskFeedback {
  private val NOTICE_TIMES =
      Title.Times.times(
          Duration.ofMillis(50),
          Duration.ofMillis(1000),
          Duration.ofMillis(250),
      )

  private val CHAT_PREFIX = Component.text("[DS Whisk] ", NamedTextColor.AQUA)

  // --- サブタイトル：イベント通知（メインタイトルは空・コンパクト） ---

  fun notifyModeChange(player: Player, tool: WhiskToolType) {
    showNotice(player, Component.text(tool.displayName, WhiskActionBar.modeColor(tool)))
  }

  fun notifyQuickToolsEmpty(player: Player) {
    showNotice(player, Component.text("クイック未登録 (Shift+Fで設定)", NamedTextColor.YELLOW))
  }

  fun notifyPreviewMode(player: Player, mode: WhiskPreviewMode) {
    val component =
        Component.text("表示: ", NamedTextColor.GRAY)
            .append(Component.text(mode.displayName, NamedTextColor.AQUA))
    showNotice(player, component)
  }

  fun notifyRotate(player: Player) {
    showNotice(player, Component.text("回転", NamedTextColor.AQUA))
  }

  fun notifyFlip(player: Player, axis: Axis) {
    showNotice(player, Component.text("${axis.name}軸反転", NamedTextColor.AQUA))
  }

  fun notifySnap(player: Player) {
    showNotice(player, Component.text("スナップ", NamedTextColor.AQUA))
  }

  fun notifyScaleMode(player: Player, axisMode: Boolean) {
    val label = if (axisMode) "軸別スケール" else "均等スケール"
    showNotice(player, Component.text(label, NamedTextColor.LIGHT_PURPLE))
  }

  fun notifyScaleAnchor(player: Player, anchor: ScaleAnchor) {
    showNotice(player, Component.text("基準: ${anchor.displayName}", NamedTextColor.LIGHT_PURPLE))
  }

  fun notifyExtrude(player: Player, isExpand: Boolean, count: Int) {
    val label = if (isExpand) "押し出し" else "削り取り"
    val color = if (isExpand) NamedTextColor.BLUE else NamedTextColor.GOLD
    showNotice(player, Component.text("$label (${count}個)", color))
  }

  fun notifyConfirmed(player: Player) {
    showNotice(player, Component.text("確定", NamedTextColor.GREEN))
  }

  fun notifyPreviewEnded(player: Player) {
    showNotice(player, Component.text("プレビュー終了", NamedTextColor.GRAY))
  }

  fun notifyBound(player: Player) {
    showNotice(player, Component.text("バインド", NamedTextColor.AQUA))
  }

  fun notifyUnbound(player: Player) {
    showNotice(player, Component.text("バインド解除", NamedTextColor.GRAY))
  }

  fun notifySelectionCleared(player: Player) {
    showNotice(player, Component.text("選択解除", NamedTextColor.GRAY))
  }

  fun notifyError(player: Player, message: String) {
    showNotice(player, Component.text(message, NamedTextColor.RED))
  }

  fun clearSubtitle(player: Player) {
    player.clearTitle()
  }

  // --- チャット：履歴を残したい情報（設定変更・重要エラー） ---

  fun sendChatInfo(player: Player, message: String) {
    player.sendMessage(CHAT_PREFIX.append(Component.text(message, NamedTextColor.WHITE)))
  }

  fun sendChatInfo(player: Player, body: Component) {
    player.sendMessage(CHAT_PREFIX.append(body))
  }

  fun sendChatError(player: Player, message: String) {
    player.sendMessage(CHAT_PREFIX.append(Component.text(message, NamedTextColor.RED)))
  }

  fun sendChatUsage(player: Player, usage: String) {
    player.sendMessage(
        CHAT_PREFIX.append(Component.text("使い方: ", NamedTextColor.GRAY))
            .append(Component.text(usage, NamedTextColor.YELLOW)),
    )
  }

  private fun showNotice(player: Player, subtitle: Component) {
    player.showTitle(Title.title(Component.empty(), subtitle, NOTICE_TIMES))
  }
}
