package icu.oyasai.games.kimodameshi

import icu.oyasai.games.inventory.InventoryProtection
import icu.oyasai.games.kimodameshi.KimodameshiModule.Companion.number
import icu.oyasai.games.kimodameshi.KimodameshiModule.Companion.setTotalExperience
import icu.oyasai.games.kimodameshi.KimodameshiModule.Companion.totalExperience
import java.util.UUID
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.block.Chest
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.inventory.ItemStack

private fun KimodameshiSession.lobby() = location(1234.0, 4.0, -3035.0)

private fun KimodameshiSession.nameShown(p: Player) {
  console("minecraft:team leave @a[name=${p.name},team=mg_name_hidden]")
}

private fun KimodameshiSession.giveItem(p: Player, item: ItemStack) {
  p.inventory.addItem(item).values.forEach { p.world.dropItemNaturally(p.location, it) }
}

internal fun KimodameshiSession.persist(id: UUID) {
  recovery[id]?.let { store.saveRecovery(id, it.saveToString()) }
}

private fun KimodameshiSession.snapshot(p: Player): Boolean {
  val id = p.uniqueId
  store.setName(id, p.name)
  if (recovery.containsKey(id)) return false
  InventoryProtection.checkAvailable(id, "kimodameshi")
  p.closeInventory()
  val data = YamlConfiguration()
  data.set("gamemode", p.gameMode.name)
  data.set("held-slot", p.inventory.heldItemSlot)
  data.set("health", p.health)
  data.set("food", p.foodLevel)
  data.set("experience", totalExperience(p.level, p.exp))
  p.inventory.contents.forEachIndexed { slot, item ->
    if (item != null && item.type != Material.AIR) data.set("slot.$slot", item.clone())
  }
  recovery[id] = data
  persist(id)
  InventoryProtection.acquire(id, "kimodameshi")
  return true
}

internal fun KimodameshiSession.prepare(p: Player, role: String) {
  try {
    if (!p.isOnline || !snapshot(p)) {
      failed = true
      pending--
      return
    }
    clearItems(p)
    p.gameMode = if (role == "spectator") GameMode.SPECTATOR else GameMode.ADVENTURE
  } catch (e: Exception) {
    failed = true
    pending--
    plugin.logger.log(
        java.util.logging.Level.SEVERE,
        "Kimodameshi snapshot/protection failed for ${p.name}",
        e,
    )
    return
  }
  val snapshot = recovery[p.uniqueId]
  later(1) {
    if (state != "preparing" || recovery[p.uniqueId] !== snapshot) return@later
    try {
      if (!p.isOnline) {
        failed = true
        return@later
      }
      clearItems(p)
      console("effect clear ${p.name}")
      p.foodLevel = 20 // Skript food level 10（満腹度は0..10）。
      when (role) {
        "hunter" -> {
          val chest =
              location(1248.0, 7.0, -3026.0).block.state as? Chest
                  ?: run {
                    failed = true
                    return@later
                  }
          hunterAttributes(p)
          console("attribute ${p.name} minecraft:entity_interaction_range base reset")
          console("attribute ${p.name} minecraft:block_interaction_range base reset")
          p.performCommand("ch 3")
          p.performCommand("leave g")
          p.inventory.setHelmet(chest.inventory.getItem(0)?.clone())
          p.inventory.setChestplate(chest.inventory.getItem(1)?.clone())
          for (slot in 2..26) chest.inventory.getItem(slot)?.let { giveItem(p, it.clone()) }
          p.sendMessage("§cあなたは鬼です。30秒後に出発します。")
        }
        "runner" -> {
          val chest =
              location(1247.0, 7.0, -3026.0).block.state as? Chest
                  ?: run {
                    failed = true
                    return@later
                  }
          runnerAttributes(p)
          console("attribute ${p.name} minecraft:block_interaction_range base reset")
          p.performCommand("ch 2")
          p.performCommand("leave g")
          chest.inventory.contents.filterNotNull().forEach { giveItem(p, it.clone()) }
          p.teleport(start())
          p.sendMessage("§aあなたは探索者です。15分間で可能な限りミッションをこなして下さい。")
        }
        else -> {
          p.teleport(start())
          p.sendMessage("§eあなたは観戦者です。")
        }
      }
    } catch (e: Exception) {
      failed = true
      plugin.logger.warning("Kimodameshi prepare failed for ${p.name}: ${e.message}")
    } finally {
      pending--
    }
  }
}

private fun KimodameshiSession.hunterAttributes(p: Player) {
  console("attribute ${p.name} minecraft:movement_speed base set 0.06")
  console("effect give ${p.name} minecraft:invisibility infinite 1 true")
}

private fun KimodameshiSession.runnerAttributes(p: Player) {
  console("attribute ${p.name} minecraft:movement_speed base set 0.09")
  console("attribute ${p.name} minecraft:entity_interaction_range base set 0")
  console("effect give ${p.name} minecraft:weakness infinite 1 true")
  nameHidden(p)
}

