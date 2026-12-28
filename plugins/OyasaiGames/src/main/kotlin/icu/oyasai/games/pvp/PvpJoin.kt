package icu.oyasai.games.pvp

import icu.oyasai.games.wholeMoney
import java.util.Locale
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect

internal fun PvpModule.join(
    player: Player,
    arena: ArenaMatch,
    spectator: Boolean,
    requestedTeam: String?,
) {
  check(players[player.uniqueId] == null) { "先に /pa leave を実行してください" }
  check(!player.isDead && !player.isInsideVehicle) { "今は参加できません" }
  recover(player)
  check(!store.pending(player)) { "復元が未完了です" }
  val c = arena.config
  check(c.bool("general.enabled", true) && arena.phase !in setOf("ending", "failed")) {
    "アリーナは無効です"
  }
  if (!spectator) {
    check(
        arena.phase != "running" ||
            c.bool("join.allowDuringMatch") &&
                (!c.has("BattlefieldJoin") ||
                    (c.int("modules.battlefieldjoin.joinDuration", 30) <= 0 ||
                        arena.elapsed <= c.int("modules.battlefieldjoin.joinDuration", 30) ||
                        c.bool("join.allowRejoin") && player.uniqueId in arena.played))
    ) {
      "途中参加できません"
    }
    check(c.bool("join.allowRejoin") || player.uniqueId !in arena.played) { "この試合には再参加できません" }
    check(arena.rules.fighters[player.uniqueId.toString()]?.active != false) {
      "この試合ではすでに脱落しています"
    }
    val maximum = c.int("ready.maxPlayers")
    check(maximum == 0 || arena.members.values.count { !it.spectator } < maximum) { "満員です" }
  } else check(c.has("StandardSpectate")) { "観戦できません" }
  val team =
      if (!c.goal.teams) "free"
      else
          requestedTeam?.let { resolveName(it, c.teams) ?: error("チーム名が不正です") }
              ?: c.teams.minBy { t ->
                arena.members.values.count { !it.spectator && it.team == t }
              }
  check(
      spectator ||
          c.int("ready.maxTeam") == 0 ||
          arena.members.values.count { !it.spectator && it.team == team } < c.int("ready.maxTeam")
  ) {
    "チームが満員です"
  }
  val autoReady =
      autoReadyJoin(c.has("BattlefieldJoin"), c.has("StandardLounge"), c.has("QuickLounge"))
  val spawnKind =
      joinSpawnKind(
          arena.phase,
          c.has("BattlefieldJoin"),
          c.has("StandardLounge"),
          c.has("QuickLounge"),
      )
  val location =
      if (spectator) c.spawns["spectator"] ?: error("観戦地点がありません")
      else if (arena.phase == "running" && autoReady && arena.after)
          c.spawns["after"] ?: error("AfterMatch spawn is missing")
      else c.spawn(team, spawnKind)
  val target = location.location()
  val targetGameMode =
      if (spectator) GameMode.SPECTATOR
      else
          runCatching {
                GameMode.valueOf(c.text("general.gamemode", "SURVIVAL").uppercase(Locale.ROOT))
              }
              .getOrElse { error("general.gamemode が不正です") }
  val fee =
      if (!spectator && (c.has("Economy") || c.has("EconomyRefund")))
          c.yaml.wholeMoney("modules.economy.conditions.entryFee")
      else 0L
  if (
      fee > 0 ||
          (c.has("Economy") || c.has("EconomyRefund")) &&
              listOf("kill", "win", "death").any {
                c.yaml.wholeMoney("modules.economy.reward.$it") > 0
              }
  )
      check(economy != null) { "OyasaiEconomy economy が必要です" }
  // Validate kits and autoReady requirements before touching the original inventory or charging
  // fees.
  val auto = c.text("ready.autoClass", "none")
  val kit = resolveName(autoClass(auto, team), c.classes)
  kit?.let { validateKit(c, it) }
  if (autoReady && !spectator) {
    check(kit != null) { "QuickLounge の autoClass がありません" }
  }
  store.capture(player)
  val member = Participant(player, arena, team, spectator, player.scoreboard)
  arena.members[player.uniqueId] = member
  players[player.uniqueId] = member
  try {
    member.charge = economy?.charge(player, fee)
    check(player.teleport(target)) { "テレポートできませんでした" }
    player.inventory.clear()
    player.setItemOnCursor(null)
    player.activePotionEffects.forEach { player.removePotionEffect(it.type) }
    player.allowFlight = false
    player.isFlying = false
    player.fireTicks = 0
    player.fallDistance = 0f
    player.gameMode = targetGameMode
    if (kit != null && !spectator) chooseClass(member, kit)
    resetHealth(member)
    if (autoReady && !spectator) {
      member.ready = true
    }
    if (arena.phase == "running" && member.ready && !spectator) {
      enterMatch(member)
      if (arena.after) arena.rules.fighters[player.uniqueId.toString()]?.lives = 1
    }
    player.sendMessage(
        if (spectator) "観戦を開始しました。/pa leave で戻ります。"
        else c.text("msg.lounge", "/pa class <kit> と /pa ready で準備してください")
    )
    announce(arena, "join", "${player.name} joined ${c.name}")
    tryCountdown(arena)
  } catch (e: Exception) {
    leave(player, "old")
    economy?.refund(member.charge)
    throw e
  }
}

