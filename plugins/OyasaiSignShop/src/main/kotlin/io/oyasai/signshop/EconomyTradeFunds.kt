package io.oyasai.signshop

import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import java.util.UUID
import java.util.concurrent.TimeUnit
import org.bukkit.plugin.Plugin

/** The provider can be absent for a free shop. Only a confirmed save permits the next step. */
internal class EconomyTradeFunds(
    private val plugin: Plugin,
    private val economy: OyasaiEconomyApi?,
) : AsyncTradeFunds {
  override fun withdraw(account: String, yen: Long, onResult: (MoneyResult) -> Unit) =
      submit(account, yen, false, onResult)

  override fun deposit(account: String, yen: Long, onResult: (MoneyResult) -> Unit) =
      submit(account, yen, true, onResult)

  private fun submit(
      account: String,
      yen: Long,
      deposit: Boolean,
      onResult: (MoneyResult) -> Unit,
  ) {
    val response =
        try {
          val provider = checkNotNull(economy)
          val uuid = UUID.fromString(account)
          if (deposit) provider.deposit("yen", uuid, yen) else provider.withdraw("yen", uuid, yen)
        } catch (_: Exception) {
          onResult(MoneyResult.UNKNOWN)
          return
        }
    if (!response.accepted) {
      onResult(MoneyResult.FAILED)
      return
    }
    // A timeout must not complete the provider's future or trigger a speculative reversal.
    response.completion.copy().orTimeout(15L, TimeUnit.SECONDS).whenComplete { result, error ->
      val mapped =
          if (error != null || result == null) MoneyResult.UNKNOWN else moneyResult(result, yen)
      val deliver = Runnable { onResult(mapped) }
      if (plugin.server.isPrimaryThread || !plugin.isEnabled) deliver.run()
      else plugin.server.scheduler.runTask(plugin, deliver)
    }
  }
}

internal fun moneyResult(response: EconomyResult, yen: Long): MoneyResult =
    when (response) {
      is EconomyResult.Success ->
          if (kotlin.math.abs(response.delta) == yen) MoneyResult.OK else MoneyResult.UNKNOWN
      is EconomyResult.InsufficientFunds -> MoneyResult.FAILED
      is EconomyResult.Failed -> MoneyResult.UNKNOWN
    }
