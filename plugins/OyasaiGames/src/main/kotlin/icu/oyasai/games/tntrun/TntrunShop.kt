package icu.oyasai.games.tntrun

import icu.oyasai.games.pvp.saveYaml
import icu.oyasai.games.wholeMoney
import java.io.File
import java.util.UUID
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.event.block.*
import org.bukkit.event.entity.*
import org.bukkit.event.inventory.*
import org.bukkit.event.player.*
import org.bukkit.inventory.ItemStack

internal fun TntrunModule.openShop(p: RunMember) {
  check(!p.spectator && p.match.rules.phase in listOf(Phase.WAITING, Phase.COUNTDOWN)) {
    "待機中だけ購入できます"
  }
  check(
      global.getBoolean("shop.enabled", true) &&
          p.match.config.yaml.getBoolean("shop.enabled", true)
  ) {
    "ショップは無効です"
  }
  val holder = RunShopHolder()
  val size = global.getInt("shop.size", 27)
  require(size in 9..54 && size % 9 == 0)
  holder.contents =
      Bukkit.createInventory(
          holder,
          size,
          LegacyComponentSerializer.legacySection()
              .deserialize(colour(global.getString("shop.name", "TNTRun SHOP")!!)),
      )
  shop.getKeys(false).forEachIndexed { slot, key ->
    if (slot < size - 1) {
      validateOffer(key)
      val item = ItemStack(Material.FEATHER)
      item.itemMeta =
          item.itemMeta.also {
            it.displayName(itemText(colour(shop.getString("$key.name", key)!!)))
            it.lore(shop.getStringList("$key.lore").map { line -> itemText(colour(line)) })
          }
      holder.contents.setItem(slot, item)
      holder.offers[slot] = key
    }
  }
  val balance = ItemStack(Material.GOLD_INGOT)
  balance.itemMeta =
      balance.itemMeta.also {
        it.displayName(
            itemText(
                "${provider?.balance("yen", p.player.uniqueId) ?: 0L}${global.getString("currency.suffix"," coins")}"
            )
        )
      }
  holder.contents.setItem(size - 1, balance)
  p.player.openInventory(holder.contents)
}

internal fun TntrunModule.validateOffer(key: String) {
  require(shop.getString("$key.material") == "FEATHER") {
    "Only the deployed double jump offer is supported"
  }
  require(shop.wholeMoney("$key.cost") >= 0)
  require(shop.getInt("$key.amount", 1) in 1..10)
}

internal fun TntrunModule.buy(p: RunMember, key: String) {
  check(!p.spectator && p.match.rules.phase in listOf(Phase.WAITING, Phase.COUNTDOWN))
  check(!bankHasUncertainty(p.player.uniqueId))
  check(
      global.getBoolean("shop.enabled", true) &&
          p.match.config.yaml.getBoolean("shop.enabled", true)
  )
  val permission = shop.getString("$key.permission").orEmpty()
  check(
      shopPermission(
          p.player.hasPermission("tntrun.shop"),
          permission.isNotEmpty() && p.player.hasPermission(permission),
      )
  ) {
    "商品を購入する権限がありません"
  }
  validateOffer(key)
  check(shop.getInt("$key.items.1.amount", 1) > 0) { "この商品は在庫切れです" }
  val id = p.player.uniqueId
  val amount = shop.getInt("$key.amount", 1)
  check(canBuyJumps(data.jumps(id), amount, global.getInt("shop.doublejump.maxdoublejumps", 10))) {
    "ダブルジャンプの上限です"
  }
  val economy = bank ?: error("OyasaiEconomy economy が必要です")
  val cost = shop.wholeMoney("$key.cost")
  val keyId = UUID.randomUUID().toString()
  val after = data.jumps(id) + amount
  if (cost == 0L) {
    data.purchased(id, keyId, after)
    return
  }
  val file = File(folder, "purchases/$keyId.yml")
  saveYaml(
      file,
      YamlConfiguration().also {
        it.set("key", keyId)
        it.set("player", id.toString())
        it.set("after", after)
      },
  )
  try {
    economy.charge(p.player, cost, keyId)
  } catch (e: Exception) {
    if (economy.debitState(keyId) == null) java.nio.file.Files.delete(file.toPath())
    throw e
  }
  recoverPurchase(file, data, economy)
  sound(p.player.location, "itemselect")
  p.player.sendMessage("ダブルジャンプを購入しました。残り ${data.jumps(id)} 回")
}
