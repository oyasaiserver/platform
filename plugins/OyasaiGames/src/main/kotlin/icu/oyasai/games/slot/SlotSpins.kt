package icu.oyasai.games.slot

import icu.oyasai.games.OyasaiGamesPlugin
import io.oyasai.economy.api.OyasaiEconomyApi
import java.io.File
import java.util.UUID
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask

internal class SlotSpins(
    private val plugin: OyasaiGamesPlugin,
    private val folder: File,
    private val catalog: SlotCatalog,
    private val display: SlotDisplay,
    private val economyProvider: () -> OyasaiEconomyApi?,
) {
  private val sessions = mutableMapOf<Pair<UUID, UUID>, Spin>()
  private val economy
    get() = economyProvider()

  private class Spin(
      val player: Player,
      val machine: SlotMachine,
      val payment: SlotPayment,
      val prize: SlotPrize?,
      val inventory: Inventory,
  ) {
    val startedAt = System.currentTimeMillis()
    var ticks = 0
    var task: BukkitTask? = null
    var commandStarted = false
  }

  fun isEmpty() = sessions.isEmpty()

  fun isNotEmpty() = sessions.isNotEmpty()

  fun containsKey(key: Pair<UUID, UUID>) = sessions.containsKey(key)

  fun currentInventory(key: Pair<UUID, UUID>): Inventory? = sessions[key]?.inventory

  fun recoverPayments() {
    for (file in File(folder, "payments").listFiles().orEmpty().filter { it.extension == "yml" }) {
      try {
        val id = UUID.fromString(file.nameWithoutExtension.substringBefore('_'))
        val payment = SlotPayment(file)
        if (payment.phase in setOf("PAID", "REFUND_FAILED")) {
          if (
              !payment.refund {
                economy!!.deposit("yen", (Bukkit.getOfflinePlayer(id)).uniqueId, it).accepted
              }
          )
              plugin.logger.severe("slot: 復旧返金に失敗しました。paymentsを確認してください。")
        } else if (payment.blocked)
            plugin.logger.severe("slot: 未確定の${payment.phase}を自動再実行しません。経済ログとpaymentsを照合してください。")
      } catch (failure: Exception) {
        plugin.logger.severe("slot: paymentファイルの復旧に失敗しました。")
      }
    }
  }

  private fun payment(player: UUID, machine: UUID) =
      SlotPayment(File(folder, "payments/${player}_${machine}.yml"))

  fun play(player: Player, machine: SlotMachine, inventory: Inventory) {
    val key = player.uniqueId to machine.id
    if (!player.isOnline || player.isDead || sessions.containsKey(key)) return
    if (machine.prizes.isEmpty()) {
      display.fail(player, machine, "&cこの台には景品が設定されていません。")
      return
    }
    if (!catalog.permitted(player, machine)) {
      display.fail(player, machine, display.message("permissionDenied", "&c権限がありません。"))
      return
    }
    var payment: SlotPayment? = null
    try {
      val data = catalog.playerData(player.uniqueId)
      val path = "machines.${machine.id}"
      val remaining =
          remainingCooldown(
              data.getLong("$path.lastUsed"),
              data.getLong("$path.cooldownDuration"),
              System.currentTimeMillis(),
          )
      if (remaining > 0) {
        display.fail(player, machine, "&cあと ${(remaining + 999) / 1000} 秒待ってください。")
        return
      }
      payment = payment(player.uniqueId, machine.id)
      check(!payment.blocked) { "未解決の取引があります。管理者に連絡してください。" }
      // Validate capacity for every possible prize before charging, without revealing the draw.
      for (prize in machine.prizes.filter { it.weight > 0 }) stagedItems(player, prize)
      val luck =
          if (machine.yaml.getBoolean("affectedByLuck"))
              (player.getPotionEffect(PotionEffectType.LUCK)?.amplifier?.plus(1) ?: 0)
          else 0
      val badLuck =
          if (machine.yaml.getBoolean("affectedByLuck"))
              (player.getPotionEffect(PotionEffectType.UNLUCK)?.amplifier?.plus(1) ?: 0)
          else 0
      val chance =
          winChance(
              machine.yaml.getDouble("chanceToWin"),
              luck,
              badLuck,
              catalog.config.getDouble("luckLevelToPercentConversion", 12.5),
              catalog.config.getDouble("badLuckLevelToPercentConversion", -12.5),
          )
      val random = java.util.concurrent.ThreadLocalRandom.current()
      val prize =
          if (random.nextDouble() < chance)
              machine.prizes[weightedIndex(machine.prizes.map { it.weight }, random.nextDouble())]
          else null
      if (
          !payment.charge(machine.price, prize?.key) {
            economy!!.withdraw("yen", player.uniqueId, it).accepted
          }
      ) {
        display.fail(player, machine, display.message("notEnoughMoney", "&c所持金が足りません。"))
        return
      }
      val spin = Spin(player, machine, payment, prize, inventory)
      sessions[key] = spin
      inventory.setItem(leverSlot(machine.visual), display.lever(player, machine, true))
      display.sound(player, machine, "leverTrigger")
      player.sendMessage(display.text(display.message("goodLuck", "&aGood luck!"), player, machine))
      val frames =
          slotAnimationFrames(machine.visual, machine.yaml.getInt("secondsBeforePrize")).toSet()
      val resultTick = slotResultTick(machine.visual, machine.yaml.getInt("secondsBeforePrize"))
      spin.task =
          Bukkit.getScheduler()
              .runTaskTimer(
                  plugin,
                  Runnable {
                    try {
                      spin.ticks++
                      if (spin.ticks >= resultTick) settle(key, spin)
                      else if (spin.ticks in frames) {
                        for (column in reelColumns(machine.visual)) {
                          for (index in 0..<column.lastIndex) inventory.setItem(
                              column[index],
                              inventory.getItem(column[index + 1])?.clone(),
                          )
                          inventory.setItem(column.last(), machine.prizes.random().display.clone())
                        }
                        display.sound(
                            player,
                            machine,
                            if (machine.visual == "SLOTMACHINE") "machineSpin" else "csgoSpin",
                        )
                      }
                    } catch (failure: Exception) {
                      abort(key, spin, failure.message ?: "抽選に失敗しました。")
                    }
                  },
                  1L,
                  1L,
              )
    } catch (failure: Exception) {
      sessions.remove(key)?.task?.cancel()
      if (payment?.phase == "PAID") refund(player, payment)
      display.fail(player, machine, "&c${failure.message?.substringBefore('\n') ?: "プレイを開始できません。"}")
    }
  }

  private fun stagedItems(player: Player, prize: SlotPrize?): Array<ItemStack?> {
    val prototypes = mutableListOf<ItemStack>()
    fun stack(item: ItemStack?): SlotStack? {
      if (item == null || item.type.isAir) return null
      var kind = prototypes.indexOfFirst { it.isSimilar(item) }
      if (kind < 0) {
        kind = prototypes.size
        prototypes.add(item.clone())
      }
      return SlotStack(kind, item.amount, minOf(item.maxStackSize, player.inventory.maxStackSize))
    }
    val existing = player.inventory.storageContents.map { stack(it) }
    val rewards = prize?.rewards.orEmpty().mapNotNull { stack(it.item) }
    return packSlotItems(existing, rewards)
        .map { cell -> cell?.let { prototypes[it.kind].clone().apply { amount = it.amount } } }
        .toTypedArray()
  }

  private fun settle(key: Pair<UUID, UUID>, spin: Spin) {
    val player = spin.player
    val machine = spin.machine
    if (!player.isOnline || player.isDead) {
      abort(key, spin, "ログアウトによる返金")
      return
    }
    val contents = stagedItems(player, spin.prize)
    val oldInventory = player.inventory.storageContents.map { it?.clone() }.toTypedArray()
    val data = catalog.playerData(player.uniqueId)
    val oldPlayer = data.saveToString()
    val oldMachine = machine.file.readText()
    val oldUsed = machine.yaml.getLong("timesUsed")
    val wonPath = spin.prize?.let { "items.${it.key}.stats.timesWon" }
    val oldWon = wonPath?.let { machine.yaml.getLong(it) }
    spin.payment.delivering()
    try {
      val path = "machines.${machine.id}"
      data.set("$path.lastUsed", spin.startedAt)
      data.set("$path.cooldownDuration", machine.yaml.getLong("cooldown"))
      machine.yaml.set("timesUsed", Math.addExact(machine.yaml.getLong("timesUsed"), 1L))
      spin.prize?.let { prize ->
        val stat = "items.${prize.key}.stats.timesWon"
        machine.yaml.set(stat, Math.addExact(machine.yaml.getLong(stat), 1L))
      }
      saveSlotFile(File(folder, "players/${player.uniqueId}.yml"), data.saveToString())
      saveSlotFile(
          machine.file,
          patchMachineCounters(
              oldMachine,
              machine.yaml.getLong("timesUsed"),
              spin.prize?.let {
                mapOf(it.key to machine.yaml.getLong("items.${it.key}.stats.timesWon"))
              } ?: emptyMap(),
          ),
      )
      player.inventory.storageContents = contents
      for (reward in spin.prize?.rewards.orEmpty()) {
        reward.command?.let { command ->
          // Console commands may leave side effects even when they fail or throw.
          spin.commandStarted = true
          check(
              Bukkit.dispatchCommand(
                  Bukkit.getConsoleSender(),
                  slotText(command, display.values(player, machine)).removePrefix("/"),
              )
          ) {
            "COMMAND景品の実行に失敗しました。"
          }
        }
      }
      spin.payment.complete()
    } catch (failure: Exception) {
      if (spin.commandStarted) throw failure
      player.inventory.storageContents = oldInventory
      data.loadFromString(oldPlayer)
      machine.yaml.set("timesUsed", oldUsed)
      if (wonPath != null) machine.yaml.set(wonPath, oldWon)
      runCatching {
            saveSlotFile(File(folder, "players/${player.uniqueId}.yml"), oldPlayer)
            saveSlotFile(machine.file, oldMachine)
          }
          .onFailure { plugin.logger.severe("slot: 統計/クールダウンの復元に失敗しました。paymentsとデータを照合してください。") }
      throw failure
    }
    spin.task?.cancel()
    sessions.remove(key)
    // Presentation failures after settlement must never refund an already delivered prize.
    runCatching {
          if (spin.prize != null) {
            resultMessage(
                    machine.yaml.getBoolean("hasWinMessage"),
                    machine.yaml.getString("winMessage", "")!!,
                )
                ?.let { player.sendMessage(display.text(it, player, machine)) }
            val itemName =
                spin.prize.display.itemMeta
                    .displayName()
                    ?.let { LegacyComponentSerializer.legacySection().serialize(it) }
                    ?.takeIf { it.isNotBlank() } ?: spin.prize.display.type.name
            if (
                machine.yaml.getBoolean("displayItemNameInChat") &&
                    catalog.config.getBoolean("showItemName", true)
            )
                player.sendMessage(LegacyComponentSerializer.legacySection().deserialize(itemName))
            if (machine.yaml.getBoolean("broadcastWonItem"))
                Bukkit.broadcast(
                    LegacyComponentSerializer.legacySection()
                        .deserialize("${player.name}: $itemName (${machine.name})")
                )
            for (slot in winningSlots(machine.visual)) spin.inventory.setItem(
                slot,
                spin.prize.display.clone(),
            )
          } else {
            resultMessage(
                    machine.yaml.getBoolean("hasLossMessage"),
                    machine.yaml.getString("lossMessage", "")!!,
                )
                ?.let { player.sendMessage(display.text(it, player, machine)) }
            val slots = winningSlots(machine.visual)
            for ((index, slot) in slots.withIndex()) spin.inventory.setItem(
                slot,
                if (index == slots.lastIndex) machine.item("backgroundItem")
                else machine.prizes.random().display.clone(),
            )
          }
          spin.inventory.setItem(leverSlot(machine.visual), display.lever(player, machine, false))
          display.sound(player, machine, if (spin.prize != null) "win" else "loss")
        }
        .onFailure { plugin.logger.warning("slot: 決済済み抽選の表示に失敗しました。") }
  }

  private fun refund(player: Player, payment: SlotPayment) {
    runCatching { check(payment.refund { economy!!.deposit("yen", player.uniqueId, it).accepted }) }
        .onFailure {
          plugin.logger.severe("slot: 返金未完了 (${payment.phase})。paymentsと経済ログを確認してください。")
        }
  }

  private fun abort(key: Pair<UUID, UUID>, spin: Spin, reason: String) {
    if (sessions.remove(key) == null) return
    spin.task?.cancel()
    if (spin.commandStarted) {
      plugin.logger.severe(
          "slot: COMMAND景品の実行開始後に中断しました (${spin.payment.phase})。自動返金せず経済ログとpaymentsを照合してください。"
      )
    } else {
      refund(spin.player, spin.payment)
    }
    if (spin.player.isOnline) {
      spin.player.sendMessage(
          if (spin.commandStarted) "§c景品の処理が未確定です。自動返金せず管理者確認を待ちます: $reason"
          else "§c抽選を中止しました: $reason"
      )
      spin.player.closeInventory()
    }
  }

  fun quit(event: PlayerQuitEvent) {
    for ((key, spin) in sessions.toMap()) if (key.first == event.player.uniqueId)
        abort(key, spin, "ログアウト")
  }

  fun death(event: PlayerDeathEvent) {
    for ((key, spin) in sessions.toMap()) if (key.first == event.entity.uniqueId)
        abort(key, spin, "死亡")
  }

  fun abortAll() {
    for ((key, spin) in sessions.toMap()) abort(key, spin, "モジュール停止")
  }
}
