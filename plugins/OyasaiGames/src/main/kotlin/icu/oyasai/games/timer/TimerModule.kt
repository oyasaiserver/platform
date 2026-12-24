package icu.oyasai.games.timer

import icu.oyasai.games.OyasaiGamesPlugin
import icu.oyasai.games.timer.command.TimerCommand
import icu.oyasai.games.timer.config.TimerConfig
import icu.oyasai.games.timer.display.WorldTimerDisplay
import icu.oyasai.games.timer.group.TimerGroupManager
import icu.oyasai.games.timer.gui.TimerGui
import icu.oyasai.games.timer.listener.TimerListener
import icu.oyasai.games.timer.storage.TimerStorage
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.MemoryConfiguration
import org.bukkit.event.HandlerList

/** おやさいタイマー（グループで共有できるビジュアルバータイマー）の起動と停止。 */
class TimerModule(private val plugin: OyasaiGamesPlugin) {
  private var timerConfig: TimerConfig? = null
  private var groupManager: TimerGroupManager? = null
  private var storage: TimerStorage? = null
  private var listener: TimerListener? = null

  fun enable() {
    val config = TimerConfig(section())
    val groups = TimerGroupManager(plugin, config)
    val gui = TimerGui(groups)
    timerConfig = config
    groupManager = groups

    // 前回のサーバークラッシュや予期せぬシャットダウン時に残った孤立TextDisplayを一掃
    WorldTimerDisplay.removeOrphans(plugin)

    // グループの復元と、変更のたびの保存
    val timerStorage = TimerStorage(plugin, groups, config)
    timerStorage.load()
    groups.onChanged = { timerStorage.save() }
    storage = timerStorage

    val command = plugin.getCommand("timer")
    if (command != null) {
      val executor = TimerCommand(groups, gui)
      command.setExecutor(executor)
      command.tabCompleter = executor
    } else {
      plugin.logger.warning("timer command is missing from plugin.yml")
    }

    val timerListener = TimerListener(plugin, groups, gui)
    plugin.server.pluginManager.registerEvents(timerListener, plugin)
    listener = timerListener

    plugin.logger.info("おやさいタイマー (TimerModule) を有効化しました。")
  }

  /** `/games reload` 用。動いているタイマーは止めずに、設定だけ読み直す。 */
  fun reload() {
    timerConfig?.reload(section())
  }

  fun disable() {
    listener?.let { HandlerList.unregisterAll(it) }
    listener = null
    storage?.save()
    storage = null
    groupManager?.shutdown()
    groupManager = null
    timerConfig = null
  }

  private fun section(): ConfigurationSection =
      plugin.config.getConfigurationSection("timer") ?: MemoryConfiguration()
}
