package icu.oyasai.games.bedwars

import java.util.UUID
import org.bukkit.*
import org.bukkit.entity.*
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

internal class BedWarsTeamShop(
    private val members: Map<UUID, BwMember>,
    private val currentFiles: () -> BedWarsFiles,
    private val catalog: (String) -> BedWarsShopCatalog,
) {
  private val files
    get() = currentFiles()

  private fun nearStore(p: BwMember, upgrades: Boolean, name: String): Boolean {
    val playerLoc = p.player.location
    return p.match.config.stores.any { store ->
      val matchesType =
          store.shop == name ||
              (if (upgrades) store.shop == "upgradeShop.yml" else store.shop != "upgradeShop.yml")
      if (!matchesType) return@any false
      val loc = store.point.location()
      loc.world == playerLoc.world && loc.distanceSquared(playerLoc) <= 36.0
    }
  }

  fun openShop(
      player: Player,
      upgrades: Boolean,
      name: String = if (upgrades) "upgradeShop.yml" else "shop.yml",
  ) {
    val p = members[player.uniqueId] ?: error("試合に参加してください")
    check(combatReady(p)) { "今は購入できません" }
    check(nearStore(p, upgrades, name)) { "ショップの近くでのみ利用できます" }
    val shopCatalog = catalog(name)
    val unbreakable = files.sba.getBoolean("disable-item-damage", true)
    p.match.shop!!.open(
        player,
        shopCatalog,
        team(p.match, p.team).color,
        { members[player.uniqueId] === p && combatReady(p) && nearStore(p, upgrades, name) },
        { _, entry -> buyUpgrade(p, entry) },
        { _, _ -> applyUpgrades(p) },
        upgrades,
        quote = { _, entry -> quote(p, entry, upgrades) },
        replaceSword = files.sba.getBoolean("replace-sword-on-upgrade", true),
        extraHeld = { who ->
          val gear = p.match.gear[who.uniqueId]
          if (gear == null) emptyList()
          else
              buildList {
                gear.armorTier?.let {
                  add("${it}_BOOTS")
                  add("${it}_LEGGINGS")
                }
                if (gear.hasShears) add("SHEARS")
                if (gear.pickaxeTier > 0) {
                  BedWarsShop.toolLadder(shopCatalog, "_PICKAXE")
                      .getOrNull(gear.pickaxeTier - 1)
                      ?.materialName
                      ?.let(::add)
                }
                if (gear.axeTier > 0) {
                  BedWarsShop.toolLadder(shopCatalog, "_AXE")
                      .getOrNull(gear.axeTier - 1)
                      ?.materialName
                      ?.let(::add)
                }
              }
        },
        unbreakable = unbreakable,
        purchasedEntry = { who, _, item ->
          val gear = p.match.gear.getOrPut(who.uniqueId) { BwPlayerGear() }
          val typeName = item.type.name
          when {
            typeName.endsWith("_BOOTS") -> {
              gear.armorTier = typeName.removeSuffix("_BOOTS")
              if (p.armorHidden) sendArmorVisibility(p, true)
            }
            typeName == "SHEARS" -> {
              gear.hasShears = true
            }
            typeName.endsWith("_PICKAXE") -> {
              val ladder = BedWarsShop.toolLadder(shopCatalog, "_PICKAXE")
              val idx = ladder.indexOfFirst {
                it.materialName == typeName
              }
              if (idx >= 0) gear.pickaxeTier = maxOf(gear.pickaxeTier, idx + 1)
              else gear.pickaxeTier = maxOf(gear.pickaxeTier, 1)
            }
            typeName.endsWith("_AXE") -> {
              val ladder = BedWarsShop.toolLadder(shopCatalog, "_AXE")
              val idx = ladder.indexOfFirst {
                it.materialName == typeName
              }
              if (idx >= 0) gear.axeTier = maxOf(gear.axeTier, idx + 1)
              else gear.axeTier = maxOf(gear.axeTier, 1)
            }
          }
          applyUpgrades(p)
        },
    )
  }

  private fun quote(p: BwMember, entry: BedWarsShopEntry, upgrades: Boolean): BedWarsPrice? {
    if (!upgrades) return entry.price
    val kind = entry.property
    if (kind in setOf("trap", "blindtrap", "minertrap")) {
      return trapPrice(p.match.traps[p.team]?.size ?: 0, entry.price?.resource ?: "diamond")
    }
    val current = p.match.upgrades[p.team]?.get(kind) ?: 0
    if (kind == "healpool" && current > 0) return null
    if (kind == "forge") {
      val property = entry.properties.firstOrNull().orEmpty()
      val increment = (property["add-levels"] as? Number)?.toDouble() ?: 0.5
      val max = (property["max-level"] as? Number)?.toDouble() ?: 3.0
      if (!forgeAvailable(current, increment, max)) return null
    }
    return upgradePrice(kind, current, entry.price, files.sba)
  }

  private fun buyUpgrade(p: BwMember, entry: BedWarsShopEntry): Boolean {
    if (!combatReady(p)) return false
    val kind = entry.property
    val levels = p.match.upgrades.getOrPut(p.team) { linkedMapOf() }
    val current = levels[kind] ?: 0
    val notification: String
    when (kind) {
      "protection",
      "sharpness",
      "efficiency" -> {
        val label = kind.replaceFirstChar { it.uppercaseChar() }
        if (
            current >=
                files.sba.getInt(
                    "upgrades.limit.$label",
                    if (kind == "sharpness") 1 else if (kind == "efficiency") 2 else 4,
                )
        )
            return false
        levels[kind] = current + 1
        p.match.members.values
            .filter { it.team == p.team && combatReady(it) }
            .forEach { applyUpgrades(it) }
        val jaLabel =
            when (kind) {
              "sharpness" -> "シャープネス"
              "protection" -> "防護"
              else -> "採掘速度上昇"
            }
        notification = "$jaLabel Lv.${current + 1}"
      }
      "forge" -> {
        val property = entry.properties.firstOrNull().orEmpty()
        val increment = (property["add-levels"] as? Number)?.toDouble() ?: 0.5
        val max = (property["max-level"] as? Number)?.toDouble() ?: 3.0
        if (!forgeAvailable(current, increment, max)) return false
        levels[kind] = current + 1
        notification = "フォージ Lv.${current + 1}"
      }
      "healpool" -> {
        if (current > 0) return false
        levels[kind] = 1
        notification = "ヒールプール"
      }
      "blindtrap",
      "minertrap",
      "trap" -> {
        val queue = p.match.traps.getOrPut(p.team) { mutableListOf() }
        if (queue.size >= 3) return false
        if (kind == "trap") trapEffects(entry) // Validate before queuing/debit commit.
        queue.add(entry)
        notification =
            when (kind) {
              "blindtrap" -> "盲目トラップ"
              "minertrap" -> "採掘疲労トラップ"
              else -> "トラップ"
            }
      }
      else -> return false
    }
    p.match.members.values
        .filter { it.team == p.team }
        .forEach { member ->
          member.player.sendMessage("§a${p.player.name} §eが §6$notification §eを購入しました！")
          member.player.playSound(member.player.location, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f)
        }
    return true
  }

  private fun trapEffects(entry: BedWarsShopEntry): List<PotionEffect> {
    val raw = entry.properties.firstOrNull()?.get("effects") as? List<*> ?: emptyList<Any>()
    return raw.map { effect ->
      val data = effect as? Map<*, *> ?: error("Invalid trap effect")
      val type =
          Registry.EFFECT.get(
              NamespacedKey.minecraft(data["type"].toString().lowercase(java.util.Locale.ROOT))
          ) ?: error("Invalid trap potion")
      PotionEffect(
          type,
          (data["duration"] as? Number)?.toInt() ?: error("Trap duration missing"),
          ((data["level"] as? Number)?.toInt() ?: 1) - 1,
      )
    }
  }

  fun traps(match: BwMatch) {
    val range = files.sba.getDouble("upgrades.trap-detection-range", 7.0)
    for ((teamName, queue) in match.traps) {
      if (match.elapsed < (match.trapCooldownUntil[teamName] ?: 0.0)) continue
      if (match.rules.fighters.values.none { it.team == teamName && it.active }) continue
      val trap = queue.firstOrNull() ?: continue
      val intruder =
          match.members.values.firstOrNull {
            combatReady(it) &&
                it.team != teamName &&
                match.elapsed >= it.trapImmuneUntil &&
                it.player.location.distanceSquared(team(match, teamName).bed.location()) <=
                    range * range
          } ?: continue
      if (intruder.player.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
        intruder.player.removePotionEffect(PotionEffectType.INVISIBILITY)
        updateInvisibilityArmor(intruder)
        intruder.player.sendMessage("§cトラップにかかり透明化が解除されました！")
      }
      val effects =
          when (trap.property) {
            "blindtrap" -> listOf(PotionEffect(PotionEffectType.BLINDNESS, 160, 0))
            "minertrap" -> listOf(PotionEffect(PotionEffectType.MINING_FATIGUE, 200, 0))
            else -> trapEffects(trap)
          }
      val targetTeam = trap.properties.firstOrNull()?.get("target") == "team"
      if (targetTeam)
          match.members.values
              .filter { it.team == teamName && combatReady(it) }
              .forEach { it.player.addPotionEffects(effects) }
      else intruder.player.addPotionEffects(effects)
      queue.removeAt(0)
      match.trapCooldownUntil[teamName] = match.elapsed + 20.0
      match.members.values
          .filter { it.team == teamName }
          .forEach {
            it.player.sendMessage("§c§l罠が作動しました！敵が基地に侵入しています！")
            sendTitle(it.player, "§c§lTRAP TRIGGERED!", "§e敵が基地に侵入しました", 2000L)
            it.player.playSound(it.player.location, Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1f)
          }
    }
  }
}
