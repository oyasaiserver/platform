package icu.oyasai.games.tntrun

import java.io.File
import java.util.UUID
import org.bukkit.boss.BossBar
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.scoreboard.Scoreboard

internal class RunMatch(val config: RunArena, folder: File) {
  var rules = RunRules(config.minimum, config.countdown, config.limit)
  var id = UUID.randomUUID()
  val terrain = RunTerrain(File(folder, "terrain/${config.name}.yml"), config)
  val members = linkedMapOf<UUID, RunMember>()
  val votes = hashSetOf<UUID>()
  val places = linkedMapOf<Int, MutableList<String>>()
  var regenUntil = 0L
  var bar: BossBar? = null
}

internal class RunMember(val player: Player, val match: RunMatch, val board: Scoreboard) {
  var spectator = false
}

internal class RunShopHolder : InventoryHolder {
  lateinit var contents: Inventory
  val offers = linkedMapOf<Int, String>()

  override fun getInventory() = contents
}
