package icu.oyasai.games.tntrun

import icu.oyasai.games.pvp.saveYaml
import icu.oyasai.games.wholeMoney
import java.io.File
import java.util.UUID
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.event.block.*
import org.bukkit.event.entity.*
import org.bukkit.event.inventory.*
import org.bukkit.event.player.*
import org.bukkit.inventory.ItemStack

internal fun TntrunModule.join(player: Player, a: RunMatch) {
  check(player.hasPermission("tntrun.join")) { "権限がありません" }
  check(player.uniqueId !in players && !player.isDead && !player.isInsideVehicle) { "今は参加できません" }
  check(a.rules.phase in listOf(Phase.WAITING, Phase.COUNTDOWN)) { "この試合には参加できません" }
  check(a.rules.active.size < a.config.maximum) { "満員です" }
  check(!bankHasUncertainty(player.uniqueId)) { "取引の照合が必要です" }
  if (a.config.yaml.wholeMoney("reward.money") > 0)
      check(bank != null) { "OyasaiEconomy economy が必要です" }
  recover(player)
  check(player.isOnline && !store.pending(player))
  val location = a.config.location()
  data.enlist(player.uniqueId, player.name)
  store.capture(player)
  val p = RunMember(player, a, player.scoreboard)
  players[player.uniqueId] = p
  a.members[player.uniqueId] = p
  a.rules.active.add(player.uniqueId)
  try {
    teleport(player, location)
    check(
        enabled && players[player.uniqueId] === p && arenas[a.config.name] === a && !legacyEnabled()
    ) {
      "TNTRun participation was interrupted"
    }
    player.inventory.clear()
    player.setItemOnCursor(null)
    player.activePotionEffects.forEach { player.removePotionEffect(it.type) }
    player.isFlying = false
    player.allowFlight = false
    player.fireTicks = 0
    player.fallDistance = 0f
    player.gameMode = GameMode.valueOf(global.getString("gamemode", "SURVIVAL")!!)
    if (global.getBoolean("onjoin.fillhunger", true)) player.foodLevel = 20
    if (global.getBoolean("onjoin.fillhealth"))
        player.health = player.getAttribute(Attribute.MAX_HEALTH)!!.value
    player.isCollidable = !global.getBoolean("disablecollisions")
    waitingItems(player)
    title(player, "join", mapOf("PLAYER" to player.name))
    player.sendMessage("TNTRun に参加しました。/tntrun leave で退出します。")
  } catch (e: Exception) {
    safelyLeave(p, false)
    throw e
  }
}

internal fun TntrunModule.joinGroup(player: Player, a: RunMatch) {
  val leader = parties.leader(player.uniqueId)
  if (!global.getBoolean("parties.enabled", true) || leader == null) {
    join(player, a)
    return
  }
  check(leader == player.uniqueId) { "パーティーのリーダーから参加してください" }
  val group = parties.members(leader).map { Bukkit.getPlayer(it) ?: error("パーティーにオフラインのメンバーがいます") }
  check(a.rules.active.size + group.size <= a.config.maximum) { "パーティー全員が入れる空きがありません" }
  check(group.all { it.uniqueId !in players && it.hasPermission("tntrun.join") })
  val joined = mutableListOf<RunMember>()
  try {
    group.forEach {
      join(it, a)
      joined.add(players[it.uniqueId]!!)
    }
  } catch (e: Exception) {
    joined.forEach { safelyLeave(it, false) }
    throw e
  }
}

internal fun TntrunModule.partyCommand(player: Player, args: List<String>) {
  check(global.getBoolean("parties.enabled", true) && player.hasPermission("tntrun.party"))
  val action = args.firstOrNull()?.lowercase() ?: "info"
  val target =
      args.getOrNull(1)?.let {
        Bukkit.getOnlinePlayers().filter { p -> p.name.equals(it, true) }.singleOrNull()
      }
  val id = player.uniqueId
  when (action) {
    "create" -> parties.create(id)
    "leave" -> parties.leave(id)
    "info" -> {
      player.sendMessage(
          parties.members(parties.leader(id) ?: id).joinToString {
            Bukkit.getPlayer(it)?.name ?: "offline"
          }
      )
      return
    }
    "invite" -> {
      check(target != null)
      parties.invite(id, target.uniqueId)
      target.sendMessage("${player.name} のパーティー: /tntrun party accept ${player.name} または decline")
    }
    "accept" -> {
      check(target != null)
      parties.accept(id, target.uniqueId)
    }
    "decline" -> {
      check(target != null)
      parties.decline(id, target.uniqueId)
    }
    "kick" -> {
      check(target != null)
      parties.kick(id, target.uniqueId)
    }
    "unkick" -> {
      check(target != null)
      parties.unkick(id, target.uniqueId)
    }
    else -> error("/tntrun party create|invite|accept|decline|kick|unkick|leave|info")
  }
  player.sendMessage("TNTRun パーティーを更新しました。")
}