private fun PvpModule.validateKit(c: ArenaConfig, kit: String) {
  for (part in listOf("items", "armor", "offhand")) PvpItems.list(
      c.yaml.getList("classitems.$kit.$part") ?: emptyList<Any>()
  )
}

internal fun PvpModule.chooseClass(p: Participant, input: String) {
  check(!p.spectator) { "観戦中です" }
  val c = p.arena.config
  val kit = resolveName(input, c.classes) ?: error("クラスが見つからないか曖昧です")
  check(!p.fighting || c.bool("uses.ingameClassSwitch")) { "試合中は変更できません" }
  if (p.fighting && c.bool("general.classSwitchAfterRespawn")) {
    if (p.nextKit == kit) {
      p.player.sendMessage("すでに次のリスポーン先として選択済みです: $kit")
      return
    }
    if (p.kit == kit) {
      p.nextKit = null
      p.player.sendMessage("クラス変更をキャンセルしました: $kit")
      return
    }
  } else if (p.kit == kit && p.nextKit == null) {
    p.player.sendMessage("すでにクラス $kit を選択済みです。")
    return
  }
  if (c.has("BetterClasses")) {
    val path = "modules.betterclasses.$kit"
    check(p.player.level >= c.int("$path.neededEXPLevel")) { "経験値が不足しています" }
    val globalMax = c.int("$path.maxGlobalPlayers", -1)
    val teamMax = c.int("$path.maxTeamPlayers", -1)
    check(globalMax < 0 || p.arena.members.values.count { it !== p && it.kit == kit } < globalMax) {
      "このクラスは人数上限です"
    }
    check(
        teamMax < 0 ||
            p.arena.members.values.count { it !== p && it.team == p.team && it.kit == kit } <
                teamMax
    ) {
      "チーム内のこのクラスは人数上限です"
    }
    val switches = c.int("modules.betterclasses.maxPlayerSwitches", -1)
    check(switches < 0 || p.switches < switches) { "クラス変更上限です" }
  }
  validateKit(c, kit)
  p.switches++
  if (p.fighting && c.bool("general.classSwitchAfterRespawn")) {
    p.nextKit = kit
    p.player.sendMessage("次のリスポーンからクラス: $kit")
    return
  }
  p.nextKit = null
  p.kit = kit
  equip(p)
  p.player.sendMessage("クラス: $kit")
}

