package icu.oyasai.games.weapons

import kotlin.math.max
import org.bukkit.Material
import org.bukkit.entity.*

internal fun WeaponCombat.automatic(
    player: Player,
    w: WeaponDefinition,
    side: Boolean,
    key: String,
    shot: Int,
    firingStamp: Int,
) {
  // A cancelled sequence must not remove a newer sequence for the same weapon.
  if ((firingGeneration[player.uniqueId] ?: 0) != firingStamp) return
  if (closed || !player.isOnline || (auto[key] ?: -1) < now() || weapon(player)?.id != w.id) {
    auto.remove(key)
    autoStarted.remove(key)
    return
  }
  val observed = WeaponObservedOverrides.forWeapon(w.id)
  if (observed != null) {
    if (observed.shotDue(now())) trigger(player, w, side)
    schedule(1) { automatic(player, w, side, key, shot + 1, firingStamp) }
    return
  }
  trigger(player, w, side)
  val delay =
      automaticShotTick(shot + 1, w.i("Fully_Automatic.Fire_Rate")) -
          automaticShotTick(shot, w.i("Fully_Automatic.Fire_Rate"))
  schedule(delay.toLong()) { automatic(player, w, side, key, shot + 1, firingStamp) }
}

internal fun WeaponCombat.trigger(player: Player, w: WeaponDefinition, side: Boolean = false) {
  val key = token(player, w, side)
  if (now() < (cooldown[key] ?: 0) || busy.containsKey(player.uniqueId)) return
  if (!ready(player, w)) return
  val count = if (w.b("Burstfire.Enable")) max(1, w.i("Burstfire.Shots_Per_Burst")) else 1
  val burstDelay = max(0, w.i("Burstfire.Delay_Between_Shots_In_Burst"))
  cooldown[key] = now() + max(1, shotDelay(w))
  val firingStamp = firingGeneration[player.uniqueId] ?: 0
  val slot = player.inventory.heldItemSlot
  repeat(count) { index ->
    val fire = {
      if (
          !closed &&
              player.isOnline &&
              sameFiringSequence(
                  firingStamp,
                  firingGeneration[player.uniqueId] ?: 0,
                  slot,
                  player.inventory.heldItemSlot,
              ) &&
              !busy.containsKey(player.uniqueId) &&
              weapon(player)?.id == w.id &&
              ready(player, w)
      ) {
        if (consume(player, w, side)) {
          shoot(player, w)
          actionAfterShot(player, w, side)
        }
      }
    }
    if (index == 0 || burstDelay == 0) fire() else schedule((index * burstDelay).toLong(), fire)
  }
}

internal fun WeaponCombat.ready(player: Player, w: WeaponDefinition): Boolean {
  if (player.world.name in catalog.general.getStringList("Disabled_Worlds")) return false
  val main = catalog.identify(player.inventory.itemInMainHand) ?: return false
  for (group in
      main
          .s("Item_Information.Inventory_Control")
          .split(',')
          .map(String::trim)
          .filter(String::isNotEmpty)) {
    val settings = catalog.general.getConfigurationSection("Inventory_Control.$group") ?: continue
    val count =
        (0..8).count { slot ->
          catalog
              .identify(player.inventory.getItem(slot))
              ?.s("Item_Information.Inventory_Control")
              ?.split(',')
              ?.map(String::trim)
              ?.contains(group) == true
        }
    if (count > settings.getInt("Limit")) {
      player.sendMessage(color(settings.getString("Message_Exceeded").orEmpty()))
      effects.sounds(settings.getString("Sounds_Exceeded").orEmpty(), player.location)
      return false
    }
  }
  if (w.b("Extras.Disable_Underwater") && player.eyeLocation.block.type == Material.WATER)
      return false
  if (
      !w.b("Shooting.Dual_Wield") &&
          w.b("Scope.Enable") &&
          w.b("Scope.Zoom_Before_Shooting") &&
          !zoomed.containsKey(player.uniqueId)
  )
      return false
  return true
}

private fun WeaponCombat.shotDelay(w: WeaponDefinition): Int =
    firearmShotDelay(
        w.s("Firearm_Action.Type"),
        w.i("Shooting.Delay_Between_Shots"),
        w.i("Firearm_Action.Open_Duration"),
        w.i("Firearm_Action.Close_Duration"),
        w.i("Firearm_Action.Close_Shoot_Delay"),
        w.b("Shooting.Dual_Wield") || w.accessory,
    )
