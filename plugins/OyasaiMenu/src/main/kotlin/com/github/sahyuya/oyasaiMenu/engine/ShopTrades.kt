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
      val saved = if (price == 0L) balance() ?: 0L else change(-price)
      if (saved == null) {
        return@start finish("DEBIT_FAILED", "&c${currency.label}不足、または引き落としに失敗しました。")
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
          val refunded = change(price)
          if (refunded == null) hold("REFUND_FAILED", "商品を付与できず、返金にも失敗しました。")
          else finish("REFUNDED balance=$refunded", "$cause 返金しました。")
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
      val saved = change(amount)
      if (saved != null) {
        finish("SOLD balance=$saved")
        success(saved)
      } else {
        record("DEPOSIT_FAILED RETURN_ITEMS")
        if (!restore()) {
          suspendCoroutine { returns[player] = it }
          if (!restore()) return@start hold("RETURN_PENDING", "売却品を返却できませんでした。")
        }
        finish("RETURNED", "&c入金処理に失敗しました。売却品を返却しました。")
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

    suspend fun change(delta: Long): Long? {
      val api = economy() ?: return null
      try {
        val op =
            if (delta < 0) api.withdraw(currency.id, player, -delta)
            else api.deposit(currency.id, player, delta)
        if (!op.accepted) return null
        // A timeout is only a notice. Keep listening to this exact operation, never resubmit.
        val result = await(op.completion, currency)
        return when (result) {
          is EconomyResult.Success -> {
            check(result.delta == delta) { "Unexpected economy delta: $result" }
            result.newBalance
          }
          is EconomyResult.Failed,
          is EconomyResult.InsufficientFunds -> null
        }
      } catch (error: Exception) {
        record("ECONOMY_UNKNOWN delta=$delta")
        throw error
      }
    }

    /** A refused deposit can be compensated. Storage errors after acceptance may hide a commit. */
    suspend fun creditYen(amount: Long, valid: () -> Boolean): Delivery {
      val yen = Currency.YEN
      val before = economy()?.balance(yen.id, player)
      record("EXCHANGE ${yen.id} amount=$amount before=${before ?: "unknown"}")
      val api = economy()
      if (api == null || !valid()) {
        record("YEN_NOT_SUBMITTED")
        return Delivery.NONE
      }

      val result =
          try {
            val op = api.deposit(yen.id, player, amount)
            if (!op.accepted) {
              record("YEN_REJECTED")
              return Delivery.NONE
            }
            await(op.completion, yen)
          } catch (error: Exception) {
            record("YEN_UNKNOWN")
            throw error
          }

      if (result !is EconomyResult.Success) {
        record("YEN_UNCONFIRMED")
        return Delivery.UNKNOWN
      }
      val actual = "delta=${result.delta} balance=${result.newBalance}"
      if (result.delta != amount || result.newBalance < amount) {
        record("YEN_MISMATCH $actual")
        return Delivery.UNKNOWN
      }
      record("YEN_SAVED $actual")
      return Delivery.DONE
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
