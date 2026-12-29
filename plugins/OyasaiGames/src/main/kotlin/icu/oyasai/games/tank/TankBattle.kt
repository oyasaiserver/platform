package icu.oyasai.games.tank

import icu.oyasai.games.OyasaiGamesPlugin
import java.util.UUID
import java.util.logging.Level
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

private val BattleTeam.label: String
  get() = if (this == BattleTeam.RED) "§c赤§r" else "§9青§r"

private val CaptureState.label: String
  get() = owner?.label ?: if (this == CaptureState.EMPTY) "空き" else "競合"

/** 出撃地点はコマンドでは1始まり。希望がなければ自分の初期位置から空きを探す。 */
internal fun chooseSpawn(size: Int, home: Int, requested: Int?, occupied: Set<Int>): Int? {
  if (requested != null) return (requested - 1).takeIf { it in 0 until size && it !in occupied }
  return (0 until size).map { (home + it) % size }.firstOrNull { it !in occupied }
}

/** 戦車とプレイヤーの対応だけをここで持ち、試合の判定は参加枠の ID で行う。 */
internal class TankBattle(
    private val plugin: OyasaiGamesPlugin,
    private val module: TankModule,
    val config: TankBattleConfig,
) {
  private class Driver(val player: Player, val home: Int, var tank: Tank? = null)

  private val drivers = linkedMapOf<UUID, Driver>()
  private val joining = mutableSetOf<UUID>()
  private val players = TankBattlePlayers(plugin, drivers::containsKey, ::leave)
  private var rules = newMatch()
  private var arena: World? = null

  private fun newMatch() =
      TankBattleRules(config.scoring, config.heavyLimits, config.minTeamSize, config.maxTeamSize)

  fun enable() = players.enable()

  fun disable() {
    try {
      stop()
    } finally {
      players.disable()
    }
  }

  fun playing(player: Player) = player.uniqueId in drivers

  fun spawnCount(player: Player): Int {
    val team = rules.members[player.uniqueId]?.team ?: return 0
    return config.spawnPoints.getValue(team).size
  }

  private fun announce(message: String) {
    drivers.values.forEach { it.player.sendMessage(message) }
  }

  private fun scores() = "§c赤 ${rules.score(BattleTeam.RED)} §9青 ${rules.score(BattleTeam.BLUE)}§r"

  private fun status(): String {
    if (rules.running)
        return "${scores()}  拠点 ${rules.capture.label}  残り ${rules.remainingSeconds}秒"
    val red = rules.members.values.count { it.team == BattleTeam.RED }
    return "参加待ち  赤 $red 両・青 ${drivers.size - red} 両（各 ${config.minTeamSize}〜${config.maxTeamSize} 両）"
  }

  fun hud(tank: Tank): String =
      "${tank.team?.label} ${scores()} 拠点 ${rules.capture.label} ${rules.remainingSeconds}秒 "

  fun command(sender: CommandSender, args: Array<out String>) {
    val action = args[0].lowercase()
    if (action == "status") return sender.sendMessage(status())
    if (action == "start" || action == "stop") {
      if (!sender.hasPermission("oyasaigames.admin"))
          return sender.sendMessage("試合の開始・中止には管理権限が必要です。")
      if (action == "start") start(sender)
      else {
        stop()
        sender.sendMessage("戦車バトルの受付と試合を終了しました。")
      }
      return
    }
    val player = sender as? Player ?: return sender.sendMessage("プレイヤーのみ使えます。")
    when (action) {
      "join" -> join(player, args)
      "leave" -> if (playing(player)) leave(player) else player.sendMessage("参加していません。")
      "select" -> select(player, args)
    }
  }

  private fun join(player: Player, args: Array<out String>) {
    if (rules.running || rules.finished) return player.sendMessage("試合中です。次の試合をお待ちください。")
    if (playing(player)) return player.sendMessage("すでに参加しています。")
    val team =
        BattleTeam.entries.find { it.name.equals(args.getOrNull(1), ignoreCase = true) }
            ?: return player.sendMessage("/tank join <red|blue> [車種]")
    val vehicle =
        config.vehicles[args.getOrNull(2)?.lowercase() ?: config.vehicles.keys.first()]
            ?: return player.sendMessage("選べる車種は ${config.vehicles.keys.joinToString(" ")} です。")
    val world =
        arena
            ?: config.worldName.takeIf { it.isNotBlank() }?.let { plugin.server.getWorld(it) }
            ?: return player.sendMessage("試合用のワールドが未設定か、読み込まれていません。")
    val points = config.spawns(team, world)
    val used = drivers.filterKeys { rules.members.getValue(it).team == team }.values.map { it.home }
    val home =
        points.indices.firstOrNull { it !in used && it < config.maxTeamSize }
            ?: return player.sendMessage("このチームの出撃枠は満員です。")
    if (points.any { it.y < world.minHeight || it.y >= world.maxHeight }) {
      return player.sendMessage("出撃地点の高さがワールドの範囲外です。")
    }
    val id = player.uniqueId
    if (!joining.add(id)) return
    var captured = false
    try {
      players.capture(player)
      captured = true
      check(player.isOnline && rules.join(id, team, vehicle))
      drivers[id] = Driver(player, home)
      arena = world
      players.teleport(player, points[home])
    } catch (failure: Exception) {
      if (playing(player)) leave(player) else if (captured) players.restore(player)
      plugin.logger.log(Level.WARNING, "戦車バトルに参加できませんでした。", failure)
      return player.sendMessage("戦車に乗っていない状態で、カーソルを空にしてから参加してください。移動先や退避に問題があるときは管理者に連絡してください。")
    } finally {
      joining.remove(id)
    }
    announce(status())
    player.sendMessage("${team.label}チーム・${vehicle.spec.model} で参加しました。退出は /tank leave です。")
    choices(player)
  }

  private fun start(sender: CommandSender) {
    if (rules.running || rules.finished) return sender.sendMessage("すでに試合中です。")
    val missing = BattleTeam.entries.joinToString("・") { "${it.label} ${rules.missing(it)} 両" }
    if (BattleTeam.entries.any { rules.missing(it) > 0 }) {
      return sender.sendMessage("両チームを同じ人数にそろえてください。あと $missing です。")
    }
    if (!rules.start()) {
      val limit = config.heavyLimits[drivers.size / 2 - 1]
      return sender.sendMessage("この人数では、重戦車は各チーム ${limit}両までです。/tank select で変更してください。")
    }
    try {
      for ((id, driver) in drivers.toMap()) {
        val team = rules.members.getValue(id).team
        deploy(driver, config.spawns(team, checkNotNull(arena))[driver.home])
      }
    } catch (failure: Exception) {
      plugin.logger.log(Level.SEVERE, "戦車バトルの開始に失敗しました。", failure)
      stop()
      return sender.sendMessage("出撃できなかったため試合を中止しました。")
    }
    announce("試合開始！ 拠点を占領して ${config.scoring.target} 点を目指しましょう。")
  }

  private fun choices(player: Player) {
    player.sendMessage("車種を選択  /tank select <車種> [出撃地点番号]")
    val buttons =
        config.vehicles.values.fold(Component.empty()) { row, v ->
          row.append(
              Component.text(" [${v.spec.key}・${v.spec.model}]")
                  .clickEvent(ClickEvent.runCommand("/tank select ${v.spec.key}"))
          )
        }
    player.sendMessage(buttons)
  }

  private fun select(player: Player, args: Array<out String>) {
    val id = player.uniqueId
    val driver = drivers[id] ?: return player.sendMessage("先に /tank join <red|blue> で参加してください。")
    val member = rules.members.getValue(id)
    if (member.alive) return player.sendMessage("出撃中は変更できません。")
    if (member.waitTicks > 0) return player.sendMessage("あと ${member.waitSeconds} 秒で出撃できます。")
    val vehicle = config.vehicles[args.getOrNull(1)?.lowercase()] ?: return choices(player)
    if (!rules.select(id, vehicle)) return player.sendMessage("重戦車が上限に達しています。ほかの車種を選んでください。")
    if (!rules.running) return player.sendMessage("開始時に ${vehicle.spec.model} で出撃します。")
    val points = config.spawns(member.team, checkNotNull(arena))
    val requested = args.getOrNull(2)?.toIntOrNull()
    if (args.size > 2 && requested == null) return showPoints(player, points)
    val occupied =
        points.indices.filterTo(mutableSetOf()) { index ->
          val at = points[index]
          drivers.values.any { other ->
            val tank = other.tank ?: return@any false
            val dx = tank.x - at.x
            val dz = tank.z - at.z
            dx * dx + dz * dz < 36.0
          }
        }
    val index =
        chooseSpawn(points.size, driver.home, requested, occupied)
            ?: return player.sendMessage(
                "その地点には出撃できません。空きは ${points.indices.filter { it !in occupied }.map { it + 1 }} です。"
            )
    try {
      deploy(driver, points[index])
    } catch (failure: Exception) {
      plugin.logger.log(Level.WARNING, "戦車バトルで再出撃できませんでした。", failure)
      player.sendMessage("出撃に失敗したため退出します。")
      leave(player)
    }
  }

  private fun showPoints(player: Player, points: List<Location>) {
    player.sendMessage(
        points.mapIndexed { i, p -> "${i + 1}番 (X ${p.blockX}, Z ${p.blockZ})" }.joinToString(" / ")
    )
  }

  private fun deploy(driver: Driver, at: Location) {
    val player = driver.player
    val id = player.uniqueId
    check(rules.deploy(id))
    val member = rules.members.getValue(id)
    players.teleport(player, at)
    check(drivers[id] === driver && player.isOnline)
    driver.tank = module.spawnForBattle(player, at, member.vehicle.spec, member.team)
  }

  /** 降車・落下は撃破点を渡さず、通常の出直し時間を課す。 */
  fun destroyed(tank: Tank, killer: Player?) {
    val player = tank.driver ?: return
    val id = player.uniqueId
    val driver = drivers[id] ?: return
    if (driver.tank !== tank) return
    driver.tank = null
    rules.destroy(id, killer?.uniqueId)
    if (!rules.running) return
    val member = rules.members.getValue(id)
    try {
      val points = config.spawns(member.team, tank.world)
      players.teleport(player, points[driver.home])
      player.sendMessage("出直しまで ${member.waitSeconds} 秒です。")
      showPoints(player, points)
      if (member.waitTicks == 0) choices(player)
    } catch (failure: Exception) {
      plugin.logger.log(Level.WARNING, "戦車バトルで待機位置に戻れませんでした。", failure)
      leave(player)
    }
  }

  fun tick() {
    val world = arena ?: return
    if (rules.running) {
      val inside = mutableSetOf<UUID>()
      val ready = mutableListOf<Player>()
      for ((id, driver) in drivers) {
        val tank = driver.tank
        if (tank != null && config.inBase(tank.x, tank.z)) inside += id
        if (rules.members.getValue(id).waitTicks == 1) ready += driver.player
      }
      val previous = rules.capture
      rules.tick(inside)
      ready.forEach(::choices)
      notifyChange(world, previous, rules.capture)
    }
    if (rules.finished) stop()
  }

  private fun notifyChange(world: World, previous: CaptureState, current: CaptureState) {
    if (previous != current)
        plugin.server.pluginManager.callEvent(TankCaptureChangeEvent(world, previous, current))
  }

  private fun leave(player: Player) {
    val driver = drivers.remove(player.uniqueId) ?: return
    rules.leave(player.uniqueId)
    release(driver)
    if (rules.finished) stop() else if (drivers.isEmpty()) arena = null else announce(status())
  }

  private fun release(driver: Driver) {
    try {
      module.clearBattleShells(driver.player)
      driver.tank?.let(module::destroy)
    } catch (failure: Exception) {
      plugin.logger.log(Level.SEVERE, "退出時の戦車の撤去に失敗しました。", failure)
    } finally {
      players.restore(driver.player)
    }
  }

  private fun stop() {
    val world = arena ?: return
    val winner = rules.winner
    val result = if (!rules.finished) "中止" else winner?.let { "${it.label}チームの勝利" } ?: "引き分け"
    announce("戦車バトル $result  ${scores()}")
    if (rules.running || rules.finished) {
      plugin.logger.info(
          "戦車バトル（${world.name}） $result  赤 ${rules.score(BattleTeam.RED)} 青 ${rules.score(BattleTeam.BLUE)} " +
              "拠点競合 ${rules.contestedTicks / 20.0} 秒・無人 ${rules.emptyTicks / 20.0} 秒"
      )
    }
    val previous = rules.capture
    val exiting = drivers.values.toList()
    drivers.clear()
    arena = null
    rules = newMatch()
    for (driver in exiting) release(driver)
    notifyChange(world, previous, CaptureState.EMPTY)
  }
}
