package icu.oyasai.games.weapons

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.GameMode
import org.bukkit.block.Sign
import org.bukkit.block.sign.Side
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

/** The shop number on the front of a sign, whether or not a weapon uses it. */
internal fun shopId(sign: Sign): Int? =
    DeviceInfo.signId(
        PlainTextComponentSerializer.plainText().serialize(sign.getSide(Side.FRONT).line(0))
    )

internal fun WeaponDefinition.soldAt(id: Int?): Boolean =
    b("SignShops.Enable") && i("SignShops.Sign_Gun_ID") == id
