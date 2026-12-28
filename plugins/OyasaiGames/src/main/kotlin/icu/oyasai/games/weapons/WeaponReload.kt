package icu.oyasai.games.weapons

import kotlin.math.max
import kotlin.math.min
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.*
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

internal fun WeaponCombat.rounds(item: ItemStack, w: WeaponDefinition, side: Boolean = false): Int {
  val key = if (w.accessory) attachmentAmmoKey else if (side) leftAmmoKey else catalog.ammoKey
  return item.itemMeta.persistentDataContainer.get(key, PersistentDataType.INTEGER)
      ?: (if (!w.accessory)
          item.itemMeta.displayName()?.let {
            WeaponNames.rounds(PlainTextComponentSerializer.plainText().serialize(it), side)
          }
      else null)
      ?: if (w.config.contains("Reload.Starting_Amount")) w.i("Reload.Starting_Amount")
      else w.i("Reload.Reload_Amount")
}

internal fun WeaponCombat.setRounds(
    item: ItemStack,
    w: WeaponDefinition,
    count: Int,
    side: Boolean = false,
    reloading: Boolean = false,
) {
  val meta = item.itemMeta
  meta.persistentDataContainer.set(
      if (w.accessory) attachmentAmmoKey else if (side) leftAmmoKey else catalog.ammoKey,
      PersistentDataType.INTEGER,
      max(0, count),
  )
  val main = catalog.identify(item) ?: w
  meta.persistentDataContainer.set(catalog.key, PersistentDataType.STRING, main.id)
  val name = color(main.s("Item_Information.Item_Name"))
  val action =
      meta.persistentDataContainer.get(catalog.actionKey, PersistentDataType.STRING)
          ?: if (main.s("Firearm_Action.Type").isNotEmpty())
              meta.displayName()?.let {
                WeaponNames.actionMarker(PlainTextComponentSerializer.plainText().serialize(it))
              } ?: "▪"
          else null
  if (action != null)
      meta.persistentDataContainer.set(catalog.actionKey, PersistentDataType.STRING, action)
  meta.displayName(
      LegacyComponentSerializer.legacySection()
          .deserialize(
              weaponAmmoName(
                  name,
                  action,
                  count,
                  if (w.b("Shooting.Dual_Wield")) (if (side) count else rounds(item, w, true))
                  else null,
                  if (w.b("Shooting.Dual_Wield") && side) rounds(item, w) else count,
                  reloading,
              )
          )
          .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
  )
  item.itemMeta = meta
}

private fun WeaponCombat.setAction(
    item: ItemStack,
    w: WeaponDefinition,
    value: String,
    reloading: Boolean = false,
) {
  val meta = item.itemMeta
  meta.persistentDataContainer.set(catalog.actionKey, PersistentDataType.STRING, value)
  item.itemMeta = meta
  if (w.b("Reload.Enable")) setRounds(item, w, rounds(item, w), reloading = reloading)
}

internal fun WeaponCombat.consume(player: Player, w: WeaponDefinition, side: Boolean): Boolean {
  val item = player.inventory.itemInMainHand
  val ammoPerShot = WeaponObservedOverrides.forWeapon(w.id)?.ammoPerShot ?: 1
  val needInventoryAmmo =
      requiresInventoryAmmo(
          w.b("Ammo.Enable"),
          w.b("Reload.Enable"),
          w.b("Reload.Take_Ammo_On_Reload"),
      )
  if (needInventoryAmmo) {
    if (ammoCount(player, w) < ammoPerShot) {
      effects.sounds(w.s("Ammo.Sounds_Shoot_With_No_Ammo"), player.location)
      return false
    }
  }
  if (w.b("Reload.Enable")) {
    val count = rounds(item, w, side)
    if (count <= 0) {
      effects.sounds(w.s("Reload.Dual_Wield.Sounds_Shoot_With_No_Ammo"), player.location)
      reload(player, w)
      return false
    }
    setRounds(item, w, count - ammoPerShot, side)
    if (count == 1) {
      effects.sounds(w.s("Reload.Sounds_Out_Of_Ammo"), player.location)
    }
  }
  if (w.b("Extras.One_Time_Use")) item.amount--
  player.inventory.setItemInMainHand(item)
  if (needInventoryAmmo) {
    takeAmmo(player, w, ammoPerShot)
  }
  return true
}

