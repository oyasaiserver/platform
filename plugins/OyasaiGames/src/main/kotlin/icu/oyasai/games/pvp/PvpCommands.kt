package icu.oyasai.games.pvp

import icu.oyasai.games.wholeMoney
import java.io.File
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

internal fun PvpModule.execute(sender: CommandSender, original: List<String>) {
  val action = original.firstOrNull()?.lowercase() ?: "help"
  if (action == "list") {
    sender.sendMessage(
        arenas.values.joinToString("\n") {
          "${it.config.name}: ${if(it.config.bool("general.enabled", true)) it.phase else "disabled"} (${it.members.values.count { p -> !p.spectator }})"
        }
    )
    return
  }
  if (action == "reload") {
    check(sender.hasPermission("oyasaigames.pvp.admin")) { "権限がありません" }
    reload()
    sender.sendMessage("PvP を再読み込みしました。")
    return
  }
  if (action == "help") {
    sender.sendMessage(
        "/pa <arena> [team] | leave | ready | class <kit> | <arena> spectate | bet <target> <amount> | stats | list"
    )
    return
  }
  if (original.size > 1 && original[1].equals("reload", true)) {
    check(sender.hasPermission("oyasaigames.pvp.admin"))
    reload()
    sender.sendMessage("PvP を再読み込みしました。")
    return
  }
  val player = sender as? Player ?: error("プレイヤー専用です")
  check(player.hasPermission("oyasaigames.pvp.use")) { "権限がありません" }
  val participant = players[player.uniqueId]
  val named = resolveName(original[0], arenas.keys)?.let { arenas[it] }
  val args = if (named != null) original.drop(1) else original
  val arena =
      named
          ?: participant?.arena
          ?: if (action == "bet") {
            val target = original.getOrNull(1).orEmpty()
            resolveBetArena(
                    target,
                    arenas.values
                        .filter {
                          it.phase == "running" && it.config.bool("modules.economy.bet.enabled")
                        }
                        .associate { it.config.name to betTargets(it).keys },
                )
                ?.let { arenas[it] }
          } else null
  when (args.firstOrNull()?.lowercase() ?: "join") {
    "leave" -> leave(player)
    "stats" ->
        player.sendMessage(
            "PvP: ${stats.getInt("${player.uniqueId}.kills")} kills / ${stats.getInt("${player.uniqueId}.deaths")} deaths / ${stats.getInt("${player.uniqueId}.wins")} wins"
        )
    "enable",
    "disable" -> {
      check(player.hasPermission("oyasaigames.pvp.admin")) { "権限がありません" }
      check(arena != null) { "アリーナを指定してください" }
      abort(arena)
      val enableArena = args[0].equals("enable", true)
      arena.config.yaml.set("general.enabled", enableArena)
      saveYaml(File(folder, "arenas/${arena.config.name}.yml"), arena.config.yaml)
      player.sendMessage("アリーナ ${arena.config.name} を${if (enableArena) "有効化" else "無効化"}しました。")
    }
    "spectate",
    "spec" -> {
      check(arena != null)
      join(player, arena, true, null)
    }
    "ready" -> {
      check(participant != null)
      ready(participant)
    }
    "class",
    "-ac",
    "arenaclass" -> {
      check(participant != null)
      chooseClass(participant, args.getOrNull(1) ?: error("クラス名を指定してください"))
    }
    "bet" -> {
      check(arena != null) { "観戦するかアリーナを指定してください" }
      bet(
          player,
          arena,
          args.getOrNull(1) ?: error("対象を指定してください"),
          args.getOrNull(2)?.toLongOrNull() ?: error("金額を指定してください"),
      )
    }
    else -> {
      check(named != null) { "アリーナ名が見つからないか曖昧です" }
      join(
          player,
          named,
          false,
          args.firstOrNull()?.takeUnless { it.equals("join", true) } ?: args.getOrNull(1),
      )
    }
  }
}

internal fun PvpModule.bet(
    player: Player,
    arena: ArenaMatch,
    input: String,
    amount: Long,
) {
  val c = arena.config
  check(c.has("Economy") || c.has("EconomyRefund"))
  check(c.bool("modules.economy.bet.enabled")) { "賭けは無効です" }
  check(arena.phase == "running" && arena.elapsed <= c.int("modules.economy.bet.time", 60)) {
    "賭け受付時間外です"
  }
  check(arena.rules.fighters[player.uniqueId.toString()] == null) { "参加者は賭けられません" }
  require(amount > 0 && amount >= c.yaml.wholeMoney("modules.economy.bet.minAmount")) {
    "金額が不正です"
  }
  val max = c.yaml.wholeMoney("modules.economy.bet.maxAmount")
  require(max == 0L || amount <= max) { "賭け上限を超えています" }
  val names = betTargets(arena)
  val target = resolveName(input, names.keys)?.let { names[it] } ?: error("賭け対象が不正です")
  val economy = economy ?: error("OyasaiEconomy が必要です")
  economy.requireProvider()
  val previous = arena.bets[player.uniqueId]
  val charge = economy.charge(player, amount) ?: error("Invalid charge")
  arena.bets[player.uniqueId] = Bet(target, amount, charge)
  previous?.let { economy.refund(it.charge) }
  player.sendMessage("賭けを受け付けました。")
}
