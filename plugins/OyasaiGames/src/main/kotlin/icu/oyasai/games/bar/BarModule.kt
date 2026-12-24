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
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.scheduler.BukkitTask

/** マジカルドリンク（お酒）の部品を組み立てて、リスナー・コマンド・定期タスクを登録する */
class BarModule(private val plugin: OyasaiGamesPlugin) {

  private var drunkManager: DrunkManager? = null
  private var drinkListener: DrinkListener? = null
  private var mobDrunkEffect: MobDrunkEffect? = null
  private var effectTask: DrunkEffectTask? = null
  private var metabolismTask: BukkitTask? = null
  private val listeners = mutableListOf<Listener>()

  fun enable() {
    val settings =
        BarSettings.load(plugin.config.getConfigurationSection("games.bar") ?: YamlConfiguration())
    val items = DrinkItems(plugin)
    val economy = BarEconomy(plugin, settings, items)
    val glow = GlowService()
    val blackout = BlackoutService(settings, economy, glow)
    val manager = DrunkManager(settings, glow, LevelChangeEffects(glow, blackout))
    val participation = ParticipationService(plugin, manager, settings.defaultParticipation)
    val menu = BarMenuGui(economy, items, participation)
    val drinks = DrinkListener(plugin, manager, items, participation)
    val mobs = MobDrunkEffect(plugin)
    drunkManager = manager
    drinkListener = drinks
    mobDrunkEffect = mobs

    listeners +=
        listOf(
            drinks,
            menu,
            DrunkMovementListener(manager, settings),
            DrunkChatListener(manager),
            MoneyPickupListener(economy, manager),
            SplashDrinkListener(manager, items, mobs, settings, participation),
        )
    listeners.forEach { plugin.server.pluginManager.registerEvents(it, plugin) }

    val barCommand = BarCommand(manager, economy, menu, participation)
    val command = plugin.getCommand("bar")
    if (command != null) {
      command.setExecutor(barCommand)
      command.tabCompleter = barCommand
    } else {
      plugin.logger.warning("bar command is missing from plugin.yml")
    }

    // パーティクル & ビジュアル演出タスク（2 ticks = 0.1秒ごと）
    effectTask =
        DrunkEffectTask(manager, settings, blackout).also { it.runTaskTimer(plugin, 10L, 2L) }

    // 体内魔力・マナ自然浄化タスク
    val intervalTicks = (settings.decayIntervalSeconds * 20L).coerceAtLeast(20L)
    metabolismTask =
        plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { manager.tickMetabolism() },
            intervalTicks,
            intervalTicks,
        )
  }

  /** このモジュールが登録・開始したものだけを止める（ほかのゲームには触れない） */
  fun disable() {
    effectTask?.let {
      it.cancel()
      it.hideAllStatusBars()
    }
    metabolismTask?.cancel()
    listeners.forEach { HandlerList.unregisterAll(it) }
    listeners.clear()
    drinkListener?.cleanup()
    mobDrunkEffect?.cleanup()
    drunkManager?.cleanup()

    effectTask = null
    metabolismTask = null
    drinkListener = null
    mobDrunkEffect = null
    drunkManager = null
  }
}
