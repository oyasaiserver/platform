package icu.oyasai.utilities.economy

import io.oyasai.economy.api.OyasaiEconomyApi
import java.util.UUID
import org.bukkit.Bukkit

/** OyasaiEconomy が有効なときだけアクセスする任意依存の API 連携。 */
internal object OptionalEconomy {
  fun isAvailable(): Boolean = provider() != null

  fun balance(currency: String, uuid: UUID): Long? = provider()?.balance(currency, uuid)

  fun withdraw(currency: String, uuid: UUID, amount: Long): Boolean =
      provider()?.withdraw(currency, uuid, amount)?.accepted == true

  fun deposit(currency: String, uuid: UUID, amount: Long): Boolean =
      provider()?.deposit(currency, uuid, amount)?.accepted == true

  private fun provider(): OyasaiEconomyApi? =
      Bukkit.getServicesManager().getRegistration(OyasaiEconomyApi::class.java)?.provider
}
