package io.oyasai.signshop

internal enum class MoneyResult {
  OK,
  FAILED,
  UNKNOWN,
}

internal enum class StockResult {
  OK,
  RESTORED,
  RESTORED_HALT,
  UNKNOWN,
}

internal enum class TradeResult {
  SUCCESS,
  FAILED,
  HALTED,
}

internal interface TradeJournal {
  fun begin(): Long

  fun finish(id: Long, status: String, detail: String, halt: String? = null)

  fun halt(id: Long, reason: String)
}

private data class Leg(val account: String, val deposit: Boolean) {
  fun reversed() = copy(deposit = !deposit)
}

private fun moneyLegs(kind: String, buyer: String, owner: String): List<Leg> =
    when (kind) {
      "Buy",
      "Device" -> listOf(Leg(buyer, false), Leg(owner, true))
      "Sell" -> listOf(Leg(owner, false), Leg(buyer, true))
      "iBuy" -> listOf(Leg(buyer, false))
      "iSell" -> listOf(Leg(buyer, true))
      else -> error("不明な店の種類")
    }

private fun TradeJournal.stop(
    id: Long,
    reason: String,
    compensationFailed: Boolean = false,
): TradeResult {
  halt(id, reason)
  if (compensationFailed) runCatching { finish(id, "compensation_failed", reason, reason) }
  return TradeResult.HALTED
}

private fun TradeJournal.finishCompensation(
    id: Long,
    moneyMoved: Boolean,
    detail: String,
    haltAfter: Boolean,
): TradeResult =
    try {
      finish(
          id,
          if (moneyMoved) "compensated" else "failed",
          detail,
          if (haltAfter) detail else null,
      )
      if (haltAfter) stop(id, detail) else TradeResult.FAILED
    } catch (_: Exception) {
      stop(id, "終状態の保存失敗")
    }

internal interface AsyncTradeFunds {
  fun withdraw(account: String, yen: Long, onResult: (MoneyResult) -> Unit)

  fun deposit(account: String, yen: Long, onResult: (MoneyResult) -> Unit)
}

/** Apply stock only after payment. Reverse confirmed transfers in LIFO order on a known failure. */
internal class AsyncTrade(
    private val journal: TradeJournal,
    private val funds: AsyncTradeFunds,
    private val stock: () -> StockResult,
) {
  fun execute(
      kind: String,
      buyer: String,
      owner: String,
      yen: Long,
      onComplete: (TradeResult) -> Unit,
  ) {
    val legs = moneyLegs(kind, buyer, owner)
    val id = journal.begin()

    fun stop(reason: String, compensationFailed: Boolean = false) {
      onComplete(journal.stop(id, reason, compensationFailed))
    }

    // Each successful callback confirms exactly the next leg. Only this prefix can be undone.
    fun compensate(confirmed: Int, detail: String, haltAfter: Boolean = false) {
      fun reverse(remaining: Int) {
        if (remaining == 0) {
          onComplete(journal.finishCompensation(id, confirmed > 0, detail, haltAfter))
          return
        }
        callFund(legs[remaining - 1].reversed(), yen) { result ->
          if (result == MoneyResult.OK) reverse(remaining - 1) else stop("取り消し失敗: $detail", true)
        }
      }
      reverse(confirmed)
    }

    fun runStock(confirmed: Int) {
      try {
        when (stock()) {
          StockResult.OK -> {
            try {
              journal.finish(id, "success", "取引完了")
              onComplete(TradeResult.SUCCESS)
            } catch (_: Exception) {
              stop("終状態の保存失敗")
            }
          }
          StockResult.RESTORED -> compensate(confirmed, "品物移動失敗・スロット復元済み")
          StockResult.RESTORED_HALT -> compensate(confirmed, "レバーの外部作用を要確認", true)
          StockResult.UNKNOWN -> stop("品物の復元結果不明")
        }
      } catch (e: Exception) {
        stop("取引例外: ${e.javaClass.simpleName}")
      }
    }

    fun runLeg(index: Int) {
      if (yen <= 0 || index >= legs.size) {
        runStock(index)
        return
      }
      callFund(legs[index], yen) { res ->
        when (res) {
          MoneyResult.OK -> runLeg(index + 1)
          MoneyResult.FAILED -> compensate(index, "入出金失敗")
          MoneyResult.UNKNOWN -> stop("入出金結果不明")
        }
      }
    }

    try {
      runLeg(0)
    } catch (e: Exception) {
      stop("取引例外: ${e.javaClass.simpleName}")
    }
  }

  private fun callFund(leg: Leg, yen: Long, onResult: (MoneyResult) -> Unit) {
    try {
      if (leg.deposit) funds.deposit(leg.account, yen, onResult)
      else funds.withdraw(leg.account, yen, onResult)
    } catch (_: Exception) {
      onResult(MoneyResult.UNKNOWN)
    }
  }
}
