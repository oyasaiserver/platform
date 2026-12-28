package io.oyasai.anybuilder.runtime

import java.util.UUID
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.Player

interface VehicleEntityData {
  val bodyArmorStands: MutableList<ArmorStand>
  val seatArmorStands: MutableMap<Pair<Int, Entity>, *>
  val seatHitboxes: Map<UUID, Interaction>
  val seatMountByHitbox: Map<UUID, Entity>
  val displayAnchor: BlockDisplay?
  val displayList: MutableSet<Display>
  var exit: Boolean
  var owner: UUID?
  val summoner: Player?

  fun exitTask()

  fun getCarPlayers(): List<Player> =
      seatArmorStands.keys.flatMap { it.second.passengers }.filterIsInstance<Player>()
}

interface VehicleBaseData {
  val name: String

  fun isEmpty(): Boolean
}
