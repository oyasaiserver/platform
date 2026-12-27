package icu.oyasai.games.slot

import icu.oyasai.games.OyasaiGamesPlugin
import io.oyasai.economy.api.OyasaiEconomyApi
import java.util.UUID
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack

private val AMPERSAND_COLOR_REGEX = Regex("&([0-9A-FK-ORXa-fk-orx])")

internal sealed interface SlotView : InventoryHolder {
  val machine: UUID
  val owner: UUID
  val preview: Boolean
  val page: Int
}

private class SlotInventoryHolder(
    override val machine: UUID,
    override val owner: UUID,
    override val preview: Boolean = false,
    override val page: Int = 0,
) : SlotView {
  lateinit var contents: Inventory

  override fun getInventory(): Inventory = contents
}

internal class SlotDisplay(
    private val plugin: OyasaiGamesPlugin,
    private val catalog: SlotCatalog,
    private val economyProvider: () -> OyasaiEconomyApi?,
) {
  private val economy
    get() = economyProvider()

  private fun values(player: Player, machine: SlotMachine): Map<String, String> =
      mapOf(
          "player" to player.name,
          "machineName" to machine.name,
          "price" to economy!!.format("yen", machine.price),
          "balance" to economy!!.format("yen", (economy!!.balance("yen", player.uniqueId) ?: 0L)),
          "newline" to "\n",
      )

  private fun ampersandToSection(value: String): String =
      AMPERSAND_COLOR_REGEX.replace(value) { "§${it.groupValues[1]}" }

  private fun itemComponent(value: String): Component =
      LegacyComponentSerializer.legacySection()
          .deserialize(value)
          .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)

  fun fillPlaceholders(template: String, player: Player, machine: SlotMachine): String =
      slotText(template, values(player, machine))

  private fun text(message: String, player: Player, machine: SlotMachine): String =
      ampersandToSection(fillPlaceholders(message, player, machine))

  private fun sound(player: Player, machine: SlotMachine, key: String) {
    runCatching {
          player.playSound(player.location, machine.yaml.getString("sounds.$key.key")!!, 1f, 1f)
        }
        .onFailure { plugin.logger.warning("slot: sounds.${key}を再生できません。") }
  }

  fun fail(player: Player, machine: SlotMachine, message: String) {
    player.sendMessage(text(message, player, machine))
    sound(player, machine, "error")
  }

  fun fail(player: Player, machine: SlotMachine, key: String, fallback: String) =
      fail(player, machine, message(key, fallback))

  private fun message(key: String, fallback: String): String =
      catalog.config.getString(key)?.takeUnless {
        it == "permission.denied" || it == "money.notenough" || it == "play.goodluck"
      } ?: fallback

  fun open(
      player: Player,
      machine: SlotMachine,
      currentInventory: (UUID, UUID) -> Inventory?,
  ) {
    if (machine.prizes.isEmpty()) {
      fail(player, machine, "&cこの台には景品が設定されていません。")
      return
    }
    if (!catalog.permitted(player, machine)) {
      fail(player, machine, "permissionDenied", "&cこの台を使う権限がありません。")
      return
    }
    currentInventory(player.uniqueId, machine.id)?.let {
      player.openInventory(it)
      return
    }
    val view = SlotInventoryHolder(machine.id, player.uniqueId)
    val inventory =
        Bukkit.createInventory(
            view,
            slotSize(machine.visual),
            LegacyComponentSerializer.legacySection().deserialize(ampersandToSection(machine.name)),
        )
    view.contents = inventory
    for (slot in 0..<inventory.size) inventory.setItem(slot, machine.item("backgroundItem"))
    for (slot in reelSlots(machine.visual)) inventory.setItem(
        slot,
        machine.prizes.random().display.clone(),
    )
    for (slot in emphasisSlots(machine.visual)) inventory.setItem(
        slot,
        machine.item("emphasisItem"),
    )
    inventory.setItem(leverSlot(machine.visual), lever(player, machine, false))
    if (machine.yaml.getBoolean("allowContentPreview"))
        inventory.setItem(previewSlot(machine.visual), machine.item("itemListItem"))
    player.openInventory(inventory)
    sound(player, machine, "machineOpen")
  }

  private fun lever(player: Player, machine: SlotMachine, activated: Boolean): ItemStack {
    val item = machine.item(if (activated) "leverItemActivated" else "leverItem")
    val meta = item.itemMeta
    meta.displayName(
        itemComponent(
            text(machine.yaml.getString("leverTitle", "&6Play for \$price")!!, player, machine)
        )
    )
    meta.lore(
        text(
                machine.yaml.getString("leverDescription", "\$machineName\$newline\$balance")!!,
                player,
                machine,
            )
            .split('\n')
            .map(::itemComponent)
    )
    item.itemMeta = meta
    return item
  }

  fun preview(player: Player, machine: SlotMachine, page: Int) {
    val last = (machine.prizes.size - 1) / 45
    val safePage = page.coerceIn(0, last)
    val view = SlotInventoryHolder(machine.id, player.uniqueId, true, safePage)
    val inventory =
        Bukkit.createInventory(view, 54, Component.text("景品一覧 ${safePage + 1}/${last + 1}"))
    view.contents = inventory
    val total = machine.prizes.sumOf { it.weight }
    for ((slot, prize) in machine.prizes.drop(safePage * 45).take(45).withIndex()) {
      val item = prize.display.clone()
      val meta = item.itemMeta
      val lore = (meta.lore() ?: emptyList()).toMutableList()
      if (machine.yaml.getBoolean("itemWeightOnPreview"))
          lore.add(itemComponent("重み: ${prize.weight}"))
      if (machine.yaml.getBoolean("itemChanceOnPreview"))
          lore.add(
              itemComponent(
                  "当選率: ${"%.4f".format(java.util.Locale.ROOT, machine.yaml.getDouble("chanceToWin") * prize.weight / total * 100)}% (運補正前)"
              )
          )
      if (!machine.yaml.getBoolean("items.${prize.key}.showAttributeModifiers", true))
          meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES)
      meta.lore(lore)
      item.itemMeta = meta
      inventory.setItem(slot, item)
    }
    inventory.setItem(45, ItemStack(Material.ARROW))
    inventory.setItem(49, machine.item("leverItem"))
    inventory.setItem(53, ItemStack(Material.ARROW))
    player.openInventory(inventory)
  }

  fun showStart(player: Player, machine: SlotMachine, inventory: Inventory) {
    inventory.setItem(leverSlot(machine.visual), lever(player, machine, true))
    sound(player, machine, "leverTrigger")
    player.sendMessage(text(message("goodLuck", "&aGood luck!"), player, machine))
  }

  fun advanceReels(player: Player, machine: SlotMachine, inventory: Inventory) {
    for (column in reelColumns(machine.visual)) {
      for (index in 0..<column.lastIndex) inventory.setItem(
          column[index],
          inventory.getItem(column[index + 1])?.clone(),
      )
      inventory.setItem(column.last(), machine.prizes.random().display.clone())
    }
    sound(
        player,
        machine,
        if (machine.visual == "SLOTMACHINE") "machineSpin" else "csgoSpin",
    )
  }

  fun showResult(
      player: Player,
      machine: SlotMachine,
      inventory: Inventory,
      prize: SlotPrize?,
  ) {
    // Presentation failures after settlement must never refund an already delivered prize.
    runCatching {
          if (prize != null) {
            resultMessage(
                    machine.yaml.getBoolean("hasWinMessage"),
                    machine.yaml.getString("winMessage", "")!!,
                )
                ?.let { player.sendMessage(text(it, player, machine)) }
            val itemName =
                prize.display.itemMeta
                    .displayName()
                    ?.let { LegacyComponentSerializer.legacySection().serialize(it) }
                    ?.takeIf { it.isNotBlank() } ?: prize.display.type.name
            if (
                machine.yaml.getBoolean("displayItemNameInChat") &&
                    catalog.config.getBoolean("showItemName", true)
            )
                player.sendMessage(LegacyComponentSerializer.legacySection().deserialize(itemName))
            if (machine.yaml.getBoolean("broadcastWonItem"))
                Bukkit.broadcast(
                    LegacyComponentSerializer.legacySection()
                        .deserialize("${player.name}: $itemName (${machine.name})")
                )
            for (slot in winningSlots(machine.visual)) inventory.setItem(
                slot,
                prize.display.clone(),
            )
          } else {
            resultMessage(
                    machine.yaml.getBoolean("hasLossMessage"),
                    machine.yaml.getString("lossMessage", "")!!,
                )
                ?.let { player.sendMessage(text(it, player, machine)) }
            val slots = winningSlots(machine.visual)
            for ((index, slot) in slots.withIndex()) inventory.setItem(
                slot,
                if (index == slots.lastIndex) machine.item("backgroundItem")
                else machine.prizes.random().display.clone(),
            )
          }
          inventory.setItem(leverSlot(machine.visual), lever(player, machine, false))
          sound(player, machine, if (prize != null) "win" else "loss")
        }
        .onFailure { plugin.logger.warning("slot: 決済済み抽選の表示に失敗しました。") }
  }
}
