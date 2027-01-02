package io.oyasai.directstate.command

import io.oyasai.directstate.Permissions
import io.oyasai.directstate.api.event.DirectStateAction
import io.oyasai.directstate.edit.EditHistory
import io.oyasai.directstate.edit.ToolItems
import io.oyasai.directstate.edit.replace.TypeReplaceMode
import io.oyasai.directstate.fastbuild.FastBuildManager
import io.oyasai.directstate.fireDirectStateAction
import io.oyasai.directstate.phase.PhaseManager
import io.oyasai.directstate.phase.PhaseSession
import io.oyasai.directstate.settings.PlayerSettingsStore
import io.oyasai.directstate.settings.SettingsMenu
import io.oyasai.directstate.update.UpdateMode
import io.oyasai.directstate.whisk.WhiskManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.*
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.TabExecutor
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin

/** コマンドと設定変更。永続化・更新抑制の操作を共通経路へ送る。 */
internal class DirectStateCommand(
    private val plugin: JavaPlugin,
    private val playerSettings: PlayerSettingsStore,
    private val updateMode: UpdateMode,
    private val createTool: (ToolItems.Kind) -> ItemStack,
    private val markTool: (ItemStack, ToolItems.Kind) -> Unit,
    private val history: EditHistory? = null,
    private val phaseManager: PhaseManager? = null,
    private val fastBuildManager: FastBuildManager? = null,
    private val whiskManager: WhiskManager? = null,
) : TabExecutor {
  private val menu =
      SettingsMenu(
          { playerSettings.get(it.uniqueId) },
          { player, change ->
            playerSettings.update(player.uniqueId) {
              change(it)
              it.playerName = player.name
            }
          },
          { player, slot ->
            when (slot) {
              10 -> Permissions.has(player, Permissions.HAND)
              12 -> Permissions.has(player, Permissions.UPDATE)
              14 -> Permissions.has(player, Permissions.REPLACE)
              22 -> canToggle(player)
              else -> false
            }
          },
          { player, slot ->
            when (slot) {
              10 -> writeHandMode(player, !playerSettings.get(player.uniqueId).handEnabled)
              12 ->
                  updateMode.setPersonal(player, !playerSettings.get(player.uniqueId).updateEnabled)
              14 ->
                  writeReplacementMode(
                      player,
                      !playerSettings.get(player.uniqueId).replacementEnabled,
                  )
              22 -> toggleItemlessModes(player)
            }
          },
          isPhaseActive = { phaseManager?.isPhaseActive(it) == true },
          onPhaseScaleChanged = { player, scale -> phaseManager?.applyScale(player, scale) },
          onPhaseGhostChanged = { player, ghost ->
            phaseManager?.onGhostSettingChanged(player, ghost)
          },
          onReset = ::resetSettings,
          canUsePhase = { phaseManager != null && Permissions.has(it, Permissions.PHASE) },
          onTogglePhase = { phaseManager?.toggle(it) },
          canUseAirPlace = { Permissions.has(it, Permissions.AIR_PLACE) },
          onToggleAirPlace = { player ->
            writeAirPlaceMode(player, !playerSettings.get(player.uniqueId).airPlaceEnabled)
          },
          canUseFastPlace = { Permissions.has(it, Permissions.FAST_PLACE) },
          onToggleFastPlace = { player ->
            writeFastBuildMode(
                player,
                !playerSettings.get(player.uniqueId).fastPlaceEnabled,
                isBreak = false,
            )
          },
          canUseFastBreak = { Permissions.has(it, Permissions.FAST_BREAK) },
          onToggleFastBreak = { player ->
            writeFastBuildMode(
                player,
                !playerSettings.get(player.uniqueId).fastBreakEnabled,
                isBreak = true,
            )
          },
          onCycleTypeReplace = { player ->
            writeTypeReplacementMode(
                player,
                playerSettings.get(player.uniqueId).typeReplacementMode.next(),
            )
          },
          canUseWhisk = { whiskManager != null && Permissions.has(it, Permissions.WHISK) },
          onGiveWhiskWand = { player -> whiskManager?.giveWand(player) },
          onWhiskSettingsChanged = { player -> whiskManager?.onSettingsChanged(player) },
          whiskDefaultMagicRadius = whiskManager?.config?.magicDefaultRadius ?: 3,
          whiskDefaultExtrudeRadius = whiskManager?.config?.extrudeDefaultRadius ?: 16,
          whiskDefaultBigStep = whiskManager?.config?.defaultBigStep ?: 5,
      )

  /** 設定画面のイベントと、コマンド実行・入力候補をBukkitへ登録する。 */
  fun register() {
    val command =
        checkNotNull(plugin.getCommand("directstate")) {
          "directstate command is missing from plugin.yml"
        }
    plugin.server.pluginManager.registerEvents(menu, plugin)
    command.setExecutor(this)
    command.tabCompleter = this
  }

  /** 短縮コマンドを正式な操作名へ直し、権限確認後に各設定処理へ振り分ける。 */
  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<String>,
  ): Boolean {
    val alias = label.lowercase()
    // 短縮コマンドでは先頭引数が操作名ではないため、引数の読み始めが異なる。
    val commandArgs =
        if (alias in setOf("dsh", "dsr", "dsu", "dsp", "dsap", "dsfp", "dsfb", "dsw")) args.toList()
        else args.drop(1)
    val operation =
        when (alias) {
          "dsh" -> "hand"
          "dsr" -> "replace"
          "dsu" -> "update"
          "dsp" -> "phase"
          "dsap" -> "airplace"
          "dsfp" -> "fplace"
          "dsfb" -> "fbreak"
          "dsw" -> "whisk"
          else -> args.firstOrNull()?.lowercase()?.let { if (it == "tgl") "toggle" else it }
        }
    if (sender !is Player) {
      sender.sendMessage("権限がありません。")
      return true
    }
    val hasPermission =
        when (operation) {
          "toggle" -> canToggle(sender)
          else -> {
            val permission =
                when (operation) {
                  "hand" -> Permissions.HAND
                  "replace" -> Permissions.REPLACE
                  "update" -> Permissions.UPDATE
                  "phase" -> Permissions.PHASE
                  "airplace" -> Permissions.AIR_PLACE
                  "fplace" -> Permissions.FAST_PLACE
                  "fbreak" -> Permissions.FAST_BREAK
                  "whisk" -> Permissions.WHISK
                  "stick",
                  "sstick",
                  "hstick" -> Permissions.GET_TOOL
                  null,
                  "gui",
                  "help",
                  "reset",
                  "undo",
                  "redo" -> null
                  else -> Permissions.ALL
                }
            permission == null || Permissions.has(sender, permission)
          }
        }
    if (!hasPermission) {
      sender.sendMessage("権限がありません。")
      return true
    }
    if (operation == "help") {
      CommandHelp.send(sender, commandArgs.firstOrNull())
      return true
    }
    // 操作名を含む個数。短縮コマンドでも /ds と同じ引数判定を使う。
    val argumentCount = commandArgs.size + 1
    when (operation) {
      null,
      "gui" -> menu.open(sender)
      "reset" -> resetSettings(sender)
      "toggle" -> toggleItemlessModes(sender)
      "update" -> setUpdateMode(sender, commandArgs.firstOrNull(), argumentCount)
      "hand" -> setHandMode(sender, commandArgs.firstOrNull(), argumentCount)
      "replace" ->
          when {
            commandArgs.isEmpty() ->
                writeReplacementMode(
                    sender,
                    !playerSettings.get(sender.uniqueId).replacementEnabled,
                )
            commandArgs.first().equals("type", true) || commandArgs.first().equals("tp", true) ->
                setTypeReplacementMode(sender, commandArgs.getOrNull(1), argumentCount)
            else -> setReplacementMode(sender, commandArgs.firstOrNull(), argumentCount)
          }
      "stick" -> handleTool(sender, commandArgs, ToolItems.Kind.HAND)
      "sstick" -> handleTool(sender, commandArgs, ToolItems.Kind.SIMPLE)
      "hstick" -> handleTool(sender, commandArgs, ToolItems.Kind.HOLD)
      "phase" -> handlePhase(sender, commandArgs)
      "airplace" -> setAirPlaceMode(sender, commandArgs.firstOrNull(), argumentCount)
      "fplace" ->
          setFastBuildMode(sender, commandArgs.firstOrNull(), argumentCount, isBreak = false)
      "fbreak" -> setFastBuildMode(sender, commandArgs.firstOrNull(), argumentCount, isBreak = true)
      "whisk" -> {
        val whisk = whiskManager
        if (whisk == null) {
          sender.sendMessage("Whisk は FastAsyncWorldEdit が導入されていないため無効化されています。")
        } else {
          whisk.handleCommand(sender, commandArgs)
        }
      }
      "undo",
      "redo" -> replayHistory(sender, commandArgs, operation == "redo")
      else -> sender.sendMessage("/ds help でコマンド一覧を表示します。")
    }
    return true
  }

  private fun replayHistory(player: Player, args: List<String>, redo: Boolean) {
    val operation = if (redo) "redo" else "undo"
    if (
        !Permissions.has(player, Permissions.HISTORY_OTHER) &&
            !Permissions.has(player, Permissions.HAND) &&
            !Permissions.has(player, Permissions.STICK)
    ) {
      player.sendMessage("権限がありません。")
      return
    }
    val count = if (args.isEmpty()) 1 else args[0].toIntOrNull()
    if (args.size > 2 || count == null || count < 1) {
      player.sendMessage("/ds $operation [回数] [対象]")
      return
    }
    val targetName = args.getOrNull(1)
    if (
        targetName != null &&
            !targetName.equals(player.name, true) &&
            !Permissions.has(player, Permissions.HISTORY_OTHER)
    ) {
      player.sendMessage("権限がありません。")
      return
    }
    val owner =
        if (targetName == null || targetName.equals(player.name, true)) player.uniqueId
        else history?.findPlayer(targetName)
    if (owner == null) {
      player.sendMessage("${targetName}の履歴が見つかりません。")
      return
    }
    val replayDetail = history?.replayDetailed(player, owner, count, redo)
    val result = replayDetail?.result ?: EditHistory.Result(0, 0)
    if (replayDetail != null && result.applied > 0 && replayDetail.blocksAffected > 0) {
      val eventDetail =
          buildMap<String, Any> {
            put("operations", result.applied)
            if (result.skipped > 0) put("skipped", result.skipped)
            if (owner != player.uniqueId) put("owner", owner.toString())
          }
      fireDirectStateAction(
          player = player,
          action = if (redo) DirectStateAction.REDO else DirectStateAction.UNDO,
          location = replayDetail.location ?: player.location,
          blocksAffected = replayDetail.blocksAffected,
          primaryMaterial = replayDetail.primaryMaterial,
          detail = eventDetail,
      )
    }
    val action = if (redo) "やり直しました" else "取り消しました"
    player.sendMessage(
        "${targetName ?: player.name}: ${result.applied}操作を${action}。" +
            if (result.skipped > 0) "復元できない${result.skipped}操作をスキップしました" else ""
    )
  }

  /** インベントリに空きがあるときだけ、指定された種類の棒を渡す。 */
  private fun giveTool(player: Player, kind: ToolItems.Kind) {
    if (player.inventory.firstEmpty() == -1) {
      player.sendMessage("インベントリに空きを作ってください。")
      return
    }
    player.inventory.addItem(createTool(kind))
    player.sendMessage("${kind.displayName}: ${kind.description}")
  }

  private fun handleTool(player: Player, args: List<String>, kind: ToolItems.Kind) {
    if (args.firstOrNull().equals("set", true)) {
      val item = player.inventory.itemInMainHand
      if (item.type.isAir) {
        player.sendMessage("手にアイテムを持ってください。")
        return
      }
      markTool(item, kind)
      player.inventory.setItemInMainHand(item)
      player.sendMessage("${kind.displayName}を付与しました。")
    } else {
      giveTool(player, kind)
    }
  }

  /** 使用中の別名と引数位置に合わせて、入力候補を絞り込む。 */
  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<String>,
  ): List<String> {
    val alias = label.lowercase()
    return when {
      alias == "dsh" && args.size == 1 -> matches(args[0], "on", "off", "toggle")
      alias == "dsu" && args.size == 1 -> matches(args[0], "on", "off", "toggle")
      alias == "dsr" && args.size == 1 -> matches(args[0], "on", "off", "toggle", "tp")
      alias == "dsr" && args.size == 2 && args[0].equals("tp", true) -> completeTypeMode(args[1])
      alias == "dsp" && args.size == 1 ->
          matches(args[0], "on", "off", "toggle", "scale", "margin", "ghost", "status")
      alias == "dsp" && args.size == 2 -> completePhaseArgument(args[0], args[1])
      alias == "dsap" && args.size == 1 -> matches(args[0], "on", "off", "toggle")
      alias == "dsfp" && args.size == 1 -> matches(args[0], "on", "off", "toggle")
      alias == "dsfb" && args.size == 1 -> matches(args[0], "on", "off", "toggle")
      alias == "dsw" ->
          if (Permissions.has(sender, Permissions.WHISK))
              whiskManager?.tabComplete(args.toList()) ?: emptyList()
          else emptyList()
      args.size == 1 ->
          matches(
              args[0],
              "gui",
              "help",
              "reset",
              "toggle",
              "tgl",
              "stick",
              "sstick",
              "hstick",
              "hand",
              "update",
              "replace",
              "phase",
              "airplace",
              "fplace",
              "fbreak",
              "whisk",
              "undo",
              "redo",
          )
      args.size >= 2 && args[0].equals("whisk", true) ->
          if (Permissions.has(sender, Permissions.WHISK))
              whiskManager?.tabComplete(args.drop(1)) ?: emptyList()
          else emptyList()
      args.size == 2 && args[0].lowercase() in setOf("undo", "redo") ->
          matches(args[1], "1", "5", "10", "100")
      args.size == 3 &&
          args[0].lowercase() in setOf("undo", "redo") &&
          Permissions.has(sender, Permissions.HISTORY_OTHER) ->
          history?.playerNames()?.filter { it.startsWith(args[2], true) } ?: emptyList()
      args.size == 2 && args[0].equals("help", true) -> matches(args[1], "1", "2", "3")
      args.size == 2 && args[0].equals("replace", true) ->
          matches(args[1], "on", "off", "toggle", "type")
      args.size == 2 &&
          args[0].lowercase() in setOf("hand", "update", "airplace", "fplace", "fbreak") ->
          matches(args[1], "on", "off", "toggle")
      args.size == 2 && args[0].equals("phase", true) ->
          matches(args[1], "on", "off", "toggle", "scale", "margin", "ghost", "status")
      args.size == 3 && args[0].equals("replace", true) && args[1].equals("type", true) ->
          completeTypeMode(args[2])
      args.size == 3 && args[0].equals("phase", true) -> completePhaseArgument(args[1], args[2])
      else -> emptyList()
    }
  }

  /** 入力済みの文字から始まる候補だけを、大文字小文字を無視して返す。 */
  private fun matches(input: String, vararg choices: String) = choices.filter {
    it.startsWith(input, true)
  }

  /** Type Replaceで選べる列挙値を、小文字の入力候補にする。 */
  private fun completeTypeMode(input: String) =
      TypeReplaceMode.entries.map { it.name.lowercase() }.filter { it.startsWith(input, true) }

  /** Hand設定を保存し、変更後の状態をプレイヤーへ通知する。 */
  private fun writeHandMode(player: Player, enabled: Boolean) {
    playerSettings.update(player.uniqueId) {
      it.handEnabled = enabled
      it.playerName = player.name
    }
    player.sendMessage("DS Hand: ${if (enabled) "ON" else "OFF"}")
  }

  /** handの引数をON/OFFへ解釈し、不正なら使用法を表示する。 */
  private fun setHandMode(player: Player, argument: String?, argumentCount: Int) {
    val enabled =
        booleanSetting(playerSettings.get(player.uniqueId).handEnabled, argument, argumentCount)
            ?: run {
              player.sendMessage("/ds hand [on|off|toggle]")
              return
            }
    writeHandMode(player, enabled)
  }

  /** 一括停止ボタンおよび /ds toggle を使用できる権限を持つか調べる。 */
  private fun canToggle(player: Player) =
      Permissions.has(player, Permissions.HAND) ||
          Permissions.has(player, Permissions.UPDATE) ||
          Permissions.has(player, Permissions.REPLACE) ||
          Permissions.has(player, Permissions.AIR_PLACE) ||
          Permissions.has(player, Permissions.FAST_PLACE) ||
          Permissions.has(player, Permissions.FAST_BREAK) ||
          (phaseManager != null && Permissions.has(player, Permissions.PHASE))

  /** 編集棒以外の各DS機能を、個別設定を変えずにまとめて休止・再開する。 */
  private fun toggleItemlessModes(player: Player) {
    val disabled = !playerSettings.get(player.uniqueId).itemlessModesDisabled
    playerSettings.update(player.uniqueId) {
      it.itemlessModesDisabled = disabled
      it.playerName = player.name
    }
    if (disabled) {
      phaseManager?.disable(player, notify = false, persist = false)
    } else {
      phaseManager?.syncPlayer(player)
    }
    fastBuildManager?.syncPlayer(player)
    player.sendMessage(if (disabled) "DSを無効化しました。" else "DSを有効化しました。")
  }

  /** プレイヤーの全設定を初期値へ戻し、PhaseBuildも有効なら解除する。 */
  private fun resetSettings(player: Player) {
    playerSettings.reset(player.uniqueId)
    phaseManager?.disable(player, notify = false, persist = false)
    fastBuildManager?.syncPlayer(player)
    whiskManager?.onSettingsChanged(player)
    player.sendMessage("設定をリセットしました。")
  }

  /** AirPlace設定を保存し、変更後の状態をプレイヤーへ通知する。 */
  private fun writeAirPlaceMode(player: Player, enabled: Boolean) {
    playerSettings.update(player.uniqueId) {
      it.airPlaceEnabled = enabled
      it.playerName = player.name
    }
    player.sendMessage("DS AirPlace: ${if (enabled) "ON" else "OFF"}")
  }

  /** airplaceの引数をON/OFFへ解釈し、不正なら使用法を表示する。 */
  private fun setAirPlaceMode(player: Player, argument: String?, argumentCount: Int) {
    val enabled =
        booleanSetting(playerSettings.get(player.uniqueId).airPlaceEnabled, argument, argumentCount)
            ?: run {
              player.sendMessage("/ds airplace [on|off|toggle]")
              return
            }
    writeAirPlaceMode(player, enabled)
  }

  /** FastPlace / FastBreak設定を保存し、ランタイム状態と通知を更新する。 */
  private fun writeFastBuildMode(player: Player, enabled: Boolean, isBreak: Boolean) {
    val label = if (isBreak) "DS FastBreak" else "DS FastPlace"
    if (enabled && fastBuildManager?.isGloballyEnabled(isBreak) == false) {
      player.sendMessage("$label はサーバー設定で無効化されています。")
      return
    }
    playerSettings.update(player.uniqueId) {
      if (isBreak) it.fastBreakEnabled = enabled else it.fastPlaceEnabled = enabled
      it.playerName = player.name
    }
    fastBuildManager?.syncPlayer(player)
    player.sendMessage("$label: ${if (enabled) "ON" else "OFF"}")
  }

  /** fplace / fbreakの引数をON/OFFへ解釈し、不正なら使用法を表示する。 */
  private fun setFastBuildMode(
      player: Player,
      argument: String?,
      argumentCount: Int,
      isBreak: Boolean,
  ) {
    val current =
        playerSettings.get(player.uniqueId).let {
          if (isBreak) it.fastBreakEnabled else it.fastPlaceEnabled
        }
    val enabled =
        booleanSetting(current, argument, argumentCount)
            ?: run {
              player.sendMessage("/ds ${if (isBreak) "fbreak" else "fplace"} [on|off|toggle]")
              return
            }
    writeFastBuildMode(player, enabled, isBreak)
  }

  /** Replace設定を保存し、Type設定を含む現在状態を表示する。 */
  private fun writeReplacementMode(player: Player, enabled: Boolean) {
    playerSettings.update(player.uniqueId) {
      it.replacementEnabled = enabled
      it.playerName = player.name
    }
    showReplacementStatus(player)
  }

  /** replaceの引数をON/OFFへ解釈し、不正なら使用法を表示する。 */
  private fun setReplacementMode(player: Player, argument: String?, argumentCount: Int) {
    val enabled =
        booleanSetting(
            playerSettings.get(player.uniqueId).replacementEnabled,
            argument,
            argumentCount,
        )
            ?: run {
              player.sendMessage("/ds replace [on|off|toggle]")
              return
            }
    writeReplacementMode(player, enabled)
  }

  /** Type Replaceの方式を保存し、Replace全体の状態を表示する。 */
  private fun writeTypeReplacementMode(player: Player, mode: TypeReplaceMode) {
    playerSettings.update(player.uniqueId) {
      it.typeReplacementMode = mode
      it.playerName = player.name
    }
    showReplacementStatus(player)
  }

  /** 引数なしなら次の方式へ進め、引数ありなら方式名として解釈する。 */
  private fun setTypeReplacementMode(player: Player, argument: String?, argumentCount: Int) {
    val mode =
        when {
          argumentCount == 2 -> playerSettings.get(player.uniqueId).typeReplacementMode.next()
          argumentCount == 3 -> TypeReplaceMode.parse(argument ?: "")
          else -> null
        }
            ?: run {
              player.sendMessage("/ds replace type <off|strict|compatible>")
              return
            }
    writeTypeReplacementMode(player, mode)
  }

  /** updateの引数をON/OFFへ解釈し、UpdateModeの共通設定経路へ渡す。 */
  private fun setUpdateMode(player: Player, argument: String?, argumentCount: Int) {
    val enabled =
        booleanSetting(playerSettings.get(player.uniqueId).updateEnabled, argument, argumentCount)
            ?: run {
              player.sendMessage("/ds update [on|off|toggle]")
              return
            }
    updateMode.setPersonal(player, enabled)
  }

  /** on・off・toggleをBooleanへ変換する。on/offは引数一つだけを受理し、toggleは従来どおり後続引数を無視する。 */
  private fun booleanSetting(current: Boolean, argument: String?, argumentCount: Int): Boolean? =
      when {
        argumentCount == 1 || argument.equals("toggle", true) -> !current
        argumentCount == 2 && argument.equals("on", true) -> true
        argumentCount == 2 && argument.equals("off", true) -> false
        else -> null
      }

  /** Replace、Type Replace、一括停止を一行で確認できるようにする。 */
  private fun showReplacementStatus(player: Player) {
    val configured = playerSettings.get(player.uniqueId)
    val replace = configured.replacementEnabled
    val type = configured.typeReplacementMode
    // Type ReplaceはReplaceがOFFか一括停止中なら、設定値があっても動作しない。
    val inactive = if (configured.itemlessModesDisabled || !replace) " (inactive)" else ""
    player.sendMessage("DS Replace: ${if (replace) "ON" else "OFF"} | Type : ${type.name}$inactive")
  }

  /** PhaseBuildコマンド /ds phase , /dsp */
  private fun handlePhase(player: Player, args: List<String>) {
    val phase = phaseManager ?: return
    val sub = args.firstOrNull()?.lowercase()
    if (sub == null || sub == "toggle") {
      phase.toggle(player)
      return
    }
    when (sub) {
      "on" -> phase.enable(player)
      "off" -> phase.disable(player, notify = true)
      "scale" -> {
        val raw = args.getOrNull(1)
        if (raw == null) {
          player.sendMessage(Component.text("/dsp scale <0.1〜1.0>", NamedTextColor.YELLOW))
          return
        }
        val value = raw.toDoubleOrNull()
        if (value == null) {
          player.sendMessage(Component.text("数値を指定してください。", NamedTextColor.RED))
          return
        }
        if (value < PhaseSession.MIN_SCALE || value > PhaseSession.MAX_SCALE) {
          player.sendMessage(Component.text("scale は 0.1 〜 1.0 の範囲で指定してください。", NamedTextColor.RED))
          return
        }
        playerSettings.update(player.uniqueId) {
          it.phaseScale = value
          it.playerName = player.name
        }
        phase.applyScale(player, value)
        player.sendMessage(
            Component.text(
                "[DS PhaseBuild] Scale を %.2f に設定しました。".format(value),
                NamedTextColor.GREEN,
            )
        )
      }
      "margin" -> {
        val raw = args.getOrNull(1)
        if (raw == null) {
          player.sendMessage(Component.text("/dsp margin <0.0〜1.5>", NamedTextColor.YELLOW))
          return
        }
        val value = raw.toDoubleOrNull()
        if (value == null) {
          player.sendMessage(Component.text("数値を指定してください。", NamedTextColor.RED))
          return
        }
        if (value < PhaseSession.MIN_MARGIN || value > PhaseSession.MAX_MARGIN) {
          player.sendMessage(Component.text("margin は 0.0 〜 1.5 の範囲で指定してください。", NamedTextColor.RED))
          return
        }
        playerSettings.update(player.uniqueId) {
          it.phaseMargin = value
          it.playerName = player.name
        }
        player.sendMessage(
            Component.text(
                "[DS PhaseBuild] Margin を %.2f に設定しました。".format(value),
                NamedTextColor.GREEN,
            )
        )
      }
      "ghost" -> {
        val arg = args.getOrNull(1)
        val next =
            when {
              arg == null -> !playerSettings.get(player.uniqueId).phaseGhost
              arg.equals("on", true) -> true
              arg.equals("off", true) -> false
              else -> {
                player.sendMessage(Component.text("/dsp ghost <on|off>", NamedTextColor.YELLOW))
                return
              }
            }
        playerSettings.update(player.uniqueId) {
          it.phaseGhost = next
          it.playerName = player.name
        }
        phase.onGhostSettingChanged(player, next)
        player.sendMessage(
            Component.text(
                "[DS PhaseBuild] Ghost BlockDisplay: ${if (next) "ON" else "OFF"}",
                NamedTextColor.GREEN,
            )
        )
      }
      "status" -> {
        val configured = playerSettings.get(player.uniqueId)
        player.sendMessage(
            Component.text(
                "[DS PhaseBuild] 状態: %s | Scale: %.2f | Margin: %.2f | Ghost: %s | 透視中: %d blocks"
                    .format(
                        if (phase.isPhaseActive(player)) "ON" else "OFF",
                        configured.phaseScale,
                        configured.phaseMargin,
                        if (configured.phaseGhost) "ON" else "OFF",
                        phase.phasedBlockCount(player),
                    ),
                NamedTextColor.AQUA,
            )
        )
      }
      else ->
          player.sendMessage(
              Component.text(
                  "[DS PhaseBuild] /dsp [on | off | toggle | scale <0.1-1.0> | margin <0.0-1.5> | ghost <on|off> | status]",
                  NamedTextColor.YELLOW,
              )
          )
    }
  }

  private fun completePhaseArgument(subcommand: String, input: String): List<String> =
      when (subcommand.lowercase()) {
        "scale" -> matches(input, "0.25", "0.4", "0.5", "1.0")
        "margin" -> matches(input, "0.15", "0.25", "0.5", "1.0")
        "ghost" -> matches(input, "on", "off")
        else -> emptyList()
      }
}