internal fun TntrunModule.bankHasUncertainty(id: UUID) =
    bank?.hasUncertain(id) == true ||
        File(folder, "purchases").listFiles()?.any {
          it.extension == "yml" && readYaml(it).getString("player") == id.toString()
        } == true

internal fun TntrunModule.waitingItems(player: Player) {
  for (key in listOf("vote", "info", "shop", "stats", "leave")) giveItem(player, key)
}

internal fun TntrunModule.giveItem(player: Player, key: String) {
  if (!global.getBoolean("items.$key.use", true)) return
  val defaults =
      mapOf(
          "vote" to Material.DIAMOND,
          "info" to Material.EMERALD,
          "shop" to Material.NETHER_STAR,
          "stats" to Material.REDSTONE,
          "leave" to Material.GREEN_BED,
          "tracker" to Material.COMPASS,
      )
  val slots =
      mapOf("vote" to 0, "info" to 1, "shop" to 2, "stats" to 3, "leave" to 8, "tracker" to 5)
  val material =
      global.getString("items.$key.material")?.let(Material::matchMaterial) ?: defaults[key]!!
  val item = ItemStack(material)
  item.itemMeta =
      item.itemMeta.also {
        it.displayName(itemText(colour(global.getString("items.$key.name", key)!!)))
      }
  player.inventory.setItem(global.getInt("items.$key.slot", slots[key]!!).coerceIn(0, 8), item)
}

internal fun TntrunModule.vote(p: RunMember) {
  check(!p.spectator && p.match.rules.phase in listOf(Phase.WAITING, Phase.COUNTDOWN)) {
    "今は投票できません"
  }
  p.match.votes.add(p.player.uniqueId)
  p.player.sendMessage(
      "開始投票 ${p.match.votes.size}/${votesRequired(p.match.config.minimum,p.match.config.votePercent)}"
  )
}

internal fun TntrunModule.leave(p: RunMember, useLobby: Boolean = true) {
  if (players[p.player.uniqueId] !== p) {
    recover(p.player)
    return
  }
  val a = p.match
  if (a.rules.phase == Phase.RUNNING && !p.spectator && p.player.uniqueId in a.rules.active)
      a.places.getOrPut(a.rules.active.size) { mutableListOf() }.add(p.player.name)
  a.rules.remove(listOf(p.player.uniqueId))
  a.votes.remove(p.player.uniqueId)
  a.members.remove(p.player.uniqueId)
  players.remove(p.player.uniqueId)
  a.bar?.removePlayer(p.player)
  p.player.scoreboard = p.board
  if (useLobby && a.config.yaml.getString("teleportto") == "LOBBY") {
    try {
      val lobby = readYaml(File(folder, "lobby.yml"))
      val world =
          lobby.getString("lobby.world")?.let(Bukkit::getWorld)
              ?: error("Lobby world is unavailable")
      val v = vector(lobby, "lobby.vector")
      val y = readYaml(store.file(p.player))
      y.set(
          "location",
          Location(
              world,
              v.x,
              v.y,
              v.z,
              lobby.getDouble("lobby.yaw").toFloat(),
              lobby.getDouble("lobby.pitch").toFloat(),
          ),
      )
      saveYaml(store.file(p.player), y)
    } catch (e: Exception) {
      recover(p.player)
      throw e
    }
  }
  recover(p.player)
}

internal fun TntrunModule.safelyLeave(p: RunMember, useLobby: Boolean = true) {
  runCatching { leave(p, useLobby) }
      .onFailure {
        recover(p.player)
        if (store.pending(p.player)) {
          plugin.logger.warning("TNTRun leave recovery is pending")
          if (p.player.isOnline) p.player.kick(Component.text("TNTRun の復元が未完了です。管理者に連絡してください。"))
        }
      }
}