internal fun KimodameshiSession.finalize(
    p: Player,
    maxHealthOf: (Player) -> Double = {
      it.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH)?.value?.takeIf { value ->
        value > 0.0
      } ?: 20.0
    },
) {
  val id = p.uniqueId
  val data = recovery[id] ?: return
  if (!data.getBoolean("pending") || !p.isOnline || restoring[id] === data) return
  restoring[id] = data
  try {
    InventoryProtection.acquire(id, "kimodameshi")
    console("effect clear ${p.name}")
    clearItems(p)
    val originalMode = GameMode.valueOf(data.getString("gamemode")!!)
    p.gameMode = originalMode
    check(p.gameMode == originalMode) { "Recovery game mode was cancelled" }
  } catch (e: Exception) {
    try {
      recoveryFailed(p, e)
    } finally {
      restoring.remove(id, data)
    }
    return
  }
  later(1) {
    try {
      if (!p.isOnline || recovery[id] !== data || restoring[id] !== data) return@later
      clearItems(p)
      restoreKimodameshiInventory(p.inventory, data)
      val maxHealth = maxHealthOf(p)
      val savedHealth = data.getDouble("health", maxHealth).takeIf { it.isFinite() } ?: maxHealth
      p.health = savedHealth.coerceIn(0.0, maxHealth)
      p.foodLevel = data.getInt("food")
      setTotalExperience(p, data.getInt("experience"))
      for (attribute in
          listOf(
              "movement_speed",
              "entity_interaction_range",
              "block_interaction_range",
          )) console("attribute ${p.name} minecraft:$attribute base reset")
      nameShown(p)
      p.performCommand("ch g")
      p.performCommand("leave 2")
      p.performCommand("leave 3")
      if (Bukkit.getWorld("flat") != null) p.teleport(lobby())
      if (recovery[id] !== data) return@later
      val earned = data.getDouble("earned")
      val reward = data.getDouble("reward")
      // 元スクリプトにも実アイテム配布はない。表示と一度限りの完了処理を保持。
      if (reward > 0 && !data.getBoolean("reward_given")) {
        data.set("reward_given", true)
        persist(id)
      }
      p.sendMessage("§e==============================")
      p.sendMessage("§b 今回の獲得イベントポイント: ${number(earned)}")
      if (reward > 0) p.sendMessage("§a 獲得報酬 (狐火): ${number(reward)} 個")
      p.sendMessage("§6 現在の総イベントポイント: ${number(store.points(id))}")
      p.sendMessage("§e==============================")
      // コマンドや移動イベントからの再入で別の退避に切り替わったら触らない。
      if (recovery[id] !== data) return@later
      if (teams.remove(id) != null) runtimeDirty = true
      if (participants.remove(id)) runtimeDirty = true
      mechanics.clear(id)
      if (runtimeDirty) persistRuntime()
      p.saveData()
      if (recovery[id] !== data) return@later
      InventoryProtection.release(p, "kimodameshi")
      if (recovery[id] !== data) return@later
      store.deleteRecovery(id)
      recovery.remove(id)
    } catch (e: Exception) {
      recoveryFailed(p, e)
    } finally {
      restoring.remove(id, data)
    }
  }
}

private fun KimodameshiSession.recoveryFailed(p: Player, e: Exception) {
  plugin.logger.log(
      java.util.logging.Level.SEVERE,
      "Kimodameshi recovery failed; journal and protection retained",
      e,
  )
  if (p.isOnline) p.kick(Component.text("肝試しの持ち物の復元が未完了です。管理者に連絡してください。"))
}

internal fun KimodameshiSession.handleJoin(event: PlayerJoinEvent) {
  val p = event.player
  store.setName(p.uniqueId, p.name)
  val data = recovery[p.uniqueId] ?: return
  later(2) {
    if (!p.isOnline || recovery[p.uniqueId] !== data) return@later
    if (data.getBoolean("pending")) {
      finalize(p)
      return@later
    }
    if (active() && participant(p)) {
      val role = team(p)
      p.gameMode = if (role == "spectator") GameMode.SPECTATOR else GameMode.ADVENTURE
      later(1) {
        if (
            !p.isOnline ||
                !active() ||
                !participant(p) ||
                recovery[p.uniqueId] !== data ||
                data.getBoolean("pending")
        )
            return@later
        if (role == "spectator") {
          clearItems(p)
          p.teleport(start())
          p.sendMessage("§eゲーム中に戻ったため、観戦者として復帰しました。")
        } else {
          if (role == "hunter") {
            hunterAttributes(p)
            if (state == "playing") p.teleport(start())
          } else if (role == "runner") {
            runnerAttributes(p)
            p.teleport(start())
          }
          p.sendMessage("§e進行中のゲームへ復帰しました。")
        }
        updateScoreboard()
      }
    } else {
      data.set("pending", true)
      data.set("earned", 0)
      data.set("reward", 0)
      persist(p.uniqueId)
      finalize(p)
    }
  }
}
