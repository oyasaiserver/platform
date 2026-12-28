package io.oyasai.directstate.whisk

import io.oyasai.directstate.edit.ToolItems
import io.oyasai.directstate.settings.PlayerSettingsStore
import io.oyasai.directstate.whisk.input.WhiskCommandHandler
import io.oyasai.directstate.whisk.input.WhiskFeedback
import io.oyasai.directstate.whisk.input.WhiskInteractListener
import io.oyasai.directstate.whisk.input.WhiskPacketHandler
import io.oyasai.directstate.whisk.input.WhiskToolMenu
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

// Whisk の窓口（セッション・リスナー・パケット・コマンドをまとめる）
internal class WhiskManager(
    plugin: JavaPlugin,
    val config: WhiskConfig,
    private val playerSettings: PlayerSettingsStore,
    private val tools: ToolItems,
    private val backend: WhiskWorldEditBackend,
) {
  private val sessions = ConcurrentHashMap<UUID, WhiskSession>()

  val packetHandler = WhiskPacketHandler(plugin, tools, this)
  val listener = WhiskInteractListener(config, tools, packetHandler, this)
  val toolMenu =
      WhiskToolMenu(
          settings = { playerSettings.get(it.uniqueId) },
          onSelectTool = ::selectTool,
          onToggleQuickTool = ::toggleQuickTool,
      )
  private val commandHandler = WhiskCommandHandler(this, config, playerSettings, tools)

  fun session(player: Player): WhiskSession =
      sessions.computeIfAbsent(player.uniqueId) { WhiskSession(config, backend, playerSettings) }

  fun sessionIfPresent(player: Player): WhiskSession? = sessions[player.uniqueId]

  fun removeSession(player: Player) {
    packetHandler.removePlayer(player.uniqueId)
    sessions.remove(player.uniqueId)?.clearAll(player, false)
  }

  fun clear() {
    packetHandler.clearAll()
    val server = Bukkit.getServer()
    for ((playerId, session) in sessions) {
      server.getPlayer(playerId)?.let { session.clearAll(it, false) }
    }
    sessions.clear()
  }

  fun giveWand(player: Player) {
    if (player.inventory.firstEmpty() == -1) {
      WhiskFeedback.sendChatError(player, "インベントリに空きを作ってください。")
      return
    }
    val toolMode = playerSettings.get(player.uniqueId).whiskToolType
    player.inventory.addItem(tools.createWhiskWand(toolMode))
    session(player).onWandEquipped(player)
  }

  fun openToolMenu(player: Player) {
    toolMenu.open(player)
  }

  fun selectTool(player: Player, tool: WhiskToolType) {
    session(player).setTool(player, tool)
    val heldItem = player.inventory.itemInMainHand
    if (tools.isWhiskTool(heldItem)) {
      tools.updateWhiskWandName(heldItem, tool)
    }
  }

  fun toggleQuickTool(player: Player, tool: WhiskToolType) {
    playerSettings.update(player.uniqueId) { settings ->
      settings.whiskQuickTools =
          if (tool in settings.whiskQuickTools) {
            settings.whiskQuickTools - tool
          } else {
            settings.whiskQuickTools + tool
          }
      settings.playerName = player.name
    }
  }

  fun onSettingsChanged(player: Player) {
    val toolMode = playerSettings.get(player.uniqueId).whiskToolType
    val heldItem = player.inventory.itemInMainHand
    if (tools.isWhiskTool(heldItem)) {
      tools.updateWhiskWandName(heldItem, toolMode)
    }
    session(player).onSettingsUpdated(player)
  }

  fun handleCommand(player: Player, args: List<String>) {
    commandHandler.handleCommand(player, args)
  }

  fun tabComplete(args: List<String>): List<String> = commandHandler.tabComplete(args)
}
