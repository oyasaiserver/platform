package io.oyasai.oyasaiAdminTools.commands

import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import io.oyasai.economy.api.TrackedWithdrawals
import io.oyasai.economy.api.WithdrawalStatus
import io.oyasai.oyasaiAdminTools.OyasaiAdminTools
import io.oyasai.oyasaiAdminTools.worldborder.BorderExpansion
import io.oyasai.oyasaiAdminTools.worldborder.Payment
import io.oyasai.oyasaiAdminTools.worldborder.WorldBorderManager
import java.util.concurrent.CompletableFuture
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

object KakutyoCommandExecutor : CommandExecutor, TabCompleter {

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!OyasaiAdminTools.plugin.worldborderAvailable) {
      sender.sendMessage("§cWorldborder storage is unavailable. Check the server log.")
      return true
    }
    if (sender !is Player) {
      sender.sendMessage("§cこのコマンドはプレイヤーのみ実行可能です。")
      return true
    }
    if (args.size != 2) {
      sender.sendMessage("§c使用法: /kakutyo <プレイヤー名> <消費ポイント>")
      return true
    }

    val targetName = args[0]
    val pointsStr = args[1]
    val targetPlayer = Bukkit.getPlayer(targetName)
    if (targetPlayer == null) {
      sender.sendMessage("§c指定されたプレイヤー ${targetName} はオンラインではありません。")
      return true
    }

    // ポイントが数値か確認
    val points = pointsStr.toLongOrNull()
    if (points == null || points <= 0) {
      sender.sendMessage("§cポイントは正の整数で指定してください。")
      return true
    }

    // 100ポイント単位かどうかのチェック
    if (points % 100 != 0L) {
      sender.sendMessage("§cポイントは100の倍数で指定してください。(例: 100, 200, 500...)")
      return true
    }

    val currentWorldName = sender.world.name
    val expansions = WorldBorderManager.expansions
    if (expansions.busy(sender, currentWorldName)) return true
    val tmPlugin =
        try {
          Bukkit.getServicesManager().load(OyasaiEconomyApi::class.java) as? TrackedWithdrawals
        } catch (_: LinkageError) {
          null
        }
    if (tmPlugin == null) {
      sender.sendMessage("§c取引番号を照合できる OyasaiEconomy が必要です。")
      return true
    }
    // 現在のトークン残高確認
    val balance = (tmPlugin.balance("token", targetPlayer.uniqueId) ?: 0L)
    if (balance < points) {
      sender.sendMessage("§c${targetName}のポイントが不足しています。(現在: $balance, 必要: $points)")
      return true
    }

    val borderData = WorldBorderManager.getBorder(currentWorldName)

    if (borderData == null) {
      sender.sendMessage(
          "§cこのワールド (${currentWorldName}) にはWorldBorderが設定されていません。先に /wb set を行ってください。"
      )
      return true
    }

    // 100ポイント = 半径50ブロック
    val order =
        try {
          BorderExpansion(
              currentWorldName,
              targetPlayer.uniqueId,
              sender.uniqueId,
              points,
              borderData.copy(),
          )
        } catch (_: ArithmeticException) {
          sender.sendMessage("§c拡張後の半径が上限 (${Int.MAX_VALUE}) を超えます。")
          return true
        } catch (_: IllegalArgumentException) {
          sender.sendMessage("§c拡張後の半径は正の整数でなければなりません。")
          return true
        }

    sender.sendMessage("§aワールド §e$currentWorldName §aの拡張を開始します。取引 ${order.id}")
    sender.sendMessage("§8中心: (${borderData.x}, ${borderData.z})")
    sender.sendMessage(
        "§8予定半径: ${borderData.radiusX} -> ${order.after.radiusX} (+ ${order.increase})"
    )

    expansions.start(order) {
      if (
          !targetPlayer.isOnline ||
              !sender.isOnline ||
              Bukkit.getServicesManager().load(OyasaiEconomyApi::class.java) !== tmPlugin
      ) {
        return@start CompletableFuture.completedFuture(Payment.REJECTED)
      }
      val operation = tmPlugin.withdrawTracked("token", order.payer, points, order.id)
      if (!operation.accepted) return@start CompletableFuture.completedFuture(Payment.REJECTED)
      operation.completion.thenApply { result ->
        when (result) {
          is EconomyResult.Success -> {
            check(result.delta == -points) { "Unexpected withdrawal delta" }
            Payment.PAID
          }
          is EconomyResult.InsufficientFunds -> Payment.REJECTED
          is EconomyResult.Failed -> {
            // A stopped writer cannot rule out a commit followed by a lost reply.
            check(
                tmPlugin.withdrawalStatus("token", order.payer, points, order.id) ==
                    WithdrawalStatus.ABSENT
            ) {
              "Cannot verify failed debit"
            }
            Payment.REJECTED
          }
          null -> error("Missing withdrawal result")
        }
      }
    }
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> {
    return when (args.size) {
      1 ->
          Bukkit.getOnlinePlayers()
              .map { it.name }
              .filter { it.startsWith(args[0], ignoreCase = true) }
      2 -> listOf("100", "200", "300", "500", "1000").filter { it.startsWith(args[1]) }
      else -> emptyList()
    }
  }
}