internal fun PvpModule.equip(p: Participant, respawn: Boolean = false) {
  if (respawn && p.nextKit != null) {
    p.kit = p.nextKit
    p.nextKit = null
  }
  val c = p.arena.config
  val kit = p.kit ?: error("クラス未選択です")
  val player = p.player
  // Resolve and validate everything before clearing the player's inventory.
  val chest =
      c.yaml.getString("classchests.$kit")?.let {
        Point.parse(it).location().block.state as? org.bukkit.block.Container
            ?: error("Class chest is unavailable")
      }
  val chestContents = chest?.inventory?.contents
  if (chestContents != null) {
    check(chestContents.size >= 5) { "Class chest requires at least 5 slots" }
  }
  val items =
      chestContents?.dropLast(5)
          ?: PvpItems.list(c.yaml.getList("classitems.$kit.items") ?: emptyList<Any>())
  val armorItems =
      chestContents?.takeLast(4)?.filterNotNull()
          ?: PvpItems.list(c.yaml.getList("classitems.$kit.armor") ?: emptyList<Any>())
  val offhand =
      if (chestContents != null) chestContents[chestContents.size - 5]
      else
          PvpItems.list(c.yaml.getList("classitems.$kit.offhand") ?: emptyList<Any>()).firstOrNull()
  val woolMaterial =
      if (c.bool("uses.woolHead")) {
        val colorName = c.text("teams.${p.team}", "WHITE").trim().uppercase(Locale.ROOT)
        Material.matchMaterial("${colorName}_WOOL") ?: Material.WHITE_WOOL
      } else null
  val permEffects =
      if (c.has("BetterClasses")) {
        c.yaml.getConfigurationSection("modules.betterclasses.$kit.permEffects")?.let { effects ->
          effects.getKeys(false).map { name ->
            val normalizedName = if (name == "SLOW") "SLOWNESS" else name
            val effect =
                NamespacedKey.fromString(normalizedName.lowercase(Locale.ROOT))
                    ?.let(Registry.MOB_EFFECT::get) ?: error("Unknown class effect")
            PotionEffect(
                effect,
                PotionEffect.INFINITE_DURATION,
                (effects.getInt(name) - 1).coerceAtLeast(0),
            )
          }
        } ?: emptyList()
      } else emptyList()

  player.inventory.clear()
  items.take(36).forEachIndexed { i, item -> player.inventory.setItem(i, item?.clone()) }
  armorItems.forEach { item ->
    val slot = PvpItems.armorSlot(item.type) ?: return@forEach
    var armor = item.clone()
    if (
        c.has("BetterGears") &&
            c.bool("modules.bettergears.${listOf("foot", "leg", "chest", "head")[slot]}", true)
    ) {
      val path = "modules.bettergears.colors.${p.team}"
      val color =
          if (c.yaml.contains(path))
              Color.fromRGB(c.int("$path.RED"), c.int("$path.GREEN"), c.int("$path.BLUE"))
          else if (!c.goal.teams)
              Color.fromRGB((0..255).random(), (0..255).random(), (0..255).random())
          else if (p.team.equals("red", true)) Color.RED else Color.BLUE
      if (armor.itemMeta is org.bukkit.inventory.meta.LeatherArmorMeta)
          armor = PvpItems.color(armor, color)
      else if (!c.bool("modules.bettergears.onlyifleather", true)) {
        val replacement =
            ItemStack(
                Material.valueOf(
                    "LEATHER_${listOf("BOOTS", "LEGGINGS", "CHESTPLATE", "HELMET")[slot]}"
                )
            )
        val meta = armor.itemMeta
        replacement.itemMeta = meta
        armor = PvpItems.color(replacement, color)
      }
    }
    player.inventory.setItem(36 + slot, armor)
  }
  if (woolMaterial != null) player.inventory.setHelmet(ItemStack(woolMaterial))
  player.inventory.setItemInOffHand(offhand?.clone() ?: ItemStack(Material.AIR))
  player.activePotionEffects.forEach { player.removePotionEffect(it.type) }
  permEffects.forEach { player.addPotionEffect(it) }
  // Force client sync so offhand items (especially shields) render immediately after
  // inventory clear / teleport / respawn transitions.
  player.updateInventory()
  Bukkit.getScheduler()
      .runTaskLater(
          plugin,
          Runnable {
            if (player.isOnline && players[player.uniqueId] === p) player.updateInventory()
          },
          1L,
      )
}

internal fun PvpModule.resetHealth(p: Participant) {
  val c = p.arena.config
  val player = p.player
  if (c.number("player.maxhealth", -1.0) > 0)
      player.getAttribute(Attribute.MAX_HEALTH)!!.baseValue = c.number("player.maxhealth")
  val maximum = player.getAttribute(Attribute.MAX_HEALTH)!!.value
  player.health =
      c.number("player.health", -1.0).takeIf { it > 0 }?.coerceAtMost(maximum) ?: maximum
  player.isCollidable = c.bool("player.collision", true)
  player.foodLevel = c.int("player.foodLevel", 20)
  player.saturation = c.number("player.saturation", 20.0).toFloat()
  player.exhaustion = c.number("player.exhaustion").toFloat()
  player.fireTicks = 0
  player.fallDistance = 0f
  player.noDamageTicks = 0
  player.arrowsInBody = 0
  player.absorptionAmount = 0.0
  player.remainingAir = player.maximumAir
  player.freezeTicks = 0
  p.lastAttacker = null
  p.lastHit = 0
  p.protectedUntil = System.currentTimeMillis() + c.int("time.teleportProtect", 3) * 1000L
}
