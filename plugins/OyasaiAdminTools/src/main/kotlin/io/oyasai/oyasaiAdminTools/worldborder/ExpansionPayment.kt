package io.oyasai.oyasaiAdminTools.worldborder

import io.oyasai.economy.api.OyasaiEconomyApi
import io.oyasai.economy.api.TrackedWithdrawals
import io.oyasai.economy.api.WithdrawalStatus
import org.bukkit.Bukkit

/** An absent/old soft dependency cannot prove that no debit occurred. */
internal fun verifyPayment(order: BorderExpansion): Payment? =
    try {
      val provider =
          Bukkit.getServicesManager().load(OyasaiEconomyApi::class.java) as? TrackedWithdrawals
      when (provider?.withdrawalStatus("token", order.payer, order.points, order.id)) {
        WithdrawalStatus.COMMITTED -> Payment.PAID
        WithdrawalStatus.ABSENT -> Payment.REJECTED
        WithdrawalStatus.UNKNOWN,
        null -> null
      }
    } catch (_: LinkageError) {
      null
    } catch (_: Exception) {
      null
    }
