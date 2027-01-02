package com.github.sahyuya.oyasaiMenu.manager

import com.github.sahyuya.oyasaiMenu.OyasaiMenu
import io.oyasai.economy.api.OyasaiEconomyApi
import org.bukkit.Bukkit
import org.bukkit.entity.Player

object TokenCurrencyManager {
  private val manager
    get() = Bukkit.getServicesManager().load(OyasaiEconomyApi::class.java)

  fun init(plugin: OyasaiMenu) {
    if (!isAvailable) plugin.logger.warning("OyasaiEconomy が見つかりません。")
  }

  val isAvailable
    get() = manager != null

  fun getTokens(player: Player): Long = manager?.balance("token", player.uniqueId) ?: 0L

  fun format(amount: Long): String = String.format("%,d", amount)
}
