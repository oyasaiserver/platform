package io.oyasai.directstate.whisk.input

import io.oyasai.directstate.edit.ToolItems
import io.oyasai.directstate.settings.PlayerSettingsStore
import io.oyasai.directstate.whisk.WhiskConfig
import io.oyasai.directstate.whisk.WhiskManager
import io.oyasai.directstate.whisk.WhiskPreviewMode
import io.oyasai.directstate.whisk.WhiskSession
import io.oyasai.directstate.whisk.WhiskToolType
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.entity.Player

// /dsw・/ds whisk のコマンドとタブ補完
internal class WhiskCommandHandler(
    private val manager: WhiskManager,
    private val config: WhiskConfig,
    private val playerSettings: PlayerSettingsStore,
    private val tools: ToolItems,
) {
  fun handleCommand(player: Player, args: List<String>) {
    if (args.isEmpty()) {
      showStatus(player)
      return
    }

    val firstArg = args.first()
    if (WhiskFlags.isFlagToken(firstArg)) {
      handleFlags(player, args)
      return
    }

    val session = manager.session(player)
    when (firstArg.lowercase()) {
      "wand" -> manager.giveWand(player)
      "menu",
      "tools" -> manager.openToolMenu(player)
      "move" -> switchTool(player, session, WhiskToolType.MOVE)
      "clone" -> switchTool(player, session, WhiskToolType.CLONE)
      "stack" -> switchTool(player, session, WhiskToolType.STACK)
      "smear" -> switchTool(player, session, WhiskToolType.SMEAR)
      "extrude" -> handleExtrude(player, session, args)
      "scale" -> switchTool(player, session, WhiskToolType.SCALE)
      "paste" -> runPaste(player, session)
      "magic" -> handleMagic(player, session, args)
      "step" -> handleStep(player, session, args)
      "preview" -> handlePreview(player, session, args)
      "outline" -> handleOutline(player, session, args)
      "bind" -> handleBind(player, args)
      "clear" -> {
        session.clearAll(player, true)
        WhiskFeedback.notifySelectionCleared(player)
        session.sendActionBar(player)
      }
      "help" -> showHelp(player)
      else ->
          WhiskFeedback.sendChatUsage(
              player,
              "/dsw [wand|menu|move|clone|stack|smear|extrude|scale|paste|magic|step|preview|outline|bind|clear|-a|-e|-b|-s|-k|help]",
          )
    }
  }

  fun tabComplete(args: List<String>): List<String> {
    if (args.size == 1) {
      val prefix = args[0].lowercase()
      return TAB_SUBCOMMANDS.filter { it.startsWith(prefix) }
    }
    if (args.size == 2) {
      val subCommand = args[0].lowercase()
      val prefix = args[1].lowercase()
      return when (subCommand) {
        "preview" -> listOf("greedy", "outline").filter { it.startsWith(prefix) }
        "bind" -> listOf("manual", "auto").filter { it.startsWith(prefix) }
        "magic" ->
            intPresets(
                listOf(3, 5, 10, 20, 50, 100),
                config.magicMaxRadius,
                prefix,
                includeSize = false,
            )
        "extrude" ->
            intPresets(
                listOf(4, 8, 16, 32, 64),
                config.extrudeMaxRadius,
                prefix,
                includeSize = false,
            )
        "step" -> intPresets(listOf(5, 10, 16, 32), config.maxBigStep, prefix, includeSize = true)
        "outline" ->
            Material.entries
                .filter { it.isBlock && !it.isAir }
                .map { it.name.lowercase() }
                .filter { it.startsWith(prefix) }
                .take(30)
        else -> emptyList()
      }
    }
    return emptyList()
  }

  private fun handleFlags(player: Player, args: List<String>) {
    when (val parsed = WhiskFlags.parseFlags(args)) {
      is WhiskFlags.ParseResult.Invalid -> {
        WhiskFeedback.sendChatError(
            player,
            "不明なフラグ: -${parsed.badChar}（使用可能: -a -e -b -s -k / 全OFF: -）",
        )
      }
      is WhiskFlags.ParseResult.Valid -> {
        val active = WhiskFlags.SUPPORTED.filter { it in parsed.flags }
        playerSettings.update(player.uniqueId) { settings ->
          WhiskFlags.applyFlags(settings, active)
          settings.playerName = player.name
        }
        manager.onSettingsChanged(player)
        val body =
            if (active.isEmpty()) {
              Component.text("フラグ解除", NamedTextColor.GRAY)
            } else {
              val flagToken = "-${active.joinToString("")}"
              val labels = active.joinToString("・") { WhiskFlags.label(it) }
              Component.text(flagToken, NamedTextColor.AQUA)
                  .append(Component.text(" ($labels)", NamedTextColor.GRAY))
            }
        WhiskFeedback.sendChatInfo(player, body)
      }
    }
  }

  private fun switchTool(player: Player, session: WhiskSession, toolType: WhiskToolType) {
    session.setTool(player, toolType)
    val heldItem = player.inventory.itemInMainHand
    if (tools.isWhiskTool(heldItem)) {
      tools.updateWhiskWandName(heldItem, toolType)
    }
  }

  private fun runPaste(player: Player, session: WhiskSession) {
    if (!tools.isWhiskTool(player.inventory.itemInMainHand)) {
      WhiskFeedback.notifyError(player, "ワンドを手に持つ")
      return
    }
    session.startClipboardPaste(player)
  }

  private fun handleExtrude(player: Player, session: WhiskSession, args: List<String>) {
    if (args.size < 2) {
      switchTool(player, session, WhiskToolType.EXTRUDE)
      return
    }
    val maxRadius = config.extrudeMaxRadius
    val radius = args[1].toIntOrNull()
    if (radius == null || radius < 1 || radius > maxRadius) {
      WhiskFeedback.sendChatUsage(player, "/dsw extrude [1..$maxRadius]")
      return
    }
    playerSettings.update(player.uniqueId) {
      it.whiskExtrudeRadius = radius
      it.playerName = player.name
    }
    WhiskFeedback.sendChatInfo(player, "押し出し半径: $radius")
    session.sendActionBar(player)
  }

  private fun handleMagic(player: Player, session: WhiskSession, args: List<String>) {
    val maxRadius = config.magicMaxRadius
    if (args.size < 2) {
      val currentRadius = session.resolveMagicRadius(playerSettings.get(player.uniqueId))
      WhiskFeedback.sendChatInfo(player, "Magic半径: $currentRadius (最大 $maxRadius)")
      return
    }
    val radius = args[1].toIntOrNull()
    if (radius == null || radius < 1 || radius > maxRadius) {
      WhiskFeedback.sendChatUsage(player, "/dsw magic <1..$maxRadius>")
      return
    }
    playerSettings.update(player.uniqueId) {
      it.whiskMagicRadius = radius
      it.playerName = player.name
    }
    WhiskFeedback.sendChatInfo(player, "Magic半径: $radius")
  }

  private fun handleStep(player: Player, session: WhiskSession, args: List<String>) {
    val maxStep = config.maxBigStep
    if (args.size < 2) {
      val currentStep = session.resolveBigStep(playerSettings.get(player.uniqueId))
      val label = if (currentStep <= 0) "選択サイズ分" else currentStep.toString()
      WhiskFeedback.sendChatInfo(player, "Shift時移動量: $label (最大 $maxStep)")
      return
    }
    if (args[1].equals("size", ignoreCase = true)) {
      playerSettings.update(player.uniqueId) {
        it.whiskBigStep = 0
        it.playerName = player.name
      }
      WhiskFeedback.sendChatInfo(player, "Shift時移動量: 選択サイズ分")
      return
    }
    val step = args[1].toIntOrNull()
    if (step == null || step < 1 || step > maxStep) {
      WhiskFeedback.sendChatUsage(player, "/dsw step <1..$maxStep|size>")
      return
    }
    playerSettings.update(player.uniqueId) {
      it.whiskBigStep = step
      it.playerName = player.name
    }
    WhiskFeedback.sendChatInfo(player, "Shift時移動量: $step")
  }

  private fun handlePreview(player: Player, session: WhiskSession, args: List<String>) {
    if (args.size < 2) {
      session.togglePreviewMode(player)
      return
    }
    val mode = WhiskPreviewMode.parse(args[1])
    if (mode == null) {
      WhiskFeedback.sendChatUsage(player, "/dsw preview <greedy|outline>")
      return
    }
    session.setPreviewMode(player, mode)
  }

  private fun handleOutline(player: Player, session: WhiskSession, args: List<String>) {
    if (args.size < 2) {
      val currentMaterial = playerSettings.get(player.uniqueId).whiskOutlineMaterial.lowercase()
      WhiskFeedback.sendChatInfo(player, "枠素材: $currentMaterial")
      return
    }
    val material = Material.matchMaterial(args[1])
    if (material == null || !material.isBlock || material.isAir) {
      WhiskFeedback.sendChatError(player, "無効なブロックです: ${args[1]}")
      return
    }
    session.setOutlineMaterial(player, material)
    WhiskFeedback.sendChatInfo(player, "枠素材: ${material.name.lowercase()}")
  }

  private fun handleBind(player: Player, args: List<String>) {
    val current = playerSettings.get(player.uniqueId).whiskExplicitBind
    val next =
        when {
          args.size < 2 -> !current
          args[1].equals("manual", ignoreCase = true) || args[1].equals("on", ignoreCase = true) ->
              true
          args[1].equals("auto", ignoreCase = true) || args[1].equals("off", ignoreCase = true) ->
              false
          else -> {
            WhiskFeedback.sendChatUsage(player, "/dsw bind [manual|auto]")
            return
          }
        }
    playerSettings.update(player.uniqueId) {
      it.whiskExplicitBind = next
      it.playerName = player.name
    }
    manager.onSettingsChanged(player)
    val label = if (next) "手動" else "自動"
    WhiskFeedback.sendChatInfo(player, "選択範囲バインド: $label")
  }

  private fun showStatus(player: Player) {
    val settings = playerSettings.get(player.uniqueId)
    val session = manager.session(player)
    val radius = session.resolveMagicRadius(settings)
    val extrudeRadius = session.resolveExtrudeRadius(settings)
    val step = session.resolveBigStep(settings).let { if (it <= 0) "選択サイズ分" else "$it" }

    player.sendMessage(Component.text("━━ DS Whisk ━━", NamedTextColor.GOLD))
    player.sendMessage(
        Component.text("モード: ", NamedTextColor.GRAY)
            .append(
                Component.text(
                    settings.whiskToolType.displayName,
                    WhiskActionBar.modeColor(settings.whiskToolType),
                )
            )
            .append(Component.text(" │ ", NamedTextColor.DARK_GRAY))
            .append(Component.text("表示: ", NamedTextColor.GRAY))
            .append(Component.text(settings.whiskPreviewMode.displayName, NamedTextColor.AQUA)),
    )
    player.sendMessage(
        Component.text("枠素材: ", NamedTextColor.GRAY)
            .append(Component.text(settings.whiskOutlineMaterial.lowercase(), NamedTextColor.WHITE))
            .append(Component.text(" │ ", NamedTextColor.DARK_GRAY))
            .append(Component.text("選択範囲バインド: ", NamedTextColor.GRAY))
            .append(
                Component.text(
                    if (settings.whiskExplicitBind) "手動" else "自動",
                    NamedTextColor.AQUA,
                ),
            ),
    )
    val activeFlags = WhiskFlags.activeFlags(settings)
    val flagsLine =
        Component.text("フラグ: ", NamedTextColor.GRAY)
            .append(
                if (activeFlags.isEmpty()) {
                  Component.text("なし", NamedTextColor.DARK_GRAY)
                } else {
                  Component.text("-${activeFlags.joinToString("")}", NamedTextColor.AQUA)
                },
            )
    player.sendMessage(flagsLine)
    player.sendMessage(
        Component.text("Magic半径: ", NamedTextColor.GRAY)
            .append(Component.text("$radius", NamedTextColor.WHITE))
            .append(Component.text(" │ ", NamedTextColor.DARK_GRAY))
            .append(Component.text("押し出し半径: ", NamedTextColor.GRAY))
            .append(Component.text("$extrudeRadius", NamedTextColor.WHITE))
            .append(Component.text(" │ ", NamedTextColor.DARK_GRAY))
            .append(Component.text("Shift時移動量: ", NamedTextColor.GRAY))
            .append(Component.text(step, NamedTextColor.WHITE)),
    )
    player.sendMessage(Component.text("/dsw wand, /dsw help", NamedTextColor.YELLOW))
  }

  private fun showHelp(player: Player) {
    player.sendMessage(Component.text("━━ DS Whisk ━━", NamedTextColor.GOLD))
    player.sendMessage(
        Component.text("/dsw wand", NamedTextColor.YELLOW)
            .append(Component.text("  Whisk Toolを取得", NamedTextColor.GRAY))
    )
    player.sendMessage(
        Component.text("/dsw move|clone|stack|smear|extrude|scale|paste", NamedTextColor.YELLOW)
            .append(Component.text("  モード切替・貼付", NamedTextColor.GRAY))
    )
    player.sendMessage(
        Component.text("/dsw -a|-e|-b|-s|-k|-", NamedTextColor.YELLOW)
            .append(Component.text("  フラグ設定（複合可: -ae / 全OFF: -）", NamedTextColor.GRAY))
    )
    player.sendMessage(
        Component.text("/dsw magic <半径>", NamedTextColor.YELLOW)
            .append(Component.text("  Magic Select 半径", NamedTextColor.GRAY))
    )
    player.sendMessage(
        Component.text("/dsw extrude [半径]", NamedTextColor.YELLOW)
            .append(Component.text("  押し出し切替・半径設定", NamedTextColor.GRAY))
    )
    player.sendMessage(
        Component.text("/dsw step <数値|size>", NamedTextColor.YELLOW)
            .append(Component.text("  Shift+ホイール移動量", NamedTextColor.GRAY))
    )
    player.sendMessage(
        Component.text("/dsw preview <greedy|outline>", NamedTextColor.YELLOW)
            .append(Component.text("  プレビュー方式切替", NamedTextColor.GRAY))
    )
    player.sendMessage(
        Component.text("/dsw outline <ブロック>", NamedTextColor.YELLOW)
            .append(Component.text("  アウトライン素材", NamedTextColor.GRAY))
    )
    player.sendMessage(
        Component.text("/dsw bind [manual|auto]", NamedTextColor.YELLOW)
            .append(Component.text("  WE選択のバインド方式", NamedTextColor.GRAY))
    )
    player.sendMessage(
        Component.text("/dsw clear", NamedTextColor.YELLOW)
            .append(Component.text("  選択・プレビュー解除", NamedTextColor.GRAY))
    )
  }

  private fun intPresets(
      presets: List<Int>,
      maxValue: Int,
      prefix: String,
      includeSize: Boolean,
  ): List<String> {
    val suggestions = ArrayList<String>()
    for (preset in presets) {
      if (preset <= maxValue && preset.toString().startsWith(prefix)) {
        suggestions.add(preset.toString())
      }
    }
    if (includeSize && "size".startsWith(prefix)) {
      suggestions.add("size")
    }
    return suggestions
  }

  companion object {
    private val TAB_SUBCOMMANDS =
        listOf(
            "wand",
            "menu",
            "move",
            "clone",
            "stack",
            "smear",
            "extrude",
            "scale",
            "paste",
            "magic",
            "step",
            "preview",
            "outline",
            "bind",
            "clear",
            "help",
            "-",
            "-a",
            "-e",
            "-b",
            "-s",
            "-k",
        )
  }
}