private fun WeaponCombat.ammoCount(player: Player, w: WeaponDefinition): Int =
    player.inventory.storageContents.filterNotNull().filter { isAmmo(it, w) }.sumOf { it.amount }

private fun WeaponCombat.isAmmo(item: ItemStack, w: WeaponDefinition): Boolean =
    item.type == WeaponMaterials.resolve(w.s("Ammo.Ammo_Item_ID"))

private fun WeaponCombat.takeAmmo(player: Player, w: WeaponDefinition, amount: Int): Int {
  var remaining = amount
  val contents = player.inventory.storageContents
  for (slot in contents.indices) {
    val item = contents[slot]
    if (item == null || !isAmmo(item, w)) continue
    val take = min(remaining, item.amount)
    item.amount -= take
    player.inventory.setItem(slot, if (item.amount == 0) null else item)
    remaining -= take
    if (remaining == 0) break
  }
  if (ammoCount(player, w) == 0) effects.sounds(w.s("Ammo.Sounds_Out_Of_Ammo"), player.location)
  return amount - remaining
}

internal fun WeaponCombat.beginReload(player: Player, w: WeaponDefinition) {
  if (closed || !w.b("Reload.Enable") || busy.containsKey(player.uniqueId)) return
  val item = player.inventory.itemInMainHand
  if (
      weapon(player)?.id != w.id ||
          player.world.name in catalog.general.getStringList("Disabled_Worlds")
  )
      return
  if (item.amount > 1 && catalog.general.getBoolean("Merged_Reload.Disable")) {
    player.sendMessage(color(catalog.general.getString("Merged_Reload.Message_Denied").orEmpty()))
    effects.sounds(
        catalog.general.getString("Merged_Reload.Sounds_Denied").orEmpty(),
        player.location,
    )
    return
  }
  val capacity = w.i("Reload.Reload_Amount")
  val dual = w.b("Shooting.Dual_Wield")
  val rightNeeded = capacity - rounds(item, w)
  val leftNeeded = if (dual) capacity - rounds(item, w, true) else 0
  if (rightNeeded <= 0 && leftNeeded <= 0) return
  val physical = w.b("Ammo.Enable") && w.b("Reload.Take_Ammo_On_Reload")
  if (physical && ammoCount(player, w) <= 0) {
    effects.sounds(w.s("Ammo.Sounds_Shoot_With_No_Ammo"), player.location)
    return
  }
  unzoom(player)
  cancelFiring(player)
  val stamp = ++generation
  busy[player.uniqueId] = stamp
  val slot = player.inventory.heldItemSlot
  val action =
      if (dual || w.accessory || w.b("Item_Information.Melee_Mode")) ""
      else reloadActionType(w.s("Firearm_Action.Type"))
  val open = if (action.isEmpty()) 0 else w.i("Firearm_Action.Open_Duration")
  val close = if (action.isEmpty()) 0 else w.i("Firearm_Action.Close_Duration")
  val single = dual && (rightNeeded <= 0 || leftNeeded <= 0)
  val duration =
      if (single) w.i("Reload.Dual_Wield.Single_Reload_Duration") else w.i("Reload.Reload_Duration")
  markReloading(item, true)
  if (action.isNotEmpty()) {
    val current =
        item.itemMeta.persistentDataContainer.get(catalog.actionKey, PersistentDataType.STRING)
            ?: "▪"
    setAction(item, w, reloadOpenSymbol(action, current), reloading = true)
    effects.sounds(w.s("Firearm_Action.Sound_Open"), player.location)
  }
  fun valid(): Boolean =
      !closed &&
          player.isOnline &&
          busy[player.uniqueId] == stamp &&
          player.inventory.heldItemSlot == slot &&
          weapon(player)?.id == w.id
  fun finish() {
    if (!valid()) return
    if (action.isNotEmpty()) {
      effects.sounds(w.s("Firearm_Action.Sound_Close"), player.location)
      setAction(player.inventory.itemInMainHand, w, "▪", reloading = true)
    }
    schedule(close.toLong()) {
      if (valid()) {
        busy.remove(player.uniqueId)
        markReloading(player.inventory.itemInMainHand, false)
        cooldown[token(player, w)] = now() + w.i("Firearm_Action.Close_Shoot_Delay")
        effects.reload(w, player)
      }
    }
  }
  fun load(side: Boolean): Boolean {
    val held = player.inventory.itemInMainHand
    val needed = capacity - rounds(held, w, side)
    if (needed <= 0) return false
    val count =
        reloadTransfer(
            needed,
            if (physical) ammoCount(player, w) else needed,
            physical && w.b("Reload.Take_Ammo_As_Magazine"),
            w.b("Reload.Reload_Bullets_Individually"),
        )
    if (count <= 0) return false
    if (physical) takeAmmo(player, w, if (w.b("Reload.Take_Ammo_As_Magazine")) 1 else count)
    setRounds(held, w, rounds(held, w, side) + count, side, reloading = true)
    player.inventory.setItemInMainHand(held)
    return true
  }
  fun step() {
    if (!valid()) return
    effects.sounds(
        w.s(if (single) "Reload.Dual_Wield.Sounds_Single_Reload" else "Reload.Sounds_Reloading"),
        player.location,
    )
    schedule(duration.toLong()) {
      if (valid()) {
        val loaded = load(false) or (dual && load(true))
        val held = player.inventory.itemInMainHand
        if (
            loaded &&
                w.b("Reload.Reload_Bullets_Individually") &&
                rounds(held, w) < capacity &&
                (!physical || ammoCount(player, w) > 0)
        )
            step()
        else finish()
      }
    }
  }
  schedule(open.toLong()) { if (valid()) step() }
}

