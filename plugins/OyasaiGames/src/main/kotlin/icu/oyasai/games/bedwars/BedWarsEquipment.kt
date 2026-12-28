package icu.oyasai.games.bedwars

import icu.oyasai.games.OyasaiGamesPlugin
import java.util.UUID
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.*
import org.bukkit.attribute.Attribute
import org.bukkit.entity.*
import org.bukkit.inventory.*
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffectType

internal fun resetHealth(player: Player) {
  player.getAttribute(Attribute.MAX_HEALTH)!!.baseValue = 20.0
  player.health = 20.0
  player.foodLevel = 20
  player.saturation = 10f
  player.fireTicks = 0
  player.fallDistance = 0f
  player.velocity = org.bukkit.util.Vector(0, 0, 0)
  player.arrowsInBody = 0
  player.allowFlight = false
  player.isFlying = false
}

internal fun clearEffects(player: Player) {
  player.activePotionEffects.forEach { player.removePotionEffect(it.type) }
}

internal fun updateInvisibilityArmor(p: BwMember) {
  val invisible = p.player.hasPotionEffect(PotionEffectType.INVISIBILITY)
  if (invisible) {
    p.invisSyncTick++
    if (!p.armorHidden || p.invisSyncTick % 4 == 0) {
      p.armorHidden = true
      sendArmorVisibility(p, true)
    }
    val loc = p.player.location
    if (
        (p.player as Entity).isOnGround &&
            (p.lastInvisX.isNaN() ||
                (loc.x - p.lastInvisX) * (loc.x - p.lastInvisX) +
                    (loc.z - p.lastInvisZ) * (loc.z - p.lastInvisZ) >= 0.35)
    ) {
      p.lastInvisX = loc.x
      p.lastInvisZ = loc.z
      loc.world?.spawnParticle(
          Particle.CLOUD,
          loc.x,
          loc.y + 0.08,
          loc.z,
          1,
          0.08,
          0.02,
          0.08,
          0.0,
      )
    }
  } else if (p.armorHidden) {
    p.armorHidden = false
    p.invisSyncTick = 0
    p.lastInvisX = Double.NaN
    p.lastInvisZ = Double.NaN
    sendArmorVisibility(p, false)
  }
}

internal fun sendArmorVisibility(p: BwMember, hide: Boolean) {
  val slots =
      listOf(
          EquipmentSlot.HEAD to p.player.inventory.helmet,
          EquipmentSlot.CHEST to p.player.inventory.chestplate,
          EquipmentSlot.LEGS to p.player.inventory.leggings,
          EquipmentSlot.FEET to p.player.inventory.boots,
      )
  p.match.members.values
      .filter { it !== p && it.team != p.team }
      .forEach { viewer ->
        slots.forEach { (slot, item) ->
          viewer.player.sendEquipmentChange(
              p.player,
              slot,
              if (hide) null else item,
          )
        }
      }
}

internal fun applyUpgrades(p: BwMember) {
  val levels = p.match.upgrades[p.team].orEmpty()
  for (item in p.player.inventory.contents.filterNotNull()) {
    val type = item.type.name
    val mapping =
        when {
          type.endsWith("SWORD") -> "sharpness" to org.bukkit.enchantments.Enchantment.SHARPNESS
          type.endsWith("PICKAXE") || type.endsWith("AXE") ->
              "efficiency" to org.bukkit.enchantments.Enchantment.EFFICIENCY
          type.endsWith("HELMET") ||
              type.endsWith("CHESTPLATE") ||
              type.endsWith("LEGGINGS") ||
              type.endsWith("BOOTS") ->
              "protection" to org.bukkit.enchantments.Enchantment.PROTECTION
          else -> null
        }
    if (mapping != null) {
      val targetLevel = levels[mapping.first] ?: 0
      if (targetLevel > 0 && targetLevel > item.getEnchantmentLevel(mapping.second)) {
        item.addUnsafeEnchantment(mapping.second, targetLevel)
      }
    }
  }
}

