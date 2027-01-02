package icu.oyasai.games.tank

import icu.oyasai.games.OyasaiGamesPlugin
import java.util.UUID
import java.util.logging.Level
import net.kyori.adventure.text.Component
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
  private val results = mutableMapOf<UUID, Player>()
  private val players = TankBattlePlayers(plugin, { it in drivers || it in results }, ::leave)
  private val dialogs = TankBattleDialogs(plugin)
  private val hud = mutableMapOf<UUID, TankBattleHud>()
  private var dirty = false
  private val causes = mutableMapOf<UUID, String>()
  private val menuDelay = mutableMapOf<UUID, Int>()
  private var match = TankBattleMatch(config)
  private var view = BattleView(config, match)
  private val rules
    get() = match.rules

  private var previewFailed = false
  private var arena: World? = null
  private var fleet: TankBattleFleet? = null

  fun enable() {
    players.menu = { menu(it) }
    players.enable()
  }

  fun disable() {
    try {
      stop()
    } finally {
      results.values.toList().forEach(::leave)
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
        return "${scores()}  拠点 ${view.base}  残り ${rules.remainingSeconds}秒  人 ${drivers.size}・自動 ${match.bots.size}"
    val red = rules.members.values.count { it.team == BattleTeam.RED }
    val phase = if (match.countdownSeconds > 0) "開始まで ${match.countdownSeconds}秒" else "参加待ち"
    return "$phase  赤 $red 両・青 ${drivers.size - red} 両（各 ${config.minTeamSize}〜${config.maxTeamSize} 両）"
  }

  private fun refreshHud() {
    dirty = false
    for (display in hud.values) display.update(view)
  }

  private fun menu(player: Player, feedback: String? = null) {
    val id = player.uniqueId
    if (drivers[id] !== player || rules.members[id]?.alive != false) return
    menuDelay.remove(id)
    dialogs.menu(player, view, causes[id], feedback) { vehicle, point ->
      if (drivers[id] === player && rules.members[id]?.alive == false) {
        val accepted = match.reserve(id, vehicle, point)
        menu(
            player,
            if (accepted) "§a予約しました。Esc で閉じても自動で出撃します" else "§c満枠または使用中の地点です。別の車種・地点を選んでください",
        )
        refreshHud()
      }
    }
  }

  fun command(sender: CommandSender, args: Array<out String>) {
    val action = args[0].lowercase()
    if (sender is Player && sender.uniqueId in results) {
      if (action == "leave") leave(sender) else sender.sendMessage("成績表を閉じるか /tank leave で戻れます。")
      return
    }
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
      refreshHud()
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
      hud[id] = TankBattleHud(plugin, player)
      refreshHud()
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
    if (rules.running && member.waitTicks == 0) {
      tryDeploy(player)
      if (rules.members[id]?.alive == false) {
        dialogs.equip(player)
        menu(player)
      }
    } else {
      dialogs.equip(player)
      menu(player)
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
      refreshHud()
    } catch (failure: Exception) {
      plugin.logger.log(Level.SEVERE, "戦車バトルの開始に失敗しました。", failure)
      announce("出撃できなかったため試合を中止しました。")
      return stop()
    }
    announce(
        "試合開始！ 人 ${drivers.size}・自動 ${match.bots.size}。拠点を占領して ${config.scoring.target} 点を目指しましょう。"
    )
  }

  private fun select(player: Player, args: Array<out String>) {
    val id = player.uniqueId
    if (id !in drivers) return player.sendMessage("先に /tank join で参加してください。")
    if (rules.members.getValue(id).alive) return player.sendMessage("出撃中は変更できません。")
    val vehicle = config.vehicles[args.getOrNull(1)?.lowercase()] ?: return menu(player)
    val requested = args.getOrNull(2)?.toIntOrNull()
    if (args.size > 2 && requested == null) return player.sendMessage("/tank select <車種> [出撃地点番号]")
    if (!match.reserve(id, vehicle, requested)) return player.sendMessage("重戦車が満枠か、その地点を選べません。")
    player.sendMessage(
        "${vehicle.spec.battleName}・${requested?.let { "${it}番" } ?: "おまかせ"} で予約しました。"
    )
    refreshHud()
  }

  private fun tryDeploy(player: Player) {
    val id = player.uniqueId
    val member = rules.members[id] ?: return
    if (member.alive || member.waitTicks > 0 || !rules.running) return
    val points = config.spawns(member.team, checkNotNull(arena))
    val occupied = checkNotNull(fleet).occupied(member.team)
    val index =
        chooseSpawn(points.size, match.home(id), match.point(id), occupied)
            ?: chooseSpawn(points.size, match.home(id), null, occupied)
            ?: return
    if (!match.canReserve(id, member.vehicle)) {
      val fallback = config.vehicles.values.firstOrNull { !it.heavy } ?: return
      if (!match.reserve(id, fallback, match.point(id))) return
      player.sendMessage("重戦車が満枠のため ${fallback.spec.battleName} で出撃します。")
    }
    try {
      deploy(player, points[index])
      dirty = true
    } catch (failure: Exception) {
      plugin.logger.log(Level.WARNING, "戦車バトルで再出撃できませんでした。", failure)
      player.sendMessage("出撃に失敗したため退出します。")
      leave(player)
    }
  }

  private fun deploy(player: Player, at: Location) {
    val id = player.uniqueId
    check(rules.deploy(id))
    match.deployed(id)
    menuDelay.remove(id)
    causes.remove(id)
    dialogs.close(player)
    player.inventory.setItem(0, null)
    player.inventory.heldItemSlot = 0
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
      fun short(name: String) =
          name.replace("・自動", "]自動").removeSuffix("]").replace(" ", "").take(10)
      val victim = short(stats.row(id).name)
      val target = "$victim ${tank.spec.shortName().substringBefore(' ')}"
      val attackerName = stats.row(attacker).name
      val side =
          when (face) {
            ArmorFace.SIDE -> "側"
            ArmorFace.REAR -> "背"
            else -> ""
          }
      drivers[attacker]?.let {
        it.playSound(it.location, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.8f)
        it.flash(
            "§6★撃破 §f$target §e${wait}秒離脱" + if (side.isEmpty()) "" else " §b($side)",
            2000,
            500,
        )
      }
      val detail = if (side.isEmpty()) "" else " §6($side)"
      view.feed.add(attacker, id, "${short(attackerName)}▶$victim$detail")
      for (ally in assists) drivers[ally]?.flash("§a＋ アシスト！ §f$target", 1500)
      wrecks += Wreck(Location(tank.world, tank.x, tank.y + 0.8, tank.z))
    }
    dirty = true
    if (!rules.running) return
    val player = drivers[id] ?: return
    val member = rules.members.getValue(id)
    try {
      val points = config.spawns(member.team, tank.world)
      players.teleport(player, points[match.home(id)])
      dialogs.equip(player)
      player.sendActionBar(Component.empty())
      val cause =
          if (attacker == null) "降車・離脱"
          else "撃破元 ${stats.row(attacker).name} ${killer.spec.battleName}"
      causes[id] = cause
      player.flash(cause, 1000, 0, if (attacker == null) "§e出直し" else "§c撃破された！")
      menuDelay[id] = 20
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
          if (!rules.running) refreshHud()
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
      if (before != left) refreshHud()
      return
    }
    if (rules.running) {
      val vehicles = checkNotNull(fleet)
      view.feed.advance()
      smoke()
      val previous = rules.capture
      val before = rules.gauge.percent
      val held = rules.gauge.held
      val scorer = rules.gauge.scoringSide
      val seconds = rules.remainingSeconds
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
        for ((id, player) in drivers.toMap()) {
          val member = rules.members[id] ?: continue
          if (member.alive) continue
          if (member.waitTicks == 0) tryDeploy(player)
          else menuDelay[id]?.let { if (it <= 1) menu(player) else menuDelay[id] = it - 1 }
        }
        if (!rules.running) return
        val changed = rules.gauge.percent != before
        val scoring = rules.gauge.scoringSide
        val breached = held?.takeIf {
          (previous.owner == it || previous == CaptureState.EMPTY) &&
              rules.capture != CaptureState.EMPTY &&
              rules.capture.owner != it
        }
        for ((id, display) in hud) {
          val inside = vehicles.position(id)?.let { config.inBase(it.x, it.z) } == true
          display.progress(view, inside, changed, rules.members.getValue(id).team == breached)
        }
        if (scoring != null && scorer != scoring) {
          for ((id, player) in drivers) {
            val team = rules.members.getValue(id).team
            val state = if (scoring == BattleTeam.RED) CaptureState.RED else CaptureState.BLUE
            val pitch = captureNotice(CaptureState.EMPTY, state, team)!!.second
            player.playSound(player.location, Sound.BLOCK_BELL_USE, 0.6f, pitch)
          }
        }
        if (
            dirty ||
                seconds != rules.remainingSeconds ||
                previous != rules.capture ||
                scorer != scoring
        )
            refreshHud()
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
    plugin.server.pluginManager.callEvent(TankCaptureChangeEvent(world, previous, current))
  }

  private fun leave(player: Player) {
    val id = player.uniqueId
    if (results.remove(id, player)) {
      dialogs.close(player)
      players.restore(player)
      return
    }
    if (!drivers.remove(id, player)) return
    match.leave(id)
    release(id, player)
    if (rules.finished || drivers.isEmpty()) return stop()
    try {
      fleet?.updateAssignments()
    } catch (failure: Exception) {
      plugin.logger.log(Level.SEVERE, "戦車の交代に失敗しました。", failure)
      return stop()
    }
    refreshHud()
    announce(status())
  }

  private fun release(id: UUID, player: Player?) {
    try {
      fleet?.release(id)
    } catch (failure: Exception) {
      plugin.logger.log(Level.SEVERE, "退出時の戦車の撤去に失敗しました。", failure)
    } finally {
      causes.remove(id)
      menuDelay.remove(id)
      if (player != null) {
        try {
          hud.remove(id)?.close()
          dialogs.close(player)
        } catch (failure: Exception) {
          plugin.logger.log(Level.WARNING, "戦車の画面の復元に失敗しました。", failure)
        } finally {
          players.restore(player)
        }
      }
    }
  }

  private fun stop() {
    val world = arena ?: return
    val winner = rules.winner
    val result = if (!rules.finished) "中止" else winner?.let { "${it.label}チームの勝利" } ?: "引き分け"
    announce("戦車バトル $result  ${scores()}")
    val finalView = view
    if (rules.finished) {
      val awards = match.stats.awards()
      announce(awards[0])
      announce(awards.drop(1).joinToString("  "))
      results.putAll(drivers)
    }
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
    view = BattleView(config, match)
    try {
      for (id in ids) release(id, exiting[id])
    } finally {
      fleet?.close()
      fleet = null
    }
    notifyChange(world, previous, CaptureState.EMPTY)
    if (finalView.rules.finished)
        for ((id, player) in exiting) {
          player.flash(finalView.score, 2500, 0, result)
          plugin.server.scheduler.runTaskLater(
              plugin,
              Runnable {
                if (results[id] !== player) return@Runnable
                try {
                  dialogs.results(player, finalView, result) { again ->
                    if (results[id] === player) {
                      leave(player)
                      if (again) player.performCommand("tank join")
                    }
                  }
                } catch (failure: Exception) {
                  plugin.logger.log(Level.WARNING, "成績表を表示できませんでした。", failure)
                  leave(player)
                }
              },
              50L,
          )
        }
  }
}
