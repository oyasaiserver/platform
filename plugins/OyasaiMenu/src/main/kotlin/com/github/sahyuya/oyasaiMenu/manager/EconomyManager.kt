package com.github.sahyuya.oyasaiMenu.manager

import com.github.sahyuya.oyasaiMenu.OyasaiMenu
import io.oyasai.economy.api.OyasaiEconomyApi
import org.bukkit.Bukkit
import org.bukkit.entity.Player

object EconomyManager {
  internal val economy
    get() = Bukkit.getServicesManager().load(OyasaiEconomyApi::class.java)

  fun init(plugin: OyasaiMenu) {
    if (!isAvailable) plugin.logger.warning("OyasaiEconomy が見つかりません。")
  }

  val isAvailable
    get() = economy != null

  fun getBalance(player: Player): Long = economy?.balance("yen", player.uniqueId) ?: 0L

  fun format(amount: Long): String = economy?.format("yen", amount) ?: String.format("¥%,d", amount)
}
