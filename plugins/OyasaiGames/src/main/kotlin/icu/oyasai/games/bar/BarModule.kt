package icu.oyasai.games.bar

import icu.oyasai.games.OyasaiGamesPlugin
import icu.oyasai.games.bar.command.BarCommand
import icu.oyasai.games.bar.config.BarSettings
import icu.oyasai.games.bar.effect.DrunkEffectTask
import icu.oyasai.games.bar.effect.MobDrunkEffect
import icu.oyasai.games.bar.gui.BarMenuGui
import icu.oyasai.games.bar.item.DrinkItems
import icu.oyasai.games.bar.listener.DrinkListener
import icu.oyasai.games.bar.listener.DrunkChatListener
import icu.oyasai.games.bar.listener.DrunkMovementListener
import icu.oyasai.games.bar.listener.MoneyPickupListener
import icu.oyasai.games.bar.listener.SplashDrinkListener
import icu.oyasai.games.bar.service.BarEconomy
import icu.oyasai.games.bar.service.BlackoutService
import icu.oyasai.games.bar.service.DrunkManager
import icu.oyasai.games.bar.service.GlowService
import icu.oyasai.games.bar.service.LevelChangeEffects
import icu.oyasai.games.bar.service.ParticipationService
import java.util.logging.Level
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener

/** マジカルドリンク（お酒）の部品を組み立てて、リスナー・コマンド・定期タスクを登録する */
class BarModule(private val plugin: OyasaiGamesPlugin) {

  /** 停止時に行う後片付け。始めたものの直後に登録するので、起動が途中で失敗しても漏れない */
  private val cleanups = ArrayDeque<() -> Unit>()

  fun enable() {
    val settings =
        BarSettings.load(plugin.config.getConfigurationSection("games.bar") ?: YamlConfiguration())
    val items = DrinkItems(plugin)
    val economy = BarEconomy(plugin, settings, items)
    val glow = GlowService()
    val blackout = BlackoutService(settings, economy, glow)
    val manager = DrunkManager(settings, glow, LevelChangeEffects(glow, blackout))
    cleanups += manager::cleanup
    val participation = ParticipationService(manager, settings.defaultParticipation)
    val menu = BarMenuGui(economy, items, participation)

    val drinks = DrinkListener(plugin, manager, items, participation)
    cleanups += drinks::cleanup
    val mobs = MobDrunkEffect(plugin)
    cleanups += mobs::cleanup

    register(participation)
    register(drinks)
    register(menu)
    register(DrunkMovementListener(manager, settings))
    register(DrunkChatListener(manager))
    register(MoneyPickupListener(economy, manager))
    register(SplashDrinkListener(manager, items, mobs, settings, participation))

    registerCommand(BarCommand(manager, economy, menu, participation))
    startEffects(DrunkEffectTask(manager, settings, blackout))
    startMetabolism(manager, settings.decayIntervalSeconds)
  }

  /** このモジュールが登録・開始したものだけを、始めたのと逆の順で止める（ほかのゲームには触れない） */
  fun disable() {
    while (cleanups.isNotEmpty()) {
      // 1つが失敗しても、残りの後片付けは続ける
      runCatching(cleanups.removeLast()).onFailure {
        plugin.logger.log(Level.SEVERE, "マジカルドリンクの後片付けに失敗しました。", it)
      }
    }
  }

  private fun register(listener: Listener) {
    plugin.server.pluginManager.registerEvents(listener, plugin)
    cleanups += { HandlerList.unregisterAll(listener) }
  }

  private fun registerCommand(executor: BarCommand) {
    val command = plugin.getCommand("bar")
    if (command == null) {
      plugin.logger.warning("bar command is missing from plugin.yml")
      return
    }
    command.setExecutor(executor)
    command.tabCompleter = executor
  }

  /** パーティクルや画面の演出（2 ticks = 0.1秒ごと） */
  private fun startEffects(task: DrunkEffectTask) {
    task.runTaskTimer(plugin, 10L, 2L)
    cleanups += {
      task.cancel()
      task.hideAllStatusBars()
    }
  }

  /** 時間がたつと酔いがさめる処理 */
  private fun startMetabolism(manager: DrunkManager, intervalSeconds: Long) {
    val ticks = (intervalSeconds * 20L).coerceAtLeast(20L)
    val task =
        plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { manager.tickMetabolism() },
            ticks,
            ticks,
        )
    cleanups += { task.cancel() }
  }
}
