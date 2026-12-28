package icu.oyasai.games.slot

import icu.oyasai.games.OyasaiGamesPlugin
import java.io.File
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.block.Block
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player

internal class SlotCatalog(private val plugin: OyasaiGamesPlugin, private val folder: File) {
  var config = YamlConfiguration()
    private set

  var machines: Map<UUID, SlotMachine> = linkedMapOf()
    private set

  private val players = mutableMapOf<UUID, YamlConfiguration>()
  private val unreadablePlayers = mutableSetOf<UUID>()

  fun load(hasActiveSpins: Boolean) {
    check(!hasActiveSpins) { "抽選中はreloadできません。" }
    val nextConfig = loadSlotYaml(File(folder, "config.yml"))
    auditSlotKeys(
        nextConfig,
        setOf(
            "luckLevelToPercentConversion",
            "badLuckLevelToPercentConversion",
            "noPermissionNeededForDefaultAccess",
            "permissionDenied",
            "notEnoughMoney",
            "showItemName",
            "defaultWinMessage",
            "defaultLossMessage",
            "goodLuck",
            "debug",
            "pluginVersion",
            "language",
            "backupMachinesOnPluginUnload",
            "anonymouslyReportExceptionsToDeveloper",
            "enableLanguageOTAUpdates",
            "adminToolMaterial",
            "notEnoughCoinsEngineCurrency",
            "notEnoughTokens",
            "notEnoughGamePoints",
            "notEnoughTokensManager",
        ),
        "config",
        plugin.logger,
    )
    winChance(
        0.0,
        0,
        0,
        nextConfig.getDouble("luckLevelToPercentConversion", 12.5),
        nextConfig.getDouble("badLuckLevelToPercentConversion", -12.5),
    )
    val next = linkedMapOf<UUID, SlotMachine>()
    for (file in
        File(folder, "machines")
            .listFiles()
            .orEmpty()
            .filter { it.extension == "yml" }
            .sortedBy { it.name }) {
      try {
        val machine = loadSlotMachine(file, plugin.logger)
        require(!next.containsKey(machine.id)) { "duplicate machineUUID" }
        next[machine.id] = machine
      } catch (failure: Exception) {
        plugin.logger.warning(
            "slot: 台ファイルを読み込めません (index=${next.size}): ${failure.message?.substringBefore('\n')}"
        )
      }
    }
    val links =
        next.values
            .filter { it.yaml.getString("machineType") == "BLOCK_LINK" }
            .associate { it.id to UUID.fromString(it.yaml.getString("linkTo")) }
    for (id in links.keys) {
      try {
        require(next.containsKey(resolveSlotLink(id, links))) { "linkTo target missing" }
      } catch (failure: Exception) {
        next.remove(id)
        plugin.logger.warning("slot: linkToを解決できない台を無効化しました。")
      }
    }
    for (player in Bukkit.getOnlinePlayers()) if (
        player.openInventory.topInventory.holder is SlotView
    )
        player.closeInventory()
    machines = next
    config = nextConfig
    players.clear()
    unreadablePlayers.clear()
    var count = 0
    for (file in File(folder, "players").listFiles().orEmpty().filter { it.extension == "yml" }) {
      val id = runCatching { UUID.fromString(file.nameWithoutExtension) }.getOrNull()
      if (id == null) {
        plugin.logger.warning("slot: プレイヤーファイル名がUUIDではありません。")
        continue
      }
      try {
        val yaml = loadSlotYaml(file)
        // SlotMachine's v2 serializer includes these metadata fields alongside cooldowns.
        auditSlotKeys(
            yaml,
            setOf("machines", "slotCooldownFormat", "version", "playerUUID"),
            "player",
            plugin.logger,
        )
        if (yaml.contains("playerUUID")) {
          require(UUID.fromString(yaml.getString("playerUUID")) == id) { "playerUUID mismatch" }
        }
        require(
            yaml.getString("slotCooldownFormat") in setOf(null, "epoch-millis/duration-seconds")
        ) {
          "slotCooldownFormat"
        }
        yaml.getConfigurationSection("machines")?.let { entries ->
          for (key in entries.getKeys(false)) {
            UUID.fromString(key)
            val entry = entries.getConfigurationSection(key) ?: error("machines entry")
            auditSlotKeys(
                entry,
                setOf("lastUsed", "cooldownDuration"),
                "player.machines",
                plugin.logger,
            )
            require(entry.isLong("lastUsed") || entry.isInt("lastUsed")) { "lastUsed" }
            require(entry.isLong("cooldownDuration") || entry.isInt("cooldownDuration")) {
              "cooldownDuration"
            }
            if (yaml.getString("slotCooldownFormat") != "epoch-millis/duration-seconds") {
              val (timestamp, duration) =
                  convertLegacyCooldown(
                      entry.getLong("lastUsed"),
                      entry.getLong("cooldownDuration"),
                      plugin.config.getString("games.slot.legacy-last-used-unit", "")!!,
                      plugin.config.getString("games.slot.legacy-cooldown-duration-unit", "")!!,
                  )
              entry.set("lastUsed", timestamp)
              entry.set("cooldownDuration", duration)
            }
            remainingCooldown(
                entry.getLong("lastUsed"),
                entry.getLong("cooldownDuration"),
                System.currentTimeMillis(),
            )
          }
        }
        yaml.set("slotCooldownFormat", "epoch-millis/duration-seconds")
        players[id] = yaml
        count++
      } catch (failure: Exception) {
        unreadablePlayers.add(id)
        plugin.logger.warning(
            "slot: クールダウンを読み込めないプレイヤーのプレイを停止しました: ${failure.message?.substringBefore('\n')}"
        )
      }
    }
    plugin.logger.info(
        "slot: 台=${machines.size}, cooldownファイル=$count, 読み込めないプレイヤー=${unreadablePlayers.size}"
    )
  }

  fun target(machine: SlotMachine): SlotMachine {
    val links =
        machines.values
            .filter { it.yaml.getString("machineType") == "BLOCK_LINK" }
            .associate { it.id to UUID.fromString(it.yaml.getString("linkTo")) }
    return machines.getValue(resolveSlotLink(machine.id, links))
  }

  fun at(block: Block): SlotMachine? =
      machines.values.firstOrNull {
        it.yaml.getString("worldUID") == block.world.uid.toString() &&
            it.yaml.getInt("blockX") == block.x &&
            it.yaml.getInt("blockY") == block.y &&
            it.yaml.getInt("blockZ") == block.z
      }

  fun permitted(player: Player, machine: SlotMachine): Boolean {
    val permission = machine.yaml.getString("guiPermission", "slotmachine.access.default")!!
    return (permission == "slotmachine.access.default" &&
        config.getBoolean("noPermissionNeededForDefaultAccess")) || player.hasPermission(permission)
  }

  fun playerData(id: UUID): YamlConfiguration {
    check(id !in unreadablePlayers) { "プレイヤーのクールダウンを読み込めません。" }
    return players.getOrPut(id) {
      YamlConfiguration().apply { set("slotCooldownFormat", "epoch-millis/duration-seconds") }
    }
  }

  fun backupOnDisable() {
    if (config.getBoolean("backupMachinesOnPluginUnload")) {
      runCatching {
            val backup = File(folder, "machinesLastBackup")
            backup.mkdirs()
            for (file in
                File(folder, "machines").listFiles().orEmpty().filter {
                  it.extension == "yml"
                }) java.nio.file.Files.copy(
                file.toPath(),
                File(backup, file.name).toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            )
          }
          .onFailure { plugin.logger.warning("slot: 台バックアップを保存できませんでした。") }
    }
  }
}
