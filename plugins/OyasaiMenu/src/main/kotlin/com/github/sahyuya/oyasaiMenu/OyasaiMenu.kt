package com.github.sahyuya.oyasaiMenu

import com.github.sahyuya.oyasaiMenu.command.*
import com.github.sahyuya.oyasaiMenu.engine.*
import com.github.sahyuya.oyasaiMenu.item.MenuItem
import com.github.sahyuya.oyasaiMenu.loader.*
import com.github.sahyuya.oyasaiMenu.manager.*
import java.util.concurrent.Executors
import org.bukkit.command.CommandExecutor
import org.bukkit.command.TabCompleter
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.java.JavaPlugin

class OyasaiMenu : JavaPlugin(), Listener {
  lateinit var menuLoader: MenuLoader
  lateinit var shopLoader: ShopLoader
  lateinit var pointShopLoader: PointShopLoader
  lateinit var popupMenuLoader: PopupMenuLoader

  lateinit var announcementManager: AnnouncementManager
  lateinit var sellWhitelistManager: SellWhitelistManager

  lateinit var menuEngine: MenuEngine
  lateinit var actionEngine: ActionEngine
  lateinit var popupMenuEngine: PopupMenuEngine
  lateinit var shopEngine: ShopEngine
  lateinit var sellEngine: SellEngine
  lateinit var pointShopEngine: PointShopEngine
  lateinit var adminEngine: AdminEngine

  private val tradeWriter = Executors.newSingleThreadExecutor()
  internal lateinit var trades: ShopTrades

  override fun onEnable() {
    trades =
        ShopTrades(
            TradeJournal(dataFolder.toPath().resolve("pending-trades"), tradeWriter),
            { EconomyManager.economy },
            { ticks, action ->
              if (isEnabled)
                  server.scheduler.runTaskLater(this, Runnable { if (isEnabled) action() }, ticks)
            },
            { id, text ->
              server.getPlayer(id)?.sendMessage(com.github.sahyuya.oyasaiMenu.util.GuiUtil.c(text))
            },
            logger,
        )
    saveDefaultConfig()

    try {
      val item = MenuItem(this)
      item.enable()
    } catch (e: Exception) {
      logger.severe("Menu item failed to start: ${e.message}")
    }

    menuLoader = MenuLoader(this)
    shopLoader = ShopLoader(this)
    pointShopLoader = PointShopLoader(this)
    popupMenuLoader = PopupMenuLoader(this)

    announcementManager = AnnouncementManager(this)
    sellWhitelistManager = SellWhitelistManager(this)

    menuEngine = MenuEngine(this)
    actionEngine = ActionEngine(this)
    popupMenuEngine = PopupMenuEngine(this)
    shopEngine = ShopEngine(this)
    sellEngine = SellEngine(this)
    pointShopEngine = PointShopEngine(this)
    adminEngine = AdminEngine(this)

    menuLoader.loadAll()
    shopLoader.loadAll()
    pointShopLoader.loadAll()
    popupMenuLoader.loadAll()
    announcementManager.loadAll()
    sellWhitelistManager.loadAll()
    EconomyManager.init(this)
    TokenCurrencyManager.init(this)
    CooldownManager.init(this)

    // 公開コマンド
    registerCommand("menu", MenuCommand(this))
    registerCommand("shop", ShopCommand(this))
    registerCommand("pointshop", PointShopCommand(this))
    registerCommand("sell", SellCommand(this))
    // OP用コマンド
    registerCommand("adminmenu", AdminMenuCommand(this))
    registerCommand("menuedit", MenuEditCommand(this))
    registerCommand("oyasaimenu", OyasaiMenuCommand(this))

    listOf(
            menuEngine,
            popupMenuEngine,
            shopEngine,
            sellEngine,
            pointShopEngine,
            adminEngine,
            this,
        )
        .forEach { server.pluginManager.registerEvents(it, this) }

    logger.info(
        "OyasaiMenu 起動完了 | メニュー:${menuLoader.getMenuCount()} " +
            "ショップ:${shopLoader.getAllCategories().size} " +
            "Pショップ:${pointShopLoader.getAllCategories().size} " +
            "Popup:loaded"
    )
  }

  private fun <T> registerCommand(name: String, handler: T)
      where T : CommandExecutor, T : TabCompleter {
    getCommand(name)?.apply {
      setExecutor(handler)
      tabCompleter = handler
    }
  }

  @EventHandler
  fun onPlayerJoin(event: PlayerJoinEvent) {
    trades.joined(event.player.uniqueId)
  }

  override fun onDisable() {
    tradeWriter.shutdown()
    logger.info("OyasaiMenu を無効化しました。")
  }

  @EventHandler
  fun onPlayerQuit(event: PlayerQuitEvent) {
    CooldownManager.remove(event.player.uniqueId)
  }

  fun reload() {
    reloadConfig()
    menuEngine.clearCache()
    menuLoader.loadAll()
    shopLoader.reload()
    pointShopLoader.reload()
    popupMenuLoader.reload()
    announcementManager.reload()
    sellWhitelistManager.reload()
    EconomyManager.init(this)
    TokenCurrencyManager.init(this)
    CooldownManager.reload(this)
    logger.info("OyasaiMenu をリロードしました。")
  }
}