internal fun WeaponCombat.actionAfterShot(player: Player, w: WeaponDefinition, side: Boolean) {
  if (w.b("Shooting.Dual_Wield") || w.accessory || w.b("Item_Information.Melee_Mode")) return
  val action = w.s("Firearm_Action.Type").lowercase()
  val item = player.inventory.itemInMainHand
  if (action == "slide" && rounds(item, w, side) == 0) setAction(item, w, "□")
  if (action !in setOf("bolt", "lever", "pump")) return
  val open = w.i("Firearm_Action.Open_Duration")
  val firingStamp = firingGeneration[player.uniqueId] ?: 0
  val slot = player.inventory.heldItemSlot
  fun valid(): Boolean =
      !closed &&
          player.isOnline &&
          weapon(player)?.id == w.id &&
          sameFiringSequence(
              firingStamp,
              firingGeneration[player.uniqueId] ?: 0,
              slot,
              player.inventory.heldItemSlot,
          )
  setAction(item, w, "□")
  effects.sounds(w.s("Firearm_Action.Sound_Open"), player.location)
  schedule(open.toLong()) {
    if (valid()) {
      setAction(player.inventory.itemInMainHand, w, "_")
      effects.sounds(w.s("Firearm_Action.Sound_Close"), player.location)
      schedule(w.i("Firearm_Action.Close_Duration").toLong()) {
        if (valid()) setAction(player.inventory.itemInMainHand, w, "▪")
      }
    }
  }
}

internal fun WeaponCombat.markReloading(item: ItemStack, loading: Boolean) {
  val meta = item.itemMeta ?: return
  val component = meta.displayName() ?: return
  val legacy = LegacyComponentSerializer.legacySection()
  val updated = legacy.serialize(component).removeSuffix("ᴿ") + if (loading) "ᴿ" else ""
  meta.displayName(
      legacy
          .deserialize(updated)
          .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
  )
  item.itemMeta = meta
}

internal fun WeaponCombat.clearReloadMarks(player: Player) {
  for (item in player.inventory.contents.filterNotNull()) {
    val plain =
        item.itemMeta?.displayName()?.let {
          PlainTextComponentSerializer.plainText().serialize(it)
        }
    if (plain?.endsWith("ᴿ") == true && catalog.identify(item) != null) markReloading(item, false)
  }
}
