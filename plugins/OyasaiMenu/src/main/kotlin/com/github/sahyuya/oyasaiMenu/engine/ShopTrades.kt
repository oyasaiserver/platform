package com.github.sahyuya.oyasaiMenu.engine

import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import java.nio.file.FileAlreadyExistsException
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.*

internal enum class Currency(val id: String, val label: String) {
  POINTS("token", "ポイント"),
  YEN("yen", "残高"),
}

/** A failed first command can be compensated. A partial or uncertain delivery cannot. */
internal enum class Delivery {
  DONE,
  NONE,
  PARTIAL,
  UNKNOWN,
}

/** Only a request that never reached the ledger or was refused is safe to compensate. */
internal sealed interface Settlement {
  data class Saved(val balance: Long) : Settlement

  enum class NotApplied : Settlement {
    NOT_SUBMITTED,
    REJECTED,
  }

  data class Uncertain(val reason: String) : Settlement
}

/** Entry, inventory operations and all continuations run on the server thread. */
internal class ShopTrades(
    private val journal: TradeJournal,
    private val economy: () -> OyasaiEconomyApi?,
    private val later: (Long, () -> Unit) -> Unit,
    private val message: (UUID, String) -> Unit,
    private val log: Logger,
) {
  private val busy = mutableSetOf<UUID>()
  private val returns = mutableMapOf<UUID, Continuation<Unit>>()

  fun joined(player: UUID) {
    returns.remove(player)?.resume(Unit)
  }

  fun purchase(
      player: UUID,
      product: String,
      currency: Currency,
      price: Long,
      check: () -> String?,
      deliver: suspend Trade.() -> Delivery,
      success: (Long) -> Unit,
      refresh: () -> Unit = {},
  ) {
    require(price >= 0)
    start(player, "BUY $product", currency, price, refresh) {
      check()?.let {
        return@start finish("CANCELLED", it)
      }
      val saved =
          if (price == 0L) balance() ?: 0L
          else
              when (val debit = change(-price)) {
                is Settlement.Saved -> debit.balance
                is Settlement.NotApplied ->
                    return@start finish("DEBIT_FAILED", "&c${currency.label}不足、または引き落としに失敗しました。")
                is Settlement.Uncertain ->
                    return@start hold("DEBIT_${debit.reason}", "引き落とし結果を確認できません。")
              }
      record("DELIVER balance=$saved")
      val reason = check()
      val result = if (reason == null) deliver() else Delivery.NONE
      when (result) {
        Delivery.DONE -> {
          finish("DELIVERED balance=$saved")
          success(saved)
        }
        Delivery.PARTIAL -> hold("PARTIAL", "商品の一部を実行できませんでした。返金は行っていません。")
        Delivery.UNKNOWN -> hold("DELIVERY_UNKNOWN", "付与結果を確認できません。")
        Delivery.NONE -> {
          val cause = reason ?: "&c商品を実行できませんでした。"
          if (price == 0L) return@start finish("NOT_DELIVERED", cause)
          record("REFUND balance=$saved")
          when (val refund = change(price)) {
            is Settlement.Saved -> finish("REFUNDED balance=${refund.balance}", "$cause 返金しました。")
            is Settlement.NotApplied -> hold("REFUND_FAILED", "商品を付与できず、返金にも失敗しました。")
            is Settlement.Uncertain -> hold("REFUND_${refund.reason}", "返金結果を確認できません。")
          }
        }
      }
    }
  }

  fun sale(
      player: UUID,
      items: String,
      amount: Long,
      snapshot: () -> String,
      reserve: () -> Boolean,
      restore: () -> Boolean,
      success: (Long) -> Unit,
      refresh: () -> Unit = {},
  ) {
    require(amount > 0)
    start(player, "SELL $items", Currency.YEN, amount, refresh) {
      saveItems(snapshot())
      if (!reserve()) return@start finish("CANCELLED", "&c売却を取り消しました。持ち物と画面を確認してください。")
      when (val deposit = change(amount)) {
        is Settlement.Saved -> {
          finish("SOLD balance=${deposit.balance}")
          success(deposit.balance)
        }
        is Settlement.Uncertain -> hold("DEPOSIT_${deposit.reason}", "入金結果を確認できません。売却品の返却は保留中です。")
        is Settlement.NotApplied -> {
          record("DEPOSIT_FAILED RETURN_ITEMS")
          if (!restore()) {
            suspendCoroutine { returns[player] = it }
            if (!restore()) return@start hold("RETURN_PENDING", "売却品を返却できませんでした。")
          }
          finish("RETURNED", "&c入金処理に失敗しました。売却品を返却しました。")
        }
      }
    }
  }

  private fun start(
      player: UUID,
      product: String,
      currency: Currency,
      amount: Long,
      refresh: () -> Unit,
      action: suspend Trade.() -> Unit,
  ) {
    if (!busy.add(player)) {
      message(player, "&e取引の処理中です。結果をお待ちください。")
      return
    }
    val trade = Trade(player, currency)
    val run: suspend () -> Unit = {
      try {
        trade.record(
            "$product ${currency.id} amount=$amount before=${trade.balance() ?: "unknown"}",
            begin = true,
        )
        trade.action()
      } catch (e: FileAlreadyExistsException) {
        message(player, "&c未解決の取引があります。再実行せず運営へ連絡してください。")
      } catch (e: Exception) {
        log.log(Level.SEVERE, "shop ${trade.id} $player $product", e)
        if (!trade.resolved) {
          message(player, "&c取引結果を確認できません。再実行せず運営へ連絡してください。取引ID: ${trade.id}")
        }
      } finally {
        busy.remove(player)
        if (trade.resolved) refresh()
      }
    }
    run.startCoroutine(
        Continuation(EmptyCoroutineContext) { result ->
          result.exceptionOrNull()?.let { log.log(Level.SEVERE, "shop ${trade.id} $player", it) }
        }
    )
  }

  inner class Trade(val player: UUID, private val currency: Currency) {
    val id = UUID.randomUUID()
    var resolved = false
      private set

    fun balance() = economy()?.balance(currency.id, player)

    suspend fun change(delta: Long, target: Currency = currency): Settlement {
      val api = economy() ?: return Settlement.NotApplied.NOT_SUBMITTED
      try {
        val op =
            if (delta < 0) api.withdraw(target.id, player, -delta)
            else api.deposit(target.id, player, delta)
        if (!op.accepted) return Settlement.NotApplied.REJECTED

        // Even Failed can follow a commit if the reply was lost. Never infer rollback or retry.
        val result = await(op.completion, target)
        if (result !is EconomyResult.Success) return Settlement.Uncertain("UNCONFIRMED")
        if (result.delta != delta || result.newBalance < maxOf(0L, delta)) {
          return Settlement.Uncertain("MISMATCH delta=${result.delta} balance=${result.newBalance}")
        }
        return Settlement.Saved(result.newBalance)
      } catch (error: Exception) {
        log.log(Level.SEVERE, "shop $id $player ${target.id} delta=$delta", error)
        return Settlement.Uncertain("UNKNOWN")
      }
    }

    suspend fun creditYen(amount: Long, valid: () -> Boolean): Delivery {
      val yen = Currency.YEN
      val before = economy()?.balance(yen.id, player)
      record("EXCHANGE ${yen.id} amount=$amount before=${before ?: "unknown"}")
      val credit = if (valid()) change(amount, yen) else Settlement.NotApplied.NOT_SUBMITTED
      return when (credit) {
        is Settlement.Saved -> {
          record("YEN_SAVED delta=$amount balance=${credit.balance}")
          Delivery.DONE
        }
        is Settlement.NotApplied -> {
          record("YEN_$credit")
          Delivery.NONE
        }
        is Settlement.Uncertain -> {
          record("YEN_${credit.reason}")
          Delivery.UNKNOWN
        }
      }
    }

    suspend fun tick(ticks: Long = 1) =
        suspendCoroutine<Unit> { c -> later(ticks) { c.resume(Unit) } }

    private suspend fun <T> await(future: CompletableFuture<T>, waitingFor: Currency? = null): T =
        suspendCoroutine { c ->
          if (waitingFor != null)
              later(200) {
                if (!future.isDone) {
                  log.warning("shop $id $player waiting for ${waitingFor.id}")
                  message(player, "&e保存結果を確認中です。再実行せずお待ちください。取引ID: $id")
                }
              }
          future.whenComplete { value, error ->
            later(1) {
              if (error == null) c.resume(value)
              else c.resumeWithException((error as? CompletionException)?.cause ?: error)
            }
          }
        }

    suspend fun saveItems(snapshot: String) {
      await(journal.record(player, "shop $id $player RESERVE_AND_DEPOSIT ITEMS $snapshot"))
    }

    suspend fun record(stage: String, begin: Boolean = false, end: Boolean = false) {
      val line = "shop $id $player $stage"
      if (!begin) log.info(line)
      await(journal.record(player, line, begin, end))
      if (begin) log.info(line)
    }

    suspend fun finish(stage: String, text: String? = null) {
      record(stage, end = true)
      resolved = true
      if (text != null) message(player, text)
    }

    suspend fun hold(stage: String, text: String) {
      record(stage)
      log.warning("shop $id $player $stage")
      message(player, "&c$text 再実行せず運営へ連絡してください。取引ID: $id")
    }
  }
}