internal class BedWarsEquipment(
    private val plugin: OyasaiGamesPlugin,
    private val members: Map<UUID, BwMember>,
    private val currentFiles: () -> BedWarsFiles,
    private val lobbyItemKey: NamespacedKey,
    private val catalog: (String) -> BedWarsShopCatalog,
    private val setting: (BwMatch, String, Boolean) -> Boolean,
) {
  private val files
    get() = currentFiles()

  fun equipLobby(p: BwMember) {
    val player = p.player
    player.inventory.clear()
    val woolMat =
        p.selectedTeam?.let { name ->
          val color = team(p.match, name).color
          Material.matchMaterial("${color}_WOOL")
        } ?: Material.WHITE_WOOL
    val teamItem = ItemStack(woolMat)
    teamItem.editMeta { meta ->
      val label = p.selectedTeam?.let { "${teamColor(p.match, it)}$it §e(チーム変更)" } ?: "§aチーム選択"
      meta.displayName(
          LegacyComponentSerializer.legacySection()
              .deserialize(label)
              .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
      )
      meta.persistentDataContainer.set(lobbyItemKey, PersistentDataType.STRING, "team")
    }
    player.inventory.setItem(0, teamItem)
    val leaveItem = ItemStack(Material.RED_BED)
    leaveItem.editMeta { meta ->
      meta.displayName(
          Component.text("§c退出")
              .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
      )
      meta.persistentDataContainer.set(lobbyItemKey, PersistentDataType.STRING, "leave")
    }
    player.inventory.setItem(8, leaveItem)
  }

  private fun makeUnbreakable(item: ItemStack, enabled: Boolean) {
    if (enabled && BedWarsShop.isDurableGear(item.type.name)) {
      item.editMeta { it.isUnbreakable = true }
    }
  }

  private fun toolItemFromLadder(match: BwMatch, suffix: String, tier: Int): ItemStack? {
    if (tier <= 0) return null
    val shop = match.shop
    val defaultMaterial =
        when (suffix) {
          "_PICKAXE" ->
              listOf("WOODEN_PICKAXE", "IRON_PICKAXE", "GOLDEN_PICKAXE", "DIAMOND_PICKAXE")
                  .getOrNull(tier - 1)
          "_AXE" -> listOf("WOODEN_AXE", "STONE_AXE", "IRON_AXE", "DIAMOND_AXE").getOrNull(tier - 1)
          else -> null
        }
    val defaultEfficiency =
        when (suffix) {
          "_PICKAXE" -> listOf(1, 2, 3, 3).getOrNull(tier - 1) ?: 0
          "_AXE" -> listOf(1, 1, 2, 3).getOrNull(tier - 1) ?: 0
          else -> 0
        }
    val ladder =
        match.config.stores
            .firstOrNull { it.shop != "upgradeShop.yml" }
            ?.let { runCatching { BedWarsShop.toolLadder(catalog(it.shop), suffix) }.getOrNull() }
            .orEmpty()
    val entry = ladder.getOrNull((tier - 1).coerceAtMost((ladder.size - 1).coerceAtLeast(0)))
    val unbreakable = files.sba.getBoolean("disable-item-damage", true)
    return if (entry != null && shop != null) {
      shop.item(entry, "WHITE", unbreakable)
    } else if (defaultMaterial != null) {
      val material = Material.matchMaterial(defaultMaterial) ?: return null
      ItemStack(material).also { item ->
        if (defaultEfficiency > 0) {
          item.addUnsafeEnchantment(
              org.bukkit.enchantments.Enchantment.EFFICIENCY,
              defaultEfficiency,
          )
        }
        makeUnbreakable(item, unbreakable)
      }
    } else {
      null
    }
  }

  fun equip(p: BwMember) {
    val player = p.player
    player.inventory.clear()
    clearEffects(player)
    resetHealth(player)
    player.gameMode = GameMode.SURVIVAL
    val unbreakable = files.sba.getBoolean("disable-item-damage", true)
    val leatherColor = org.bukkit.DyeColor.valueOf(team(p.match, p.team).color).color
    val gear = p.match.gear.getOrPut(player.uniqueId) { BwPlayerGear() }
    var gaveSword = false
    for (material in
        gameStartMaterials(
            setting(p.match, "game-start-items", true),
            files.config.getStringList("gived-game-start-items"),
        )) {
      val item = ItemStack(Material.matchMaterial(material) ?: error("Invalid game start item"))
      val meta = item.itemMeta
      if (meta is org.bukkit.inventory.meta.LeatherArmorMeta) {
        meta.setColor(leatherColor)
        item.itemMeta = meta
      }
      makeUnbreakable(item, unbreakable)
      when {
        material.endsWith("HELMET") -> player.inventory.setHelmet(item)
        material.endsWith("CHESTPLATE") -> player.inventory.setChestplate(item)
        material.endsWith("LEGGINGS") -> player.inventory.setLeggings(item)
        material.endsWith("BOOTS") -> player.inventory.setBoots(item)
        material.endsWith("SWORD") -> {
          if (player.inventory.getItem(0) == null) player.inventory.setItem(0, item)
          else player.inventory.addItem(item)
          gaveSword = true
        }
        else -> player.inventory.addItem(item)
      }
    }
    // Always restore purchased armor tier (Hypixel permanent armor).
    gear.armorTier?.let { tier ->
      val leggingsMat = Material.matchMaterial("${tier}_LEGGINGS")
      val bootsMat = Material.matchMaterial("${tier}_BOOTS")
      if (leggingsMat != null) {
        player.inventory.setLeggings(
            ItemStack(leggingsMat).also { makeUnbreakable(it, unbreakable) }
        )
      }
      if (bootsMat != null) {
        player.inventory.setBoots(ItemStack(bootsMat).also { makeUnbreakable(it, unbreakable) })
      }
    }
    if (!gaveSword && setting(p.match, "game-start-items", true)) {
      val sword = ItemStack(Material.WOODEN_SWORD).also { makeUnbreakable(it, unbreakable) }
      if (player.inventory.getItem(0) == null) player.inventory.setItem(0, sword)
      else player.inventory.addItem(sword)
    }
    if (gear.hasShears) {
      player.inventory.addItem(ItemStack(Material.SHEARS).also { makeUnbreakable(it, unbreakable) })
    }
    toolItemFromLadder(p.match, "_PICKAXE", gear.pickaxeTier)?.let { player.inventory.addItem(it) }
    toolItemFromLadder(p.match, "_AXE", gear.axeTier)?.let { player.inventory.addItem(it) }
    p.protectedUntil =
        System.currentTimeMillis() +
            if (files.config.getBoolean("respawn.protection-enabled", true))
                files.config.getInt("respawn.protection-time", 3) * 1000L
            else 0L
    p.armorHidden = false
    applyUpgrades(p)
  }

  fun equipSpectator(p: BwMember) {
    p.player.inventory.clear()
    for (name in listOf("teleporter", "tracker")) {
      if (!files.sba.getBoolean("spectator.$name.enabled", true)) continue
      val material =
          Material.matchMaterial(
              files.sba.getString(
                  "spectator.$name.material",
                  if (name == "teleporter") "REPEATER" else "COMPASS",
              )!!
          ) ?: error("Invalid spectator material")
      val item = ItemStack(material)
      item.editMeta { meta ->
        meta.displayName(
            LegacyComponentSerializer.legacySection()
                .deserialize(
                    files.sba.getString("spectator.$name.name", "Players")!!.replace('&', '§')
                )
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
        )
        meta.persistentDataContainer.set(
            NamespacedKey(plugin, "bedwars_viewer"),
            PersistentDataType.STRING,
            name,
        )
      }
      p.player.inventory.setItem(
          files.sba
              .getInt("spectator.$name.slot", if (name == "teleporter") 0 else 4)
              .coerceIn(0, 8),
          item,
      )
    }
  }

  fun cleanupWoodenSword(p: BwMember) {
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (members[p.player.uniqueId] !== p || !combatReady(p)) return@Runnable
              val hasUpgrade =
                  (p.player.inventory.storageContents.filterNotNull() +
                          listOf(p.player.inventory.itemInOffHand))
                      .any {
                        val n = it.type.name
                        n.endsWith("_SWORD") && n != "WOODEN_SWORD"
                      }
              if (hasUpgrade) {
                p.player.inventory.storageContents.forEachIndexed { index, item ->
                  if (item?.type == Material.WOODEN_SWORD) p.player.inventory.setItem(index, null)
                }
                if (p.player.inventory.itemInOffHand.type == Material.WOODEN_SWORD) {
                  p.player.inventory.setItemInOffHand(null)
                }
                applyUpgrades(p)
              }
            },
        )
  }

  fun ensureWoodenSword(p: BwMember) {
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (members[p.player.uniqueId] !== p || !combatReady(p)) return@Runnable
              val hasSword =
                  p.player.inventory.storageContents.any {
                    it?.type?.name?.endsWith("_SWORD") == true
                  } || p.player.inventory.itemInOffHand.type.name.endsWith("_SWORD")
              if (!hasSword) {
                val sword =
                    ItemStack(Material.WOODEN_SWORD).also {
                      makeUnbreakable(it, files.sba.getBoolean("disable-item-damage", true))
                    }
                if (p.player.inventory.getItem(0) == null) p.player.inventory.setItem(0, sword)
                else p.player.inventory.addItem(sword)
                applyUpgrades(p)
              }
            },
        )
  }
}
