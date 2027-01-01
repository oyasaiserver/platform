package icu.oyasai.games.tank

import icu.oyasai.games.OyasaiGamesPlugin
import java.util.UUID
import java.util.logging.Level
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.World
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

internal val TankSpec.battleName: String
  get() = if (key == "sherman") "シャーマン" else model

private val BattleTeam.label: String
  get() = if (this == BattleTeam.RED) "§c赤§r" else "§9青§r"

private val CaptureState.label: String
  get() = owner?.label ?: if (this == CaptureState.EMPTY) "空き" else "競合"

/** 近くの視界はそのままに、遠い参加者だけ撃破地点の煙を濃くする。 */
internal fun wreckSmokeCount(distanceSquared: Double): Int =
    when {
      distanceSquared <= 32.0 * 32.0 -> 3
      distanceSquared < 100.0 * 100.0 -> 7
      else -> 24
    }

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
  private val drivers = linkedMapOf<UUID, Player>()
  val audience: Collection<Player>
    get() = drivers.values

  private class Wreck(val at: Location, var ticks: Int = 60)

  private val wrecks = mutableListOf<Wreck>()
  private val joining = mutableSetOf<UUID>()
  private val players = TankBattlePlayers(plugin, drivers::containsKey, ::leave)
  private var match = TankBattleMatch(config)
  private val rules
    get() = match.rules

  private var previewFailed = false
  private var arena: World? = null
  private var fleet: TankBattleFleet? = null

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
    drivers.values.forEach { it.sendMessage(message) }
  }

  private fun scores() = "§c赤 ${rules.score(BattleTeam.RED)} §9青 ${rules.score(BattleTeam.BLUE)}§r"

  private fun status(): String {
    if (rules.running)
        return "${scores()}  拠点 ${rules.capture.label}  残り ${rules.remainingSeconds}秒  人 ${drivers.size}・自動 ${match.bots.size}"
    val red = rules.members.values.count { it.team == BattleTeam.RED }
    val phase = if (match.countdownSeconds > 0) "開始まで ${match.countdownSeconds}秒" else "参加待ち"
    return "$phase  赤 $red 両・青 ${drivers.size - red} 両（各 ${config.minTeamSize}〜${config.maxTeamSize} 両）"
  }

  fun hud(tank: Tank): String =
      "${tank.team?.label} ${scores()} 拠点 ${rules.capture.label} ${rules.remainingSeconds}秒 "

  fun command(sender: CommandSender, args: Array<out String>) {
    val action = args[0].lowercase()
    if (action == "status") return sender.sendMessage(status())
    if (action == "start") {
      val admin = sender.hasPermission("oyasaigames.admin")
      val player = sender as? Player
      if (!admin && (player == null || !playing(player)))
          return sender.sendMessage("先に /tank join で参加してください。")
      val world = arena ?: return sender.sendMessage("先に1人以上参加してください。")
      if (!match.requestStart(player?.uniqueId, admin)) return sender.sendMessage(status())
      if (admin) config.spawnWarnings(world).forEach { sender.sendMessage("§e注意 §r$it") }
      previewFailed = false
      val notice = "戦車バトルは15秒後に開始します。参加・退出・車種変更ができます。"
      announce(notice)
      if (player == null || !playing(player)) sender.sendMessage(notice)
      return
    }
    if (action == "stop") {
      if (!sender.hasPermission("oyasaigames.admin")) return sender.sendMessage("試合の中止には管理権限が必要です。")
      stop()
      return sender.sendMessage("戦車バトルの受付と試合を終了しました。")
    }
    val player = sender as? Player ?: return sender.sendMessage("プレイヤーのみ使えます。")
    when (action) {
      "join" -> join(player, args)
      "leave" -> if (playing(player)) leave(player) else player.sendMessage("参加していません。")
      "select" -> select(player, args)
    }
  }

  private fun join(player: Player, args: Array<out String>) {
    if (playing(player)) return player.sendMessage("すでに参加しています。")
    val team =
        args.getOrNull(1)?.let { name ->
          BattleTeam.entries.find { it.name.equals(name, ignoreCase = true) }
              ?: return player.sendMessage("/tank join [red|blue] [車種]")
        }
    val vehicle =
        config.vehicles[args.getOrNull(2)?.lowercase() ?: config.vehicles.keys.first()]
            ?: return player.sendMessage("選べる車種は ${config.vehicles.keys.joinToString(" ")} です。")
    val place =
        match.place(team, vehicle)
            ?: return player.sendMessage(
                if (rules.running) "交代できる自動操縦の枠がありません。チームか車種を変えてください。" else "このチームの出撃枠は満員です。"
            )
    val world =
        arena
            ?: config.worldName.takeIf { it.isNotBlank() }?.let { plugin.server.getWorld(it) }
            ?: return player.sendMessage("試合用のワールドが未設定か、読み込まれていません。")
    val points = config.spawns(place.team, world)
    if (points.any { it.y < world.minHeight || it.y >= world.maxHeight }) {
      return player.sendMessage("出撃地点の高さがワールドの範囲外です。")
    }
    val id = player.uniqueId
    if (!joining.add(id)) return
    var captured = false
    try {
      players.capture(player)
      captured = true
      check(player.isOnline && match.join(id, place, vehicle, player.name))
      drivers[id] = player
      arena = world
      place.replaces?.let { previous ->
        checkNotNull(fleet).release(previous)
        fleet?.updateAssignments()
      }
      players.teleport(player, points[place.home])
      check(drivers[id] === player)
    } catch (failure: Exception) {
      if (playing(player)) leave(player) else if (captured) players.restore(player)
      plugin.logger.log(Level.WARNING, "戦車バトルに参加できませんでした。", failure)
      return player.sendMessage("戦車に乗っていない状態で、カーソルを空にしてから参加してください。移動先や退避に問題があるときは管理者に連絡してください。")
    } finally {
      joining.remove(id)
    }
    module.pack.onBattleJoin(player)
    announce(status())
    player.sendMessage("${place.team.label}チーム・${vehicle.spec.model} で参加しました。退出は /tank leave です。")
    val member = rules.members.getValue(id)
    when {
      !rules.running -> {
        choices(player)
        if (match.countdownSeconds == 0) player.sendMessage("/tank start で15秒後に試合を始めます。")
      }
      member.waitTicks > 0 -> {
        player.sendMessage("交代した車両の出直しまで ${member.waitSeconds} 秒です。")
        showPoints(player, points)
      }
      else -> select(player, arrayOf("select", vehicle.spec.key))
    }
  }

  private fun start(world: World) {
    if (!config.fillBots && BattleTeam.entries.any { rules.missing(it) > 0 }) {
      val missing = BattleTeam.entries.joinToString("・") { "${it.label} ${rules.missing(it)} 両" }
      return announce("両チームを同じ人数にそろえてください。あと $missing です。")
    }
    if (
        config.spawnPoints.values.flatten().any {
          it.y < world.minHeight || it.y >= world.maxHeight
        }
    )
        return announce("ワールドの高さの範囲外には出撃できません。")
    if (!match.start()) {
      val limit = config.heavyLimits[rules.teamSize - 1]
      return announce("この人数では、重戦車は各チーム ${limit}両までです。/tank select で変更してください。")
    }
    try {
      val vehicles = TankBattleFleet(plugin, module, config, match, world)
      fleet = vehicles
      vehicles.updateAssignments()
      for ((id, player) in drivers.toMap()) {
        val team = rules.members.getValue(id).team
        deploy(player, config.spawns(team, world)[match.home(id)])
      }
      vehicles.dispatch()
      check(rules.members.values.all { it.alive })
    } catch (failure: Exception) {
      plugin.logger.log(Level.SEVERE, "戦車バトルの開始に失敗しました。", failure)
      announce("出撃できなかったため試合を中止しました。")
      return stop()
    }
    announce(
        "試合開始！ 人 ${drivers.size}・自動 ${match.bots.size}。拠点を占領して ${config.scoring.target} 点を目指しましょう。"
    )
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
    if (id !in drivers) return player.sendMessage("先に /tank join で参加してください。")
    val member = rules.members.getValue(id)
    if (member.alive) return player.sendMessage("出撃中は変更できません。")
    if (member.waitTicks > 0) return player.sendMessage("あと ${member.waitSeconds} 秒で出撃できます。")
    val vehicle = config.vehicles[args.getOrNull(1)?.lowercase()] ?: return choices(player)
    if (!rules.select(id, vehicle)) return player.sendMessage("重戦車が上限に達しています。ほかの車種を選んでください。")
    if (!rules.running) return player.sendMessage("開始時に ${vehicle.spec.model} で出撃します。")
    val points = config.spawns(member.team, checkNotNull(arena))
    val requested = args.getOrNull(2)?.toIntOrNull()
    if (args.size > 2 && requested == null) return showPoints(player, points)
    val occupied = checkNotNull(fleet).occupied(member.team)
    val index =
        chooseSpawn(points.size, match.home(id), requested, occupied)
            ?: return player.sendMessage(
                "その地点には出撃できません。空きは ${points.indices.filter { it !in occupied }.map { it + 1 }} です。"
            )
    try {
      deploy(player, points[index])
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

  private fun deploy(player: Player, at: Location) {
    val id = player.uniqueId
    check(rules.deploy(id))
    val member = rules.members.getValue(id)
    players.teleport(player, at)
    check(drivers[id] === player && player.isOnline)
    checkNotNull(fleet)
        .register(id, module.spawnForBattle(player, at, member.vehicle.spec, member.team))
  }

  fun hit(target: Tank, shooter: Tank, ricochet: Boolean) {
    val id = target.participant ?: return
    val attacker = shooter.participant ?: return
    if (ricochet) match.stats.ricochet(id) else match.stats.damage(id, attacker)
  }

  /** 降車・落下は撃破点を渡さず、通常の出直し時間を課す。 */
  fun destroyed(tank: Tank, killer: Tank?, face: ArmorFace? = null) {
    val id = tank.participant ?: return
    if (fleet?.lost(tank) != true) return
    val attacker = killer?.participant
    rules.destroy(id, attacker)
    val stats = match.stats
    val assists = stats.destroyed(id, attacker, face)
    if (attacker != null) {
      val wait = rules.members.getValue(id).waitSeconds
      val target = "[敵] ${tank.spec.battleName}"
      drivers[attacker]?.let {
        it.playSound(it.location, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.8f)
        it.sendMessage("§6撃破！ §r$target — ${wait}秒離脱")
      }
      announce(
          killFeed(
              stats.name(attacker, killer.spec.battleName),
              stats.name(id, tank.spec.battleName),
              face,
          )
      )
      for (ally in assists) drivers[ally]?.sendMessage("§aアシスト！ §r$target")
      wrecks += Wreck(Location(tank.world, tank.x, tank.y + 0.8, tank.z))
    }
    if (!rules.running) return
    val player = drivers[id] ?: return
    val member = rules.members.getValue(id)
    try {
      val points = config.spawns(member.team, tank.world)
      players.teleport(player, points[match.home(id)])
      player.sendMessage("出直しまで ${member.waitSeconds} 秒です。")
      showPoints(player, points)
      if (member.waitTicks == 0) choices(player)
    } catch (failure: Exception) {
      plugin.logger.log(Level.WARNING, "戦車バトルで待機位置に戻れませんでした。", failure)
      leave(player)
    }
  }

  private fun smoke() {
    val iterator = wrecks.iterator()
    while (iterator.hasNext()) {
      val wreck = iterator.next()
      if (wreck.ticks % 10 == 0) {
        val at = wreck.at
        for (player in audience) {
          if (player.world != at.world) continue
          val count = wreckSmokeCount(player.location.distanceSquared(at))
          // LARGE_SMOKE は force がないとクライアントが32ブロックより遠くで描画しない。
          player.spawnParticle(Particle.LARGE_SMOKE, at, count, 0.35, 0.2, 0.35, 0.035, null, true)
          player.spawnParticle(Particle.ELECTRIC_SPARK, at, 4, 0.4, 0.2, 0.4, 0.06)
        }
      }
      if (--wreck.ticks == 0) iterator.remove()
    }
  }

  fun tick() {
    val world = arena ?: return
    if (match.countdownSeconds > 0) {
      val before = match.countdownSeconds
      if (match.countdown()) {
        try {
          start(world)
        } finally {
          module.staging.clear()
        }
        return
      }
      if (!previewFailed) {
        try {
          module.staging.advance(world, match.preview())
        } catch (failure: Exception) {
          module.staging.clear()
          previewFailed = true
          plugin.logger.log(Level.WARNING, "戦車の表示を先に準備できませんでした。出撃時に生成します。", failure)
        }
      }
      val left = match.countdownSeconds
      if (before != left && (left == 10 || left <= 5)) announce("試合開始まで ${left}秒")
      return
    }
    if (rules.running) {
      val vehicles = checkNotNull(fleet)
      val ready = drivers.filterKeys { rules.members.getValue(it).waitTicks == 1 }.values
      smoke()
      val previous = rules.capture
      if (!previewFailed) {
        try {
          module.staging.advanceRespawns(world, config, rules.members)
        } catch (failure: Exception) {
          module.staging.clear()
          previewFailed = true
          plugin.logger.log(Level.WARNING, "出直しの表示を先に準備できませんでした。出撃時に生成します。", failure)
        }
      }
      match.tick(vehicles::position)
      if (rules.running) {
        ready.forEach(::choices)
        try {
          vehicles.tick()
        } catch (failure: Exception) {
          plugin.logger.log(Level.SEVERE, "自動操縦車の出撃に失敗しました。", failure)
          stop()
          return
        }
      }
      notifyChange(world, previous, rules.capture)
    }
    if (rules.finished) stop()
  }

  private fun notifyChange(world: World, previous: CaptureState, current: CaptureState) {
    if (previous == current) return
    for ((id, player) in drivers) {
      val team = rules.members.getValue(id).team
      val (message, pitch) = captureNotice(previous, current, team) ?: continue
      player.playSound(player.location, Sound.BLOCK_BELL_USE, 0.6f, pitch)
      player.sendMessage("§e◆ §r$message")
    }
    plugin.server.pluginManager.callEvent(TankCaptureChangeEvent(world, previous, current))
  }

  private fun leave(player: Player) {
    val id = player.uniqueId
    if (drivers.remove(id) == null) return
    match.leave(id)
    release(id, player)
    if (rules.finished || drivers.isEmpty()) return stop()
    try {
      fleet?.updateAssignments()
    } catch (failure: Exception) {
      plugin.logger.log(Level.SEVERE, "戦車の交代に失敗しました。", failure)
      return stop()
    }
    announce(status())
  }

  private fun release(id: UUID, player: Player?) {
    try {
      fleet?.release(id)
    } catch (failure: Exception) {
      plugin.logger.log(Level.SEVERE, "退出時の戦車の撤去に失敗しました。", failure)
    } finally {
      if (player != null) players.restore(player)
    }
  }

  private fun stop() {
    val world = arena ?: return
    val winner = rules.winner
    val result = if (!rules.finished) "中止" else winner?.let { "${it.label}チームの勝利" } ?: "引き分け"
    announce("戦車バトル $result  ${scores()}")
    if (rules.finished) match.stats.awards().forEach(::announce)
    if (rules.running || rules.finished) {
      plugin.logger.info(
          "戦車バトル（${world.name}） $result  赤 ${rules.score(BattleTeam.RED)} 青 ${rules.score(BattleTeam.BLUE)} " +
              "拠点競合 ${rules.contestedTicks / 20.0} 秒・無人 ${rules.emptyTicks / 20.0} 秒"
      )
    }
    val previous = rules.capture
    val exiting = drivers.toMap()
    val ids = rules.members.keys.toList()
    module.staging.clear()
    wrecks.clear()
    drivers.clear()
    arena = null
    match = TankBattleMatch(config)
    try {
      for (id in ids) release(id, exiting[id])
    } finally {
      fleet?.close()
      fleet = null
    }
    notifyChange(world, previous, CaptureState.EMPTY)
  }
}
