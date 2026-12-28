package icu.oyasai.games.bedwars

import java.util.UUID
import org.bukkit.*
import org.bukkit.command.*
import org.bukkit.entity.*

internal class BedWarsCommands(
    private val currentEnabled: () -> Boolean,
    private val matches: Map<String, BwMatch>,
    private val members: Map<UUID, BwMember>,
    private val currentFiles: () -> BedWarsFiles,
    private val currentStats: () -> BedWarsStats,
    private val currentDisplay: () -> BedWarsDisplay,
    private val currentParty: () -> BedWarsParty,
    private val commandJoin: (Player, String) -> Unit,
    private val commandLeave: (Player) -> Unit,
    private val commandRejoin: (Player) -> Unit,
    private val equipLobby: (BwMember) -> Unit,
    private val openShop: (Player, Boolean) -> Unit,
) : TabExecutor {
  private val enabled
    get() = currentEnabled()

  private val files
    get() = currentFiles()

  private val stats
    get() = currentStats()

  private val display
    get() = currentDisplay()

  private val party
    get() = currentParty()

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!enabled) {
      sender.sendMessage("BedWars は無効です。")
      return true
    }
    try {
      check(sender.hasPermission("oyasaigames.bedwars.use")) { "権限がありません" }
      if (command.name == "bwparty") {
        partyCommand(sender as? Player ?: error("プレイヤー専用です"), args)
        return true
      }
      if (command.name == "shout") {
        shout(sender as? Player ?: error("プレイヤー専用です"), args.joinToString(" "))
        return true
      }
      when (args.firstOrNull()?.lowercase()) {
        "list" ->
            matches.values.forEach {
              sender.sendMessage(
                  "${it.config.name}: ${it.phase} ${it.members.size}/${it.config.maxPlayers}"
              )
            }
        "stats" -> {
          val player = sender as? Player ?: error("プレイヤー専用です")
          sender.sendMessage(stats.get(player.uniqueId).toString())
        }
        "leaderboard" ->
            stats.leaderboard(BedWarsStat.SCORE, 10).forEachIndexed { index, row ->
              sender.sendMessage("${index + 1}. ${row.name}: ${row.value}")
            }
        else -> {
          val player = sender as? Player ?: error("プレイヤー専用です")
          when (args.firstOrNull()?.lowercase()) {
            "join" ->
                if (args.size > 1) commandJoin(player, args[1])
                else display.openModes(player, views())
            "leave" -> commandLeave(player)
            "rejoin" -> commandRejoin(player)
            "gui" ->
                if (args.size > 1) display.openMode(player, args[1], views())
                else display.openModes(player, views())
            "shop" -> openShop(player, false)
            "upgrades" -> openShop(player, true)
            "team" -> {
              val p = members[player.uniqueId] ?: error("試合に参加してください")
              check(!p.spectator && p.match.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN)) {
                "試合開始後はチームを変更できません"
              }
              if (args.size > 1) selectLobbyTeam(p, args[1]) else openTeamSelector(p)
            }
            else -> {
              player.sendMessage(
                  "/bw join <arena> | team [name] | leave | rejoin | list | stats | leaderboard"
              )
              display.openModes(player, views())
            }
          }
        }
      }
    } catch (e: Exception) {
      sender.sendMessage("BedWars: ${e.message ?: e.javaClass.simpleName}")
    }
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> =
      when (command.name.lowercase()) {
        "bwparty" ->
            (if (args.size == 1) listOf("invite", "accept", "leave", "kick", "disband")
                else if (args[0].lowercase() in setOf("invite", "accept", "kick"))
                    Bukkit.getOnlinePlayers().map { it.name }
                else emptyList())
                .filter { it.startsWith(args.lastOrNull().orEmpty(), true) }
        "shout" -> emptyList()
        else ->
            (if (args.size == 1)
                    listOf(
                        "join",
                        "leave",
                        "rejoin",
                        "team",
                        "list",
                        "stats",
                        "leaderboard",
                        "gui",
                        "shop",
                        "upgrades",
                    )
                else if (args[0].equals("join", true)) matches.keys.toList()
                else if (args[0].equals("gui", true)) listOf("solo", "double", "triples", "squads")
                else if (args[0].equals("team", true) && sender is Player)
                    members[sender.uniqueId]?.match?.config?.teams?.map { it.name }.orEmpty()
                else emptyList())
                .filter { it.startsWith(args.lastOrNull().orEmpty(), true) }
      }

  private fun views(): List<ArenaView> {
    check(files.sba.getBoolean("games-inventory.enabled", true)) { "参加 GUI は無効です" }
    return matches.values.map {
      ArenaView(
          it.config.name,
          it.config.teams.maxOf { t -> t.maxPlayers },
          it.members.values.count { p -> !p.spectator },
          it.config.maxPlayers,
          it.phase in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN),
      )
    }
  }

  private fun partyCommand(player: Player, args: Array<out String>) {
    fun target() =
        Bukkit.getPlayerExact(args.getOrNull(1) ?: error("プレイヤー名を指定してください"))
            ?: error("オンラインのプレイヤーを指定してください")
    when (args.firstOrNull()?.lowercase()) {
      "invite" -> {
        val who = target()
        party.invite(player.uniqueId, who.uniqueId)
        who.sendMessage("${player.name} から BedWars パーティー招待。/bwparty accept ${player.name}")
      }
      "accept" -> {
        party.accept(player.uniqueId, target().uniqueId)
        player.sendMessage("パーティーに参加しました。")
      }
      "leave" -> {
        party.leave(player.uniqueId)
        player.sendMessage("パーティーから退出しました。")
      }
      "kick" -> party.kick(player.uniqueId, target().uniqueId)
      "disband" -> party.disband(player.uniqueId)
      else ->
          player.sendMessage(
              "/bwparty invite <player> | accept <leader> | leave | kick <player> | disband"
          )
    }
  }

  fun shout(player: Player, message: String) {
    val p = members[player.uniqueId] ?: error("試合に参加してください")
    check(message.isNotBlank()) { "メッセージを入力してください" }
    val session = p.match.chatSession
    if (session != null) {
      val color = if (p.spectator || p.team.isEmpty()) "§7" else teamColor(p.match, p.team)
      session.shout(player, color, message)
    } else {
      val color = if (p.spectator || p.team.isEmpty()) "§7" else teamColor(p.match, p.team)
      broadcast(p.match, "§6[ALL] $color${player.name}§f: $message")
    }
  }

  private fun selectLobbyTeam(p: BwMember, rawName: String?) {
    if (rawName == null || rawName.equals("auto", true) || rawName.equals("random", true)) {
      p.selectedTeam = null
      p.player.sendMessage("§eチーム選択を §7おまかせ（自動） §eに変更しました。")
      equipLobby(p)
      return
    }
    val resolved =
        resolveBwName(rawName, p.match.config.teams.map { it.name }) ?: error("指定されたチームが見つかりません")
    val info = team(p.match, resolved)
    val chosenCount =
        p.match.members.values.count { !it.spectator && it !== p && it.selectedTeam == resolved }
    check(chosenCount < info.maxPlayers) { "そのチームは満員です" }
    p.selectedTeam = resolved
    p.player.sendMessage("§eチーム希望を ${teamColor(p.match, resolved)}$resolved §eに設定しました。")
    equipLobby(p)
  }

  fun openTeamSelector(p: BwMember) {
    val views =
        p.match.config.teams.map { t ->
          val count = p.match.members.values.count { !it.spectator && it.selectedTeam == t.name }
          TeamChoiceView(t.name, t.color, teamColor(p.match, t.name), count, t.maxPlayers)
        }
    display.openTeamSelector(p.player, views, p.selectedTeam) { who, selected ->
      val current = members[who.uniqueId] ?: return@openTeamSelector
      if (current.match.phase !in setOf(BwPhase.WAITING, BwPhase.COUNTDOWN)) return@openTeamSelector
      runCatching { selectLobbyTeam(current, selected) }
          .onFailure { who.sendMessage("BedWars: ${it.message}") }
    }
  }
}
