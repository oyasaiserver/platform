package icu.oyasai.games.bar.service

import icu.oyasai.games.bar.config.BarSettings
import icu.oyasai.games.bar.item.DrinkItems
import icu.oyasai.games.bar.model.AlcoholType
import icu.oyasai.games.bar.util.giveOrDrop
import icu.oyasai.games.bar.util.mini
import icu.oyasai.games.bar.util.sendMini
import io.oyasai.economy.api.OyasaiEconomyApi
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

/** OyasaiEconomy（円）との連携: ドリンクの購入と、倒れたときに落とすお金 */
class BarEconomy(
    plugin: Plugin,
    private val settings: BarSettings,
    private val items: DrinkItems,
) {

  companion object {
    private const val CURRENCY = "yen"
  }

  private val moneyKey = NamespacedKey(plugin, "money_amount")
  private val ownerKey = NamespacedKey(plugin, "money_owner")

  /** 読み込み順や /plugman reload に左右されないよう、使うたびに取得する */
  private fun api(): OyasaiEconomyApi? =
      if (Bukkit.getPluginManager().isPluginEnabled("OyasaiEconomy")) {
        Bukkit.getServicesManager().load(OyasaiEconomyApi::class.java)
      } else {
        null
      }

  fun price(alcohol: AlcoholType): Long = settings.price(alcohol)

  /** 代金を支払って酒瓶を渡す。支払えなければ何も渡さず false */
  fun sell(player: Player, alcohol: AlcoholType): Boolean {
    if (!purchase(player, alcohol)) return false
    player.giveOrDrop(items.createDrink(alcohol))
    return true
  }

  /** 代金を支払う。支払えなかった場合は理由を伝えて false を返す */
  private fun purchase(player: Player, alcohol: AlcoholType): Boolean {
    val price = price(alcohol)
    if (price == 0L) return true

    val economy = api()
    val balance = economy?.balance(CURRENCY, player.uniqueId)
    if (economy == null || balance == null) {
      player.sendMini("<red>お金の仕組みが使えないため、購入できません。")
      return false
    }
    if (balance < price || !economy.withdraw(CURRENCY, player.uniqueId, price).accepted) {
      player.sendMini("<red>お金が足りません。（値段: ${economy.format(CURRENCY, price)}）")
      return false
    }
    player.sendMini("<gray>💰 ${economy.format(CURRENCY, price)} を支払いました。")
    return true
  }

  /** 倒れたときに所持金の一部をその場に落とす */
  fun dropMoney(player: Player) {
    if (!settings.economyEnabled) return
    val economy = api() ?: return
    val balance = economy.balance(CURRENCY, player.uniqueId) ?: return
    val amount = (balance * settings.moneyDropRate).toLong()
    if (amount <= 0L || !economy.withdraw(CURRENCY, player.uniqueId, amount).accepted) return

    val stack = ItemStack(Material.GOLD_NUGGET)
    val label = mini("<gold>💰 落とし物 ${economy.format(CURRENCY, amount)}</gold>")
    stack.editMeta {
      it.displayName(label)
      it.persistentDataContainer.set(moneyKey, PersistentDataType.LONG, amount)
      it.persistentDataContainer.set(
          ownerKey,
          PersistentDataType.STRING,
          player.uniqueId.toString(),
      )
    }
    val item = player.world.dropItemNaturally(player.location, stack)
    item.customName(label)
    item.isCustomNameVisible = true
    item.isInvulnerable = true
    player.sendMini("<red>💸 倒れた拍子に ${economy.format(CURRENCY, amount)} を落としてしまった！")
  }

  fun isMoney(item: Item): Boolean = moneyAmount(item.itemStack) != null

  /** 落とし物の合計金額（落とし物でなければ null） */
  private fun moneyAmount(stack: ItemStack): Long? =
      stack.itemMeta?.persistentDataContainer?.get(moneyKey, PersistentDataType.LONG)?.let {
        it * stack.amount
      }

  /** 落とし物を落とした人（記録がない・壊れていれば null） */
  private fun moneyOwner(stack: ItemStack): UUID? =
      stack.itemMeta?.persistentDataContainer?.get(ownerKey, PersistentDataType.STRING)?.let {
        runCatching { UUID.fromString(it) }.getOrNull()
      }

  /** 誰にも拾われずに消えてしまった落とし物は、落とした本人に払い戻す */
  fun refund(item: Item) {
    val stack = item.itemStack
    val amount = moneyAmount(stack) ?: return
    val owner = moneyOwner(stack) ?: return
    val economy = api() ?: return
    if (!economy.deposit(CURRENCY, owner, amount).accepted) return

    Bukkit.getPlayer(owner)
        ?.sendMini("<gold>💰 拾われなかった落とし物 ${economy.format(CURRENCY, amount)} が手元に戻ってきた。")
  }

  /** 落ちているお金を拾って入金する */
  fun pickUp(player: Player, item: Item) {
    val amount = moneyAmount(item.itemStack) ?: return
    val economy = api() ?: return
    if (!economy.deposit(CURRENCY, player.uniqueId, amount).accepted) return

    player.playPickupItemAnimation(item)
    item.remove()
    player.sendMini("<gold>💰 ${economy.format(CURRENCY, amount)} を拾った！")
  }
}
