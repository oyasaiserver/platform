package com.github.sahyuya.oyasaiMenu.engine

import com.github.sahyuya.oyasaiMenu.OyasaiMenu
import com.github.sahyuya.oyasaiMenu.manager.TokenCurrencyManager
import com.github.sahyuya.oyasaiMenu.model.PointShopItem
import com.github.sahyuya.oyasaiMenu.util.GuiUtil.c
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.entity.Player

/** A purchase keeps the selected item even if the menu configuration changes between ticks. */
internal class PointShopPurchase(
    private val plugin: OyasaiMenu,
    private val player: Player,
    private val item: PointShopItem,
) {
  fun execute(refreshPage: () -> Unit) {
    val err = if (item.cost > 0) TokenCurrencyManager.removeTokens(player, item.cost) else null
    if (err != null) {
      player.sendMessage(c(err))
      return
    }

    val wasOnline = player.isOnline
    if (item.closeOnPurchase) {
      deliverAfterClose(wasOnline)
    } else {
      deliver()
      // A failed command may have changed the balance, too.
      refreshPage()
    }
  }

  private fun deliverAfterClose(wasOnline: Boolean) {
    fun nextTick(action: () -> Unit) {
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              Runnable {
                if (wasOnline && !player.isOnline) {
                  if (item.cost > 0) TokenCurrencyManager.refundTokens(player, item.cost)
                } else {
                  action()
                }
              },
              1L,
          )
    }

    nextTick {
      player.closeInventory()
      nextTick { deliver() }
    }
  }

  private fun deliver() {
    val failed =
        dispatchPointShopCommands(item.commands) { cmd ->
          Bukkit.dispatchCommand(
              Bukkit.getConsoleSender(),
              cmd.replace("%player%", player.name)
                  .replace("%uuid%", player.uniqueId.toString())
                  .replace("%price%", item.cost.toString()),
          )
        }
    if (failed != null) {
      reportFailure(failed)
      return
    }
    val msg =
        item.message
            .replace("%player%", player.name)
            .replace("%price%", item.cost.toString())
            .replace(
                "%tokens%",
                TokenCurrencyManager.format(TokenCurrencyManager.getTokens(player)),
            )
    if (msg.isNotEmpty()) player.sendMessage(c(msg))
    player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f)
  }

  private fun reportFailure(failed: Int) {
    // Once any command succeeded, part of the purchase may already have been delivered.
    plugin.logger.warning(
        "ポイントショップ商品 ${item.key}: コマンド${failed + 1}の実行失敗 (購入者: ${player.uniqueId})"
    )
    val error =
        when {
          failed > 0 -> "&c商品の一部を実行できませんでした。返金は行っていません。運営へ連絡してください。"
          item.cost == 0L -> "&c商品を実行できませんでした。運営へ連絡してください。"
          TokenCurrencyManager.refundTokens(player, item.cost) ->
              "&c商品を実行できなかったためポイントを返金しました。運営へ連絡してください。"
          else -> {
            plugin.logger.warning(
                "ポイントショップ商品 ${item.key}: ${item.cost}P の返金失敗 (購入者: ${player.uniqueId})"
            )
            "&c商品を実行できず、ポイントの返金にも失敗しました。運営へ連絡してください。"
          }
        }
    player.sendMessage(c(error))
  }
}

internal fun dispatchPointShopCommands(
    commands: List<String>,
    dispatch: (String) -> Boolean,
): Int? {
  commands.forEachIndexed { index, command -> if (!dispatch(command)) return index }
  return null
}
