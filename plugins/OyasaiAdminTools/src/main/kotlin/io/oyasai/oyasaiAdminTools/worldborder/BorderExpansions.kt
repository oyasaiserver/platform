package io.oyasai.oyasaiAdminTools.worldborder

import io.oyasai.oyasaiAdminTools.OyasaiAdminTools
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.logging.Level
import org.bukkit.command.CommandSender

internal enum class Payment {
  PAID,
  REJECTED,
}

/** All reservations and Bukkit calls are confined to the server thread. */
internal class BorderExpansions(
    private val plugin: OyasaiAdminTools,
    private val publish: (BorderExpansion) -> Unit,
) {
  private val store = BorderExpansionStore(plugin.db)
  private val logger = plugin.logger
  private val reserved = mutableMapOf<String, UUID>()
  private val running = mutableSetOf<UUID>()
  @Volatile private var closed = false

  fun close() {
    closed = true
  }

  fun busy(sender: CommandSender, world: String): Boolean {
    val id = reserved[world] ?: return false
    sender.sendMessage("§eこのワールドには処理中または要確認の境界拡張があります。再実行しないでください。取引 $id")
    return true
  }

  fun recover() {
    val pending = store.pending()
    reserved.entries.removeIf { it.value !in running }
    for ((order, paid) in pending) {
      if (order.id in running) continue
      reserved[order.world] = order.id
      val result = verifyPayment(order)
      if (result == null || (paid && result != Payment.PAID)) {
        logger.warning(
            "Boundary expansion ${order.id} (${order.world}) requires payment reconciliation"
        )
        continue
      }
      running.add(order.id)
      if (paid) applyPaid(order) else recordPayment(order, result)
    }
  }

  fun start(order: BorderExpansion, withdraw: () -> CompletableFuture<Payment>) {
    check(reserved.putIfAbsent(order.world, order.id) == null)
    running.add(order.id)
    store.prepare(order).whenComplete { _, error ->
      onMain(order) {
        if (error != null) {
          hold(order, "取引を記録できなかったため引落しを行いませんでした。", error)
          return@onMain
        }
        val result =
            try {
              withdraw()
            } catch (failure: Exception) {
              hold(order, "引落しの結果を確認できません。", failure)
              return@onMain
            }
        result.whenComplete { payment, failure ->
          if (failure != null || payment == null) {
            onMain(order) { hold(order, "引落しの結果を確認できません。", failure) }
          } else {
            recordPayment(order, payment)
          }
        }
      }
    }
    plugin.server.scheduler.runTaskLater(
        plugin,
        Runnable {
          if (!closed && order.id in running) {
            notify(order.actor, "§e拡張の結果を確認中です。再実行しないでください。取引 ${order.id}")
          }
        },
        200L,
    )
  }

  private fun recordPayment(order: BorderExpansion, payment: Payment) {
    // Preserve the response even if shutdown interrupts the local journal update.
    logger.info("Boundary expansion ${order.id} payment result: $payment")
    if (closed) return
    store.payment(order, payment == Payment.PAID).whenComplete { _, error ->
      when {
        error != null ->
            onMain(order) {
              val result = if (payment == Payment.PAID) "支払い済み" else "引落しなし"
              hold(order, "$result ですが、決済結果の記録を確認できません。", error)
            }
        payment == Payment.PAID -> applyPaid(order)
        else ->
            onMain(order) {
              release(order)
              notify(order.actor, "§cトークン消費に失敗したため、拡張を中止しました。取引 ${order.id}")
            }
      }
    }
  }

  private fun applyPaid(order: BorderExpansion) {
    if (closed) return
    store.applyPaid(order).whenComplete { _, error ->
      onMain(order) {
        if (error != null) {
          hold(order, "支払い済みですが境界の保存を確認できません。", error)
          return@onMain
        }
        try {
          publish(order)
        } catch (failure: Exception) {
          hold(order, "支払いと境界の保存は完了しましたが、ワールドへの反映を確認できません。", failure)
          return@onMain
        }
        release(order)
        val target = plugin.server.getPlayer(order.payer)
        notify(
            order.actor,
            "§b拡張成功！ ${target?.name ?: order.payer}から ${order.points}ポイント徴収しました。取引 ${order.id}",
        )
        target?.sendMessage("§aワールド拡張のため ${order.points}ポイント消費しました。取引 ${order.id}")
      }
    }
  }

  private fun release(order: BorderExpansion) {
    running.remove(order.id)
    reserved.remove(order.world, order.id)
  }

  private fun hold(order: BorderExpansion, message: String, error: Throwable?) {
    running.remove(order.id)
    logger.log(
        Level.SEVERE,
        "Boundary expansion ${order.id} (${order.world}): $message",
        error,
    )
    val text = "§e$message 再実行せず運営にお知らせください。取引 ${order.id}"
    notify(order.actor, text)
    if (order.actor != order.payer) notify(order.payer, text)
  }

  private fun notify(player: UUID, text: String) {
    plugin.server.getPlayer(player)?.sendMessage(text)
  }

  private fun onMain(order: BorderExpansion, action: () -> Unit) {
    if (closed) return
    plugin.server.scheduler.runTask(
        plugin,
        Runnable {
          if (!closed && reserved[order.world] == order.id) action()
        },
    )
  }
}
