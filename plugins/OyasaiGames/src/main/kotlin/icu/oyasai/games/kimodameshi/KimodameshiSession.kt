package icu.oyasai.games.kimodameshi

import icu.oyasai.games.OyasaiGamesPlugin
import icu.oyasai.games.inventory.InventoryProtection
import java.util.UUID
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

// 稼働中のセッションはモジュールだけが保持する。遅延処理も同じ状態を参照する。
internal class KimodameshiSession(val plugin: OyasaiGamesPlugin) {
  lateinit var store: KimodameshiStore
    private set

  lateinit var mechanics: KimodameshiMechanics
    private set

  val teams = linkedMapOf<UUID, String>()
  val discovery = linkedMapOf<UUID, Double>()
  val kills = linkedMapOf<UUID, Double>()
  val missions = mutableListOf<ItemStack>()
  val joined = linkedMapOf<String, MutableList<UUID>>()
  val participants = linkedSetOf<UUID>()
  val recovery = linkedMapOf<UUID, YamlConfiguration>()
  val restoring = mutableMapOf<UUID, YamlConfiguration>()
  // 同期保存が成功するまで残す。再試行ではその時点のセッションから作り直す。
  var runtimeDirty = false
  var state = "waiting"
    set(value) {
      if (field != value) runtimeDirty = true
      field = value
    }

  var inventoryCheckpointed = false
  var timer = 0
  var pending = 0
    set(value) {
      if (field != value) runtimeDirty = true
      field = value
    }

  var failed = false
    set(value) {
      if (field != value) runtimeDirty = true
      field = value
    }

  var ticks = 0L
  var enabled = false
    private set

  fun open(module: KimodameshiModule) {
    store = KimodameshiStore(java.io.File(plugin.dataFolder, "kimodameshi.db"))
    store.importLegacy(
        java.io.File(plugin.dataFolder.parentFile, "Skript/variables.csv"),
        plugin.logger,
    )
    store.recoveries().forEach { (id, text) ->
      InventoryProtection.acquire(id, "kimodameshi")
      recovery[id] = YamlConfiguration().apply { loadFromString(text) }
    }
    mechanics = KimodameshiMechanics(module)
    joined["normal"] = mutableListOf()
    joined["hunter"] = mutableListOf()
    joined["spectator"] = mutableListOf()
    loadRuntime()
    // Legacy runs have no proof that game items reached player data before a crash.
    val interrupted = state != recoveredKimodameshiState(state, inventoryCheckpointed)
    if (interrupted) applyRuntime(waitingRuntime())
    if (!active())
        recovery.forEach { (id, data) ->
          if (!data.getBoolean("pending")) {
            data.set("pending", true)
            data.set("earned", 0)
            data.set("reward", 0)
            persist(id)
          }
        }
    if (interrupted) persistRuntime()
    enabled = true
  }

  fun disable() {
    // 待機中・退出中のプレイヤーもSQLite退避を残す。次回有効化後に復元。
    val opened = enabled
    enabled = false
    // open が途中で失敗した場合、読みかけの状態を上書きしない。
    if (::store.isInitialized) store.use { if (opened) persistRuntime() }
  }

  fun later(ticks: Long, action: () -> Unit) {
    Bukkit.getScheduler().runTaskLater(plugin, Runnable { if (enabled) action() }, ticks)
  }

  fun active() = state == "grace" || state == "playing"

  fun participant(p: Player) = p.uniqueId in participants

  fun team(p: Player) = teams[p.uniqueId]?.lowercase()

  fun location(x: Double, y: Double, z: Double) = Location(Bukkit.getWorld("flat"), x, y, z)

  fun start() = location(1325.0, 26.0, -3059.0)

  fun console(command: String) {
    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)
  }

  fun broadcast(message: String) {
    Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(message))
  }

  fun players() = participants.mapNotNull { Bukkit.getPlayer(it) }

  fun nameHidden(p: Player) {
    console("minecraft:team join mg_name_hidden ${p.name}")
  }

  fun updateScoreboard() {
    console(
        "scoreboard players set \"§f生存中\" minigame_left ${players().count { team(it) == "runner" }}"
    )
    console("scoreboard objectives setdisplay sidebar minigame_left")
  }

  fun hideScoreboard() {
    console("scoreboard objectives setdisplay sidebar")
    console("scoreboard players reset \"§f生存中\" minigame_left")
  }

  fun clearItems(p: Player) {
    p.inventory.clear()
  }

  fun giveMission(p: Player, last: String) {
    mechanics.giveMission(p, last)
  }
}
