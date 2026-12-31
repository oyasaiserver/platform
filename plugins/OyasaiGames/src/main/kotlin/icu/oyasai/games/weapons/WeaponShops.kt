package icu.oyasai.games.weapons

import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

internal fun WeaponDevices.buy(player: Player, w: WeaponDefinition) {
  if (disabled(player.world) || player.gameMode == GameMode.CREATIVE) return
  val (id, amount) = DeviceInfo.price(w.s("SignShops.Price")) ?: return
  val material = WeaponMaterials.resolve(id) ?: return
  val price = ItemStack(material, amount)
  if (!player.inventory.containsAtLeast(price, amount) || player.inventory.firstEmpty() < 0) return
  player.inventory.removeItem(price)
  player.inventory.addItem(catalog.create(w))
}
