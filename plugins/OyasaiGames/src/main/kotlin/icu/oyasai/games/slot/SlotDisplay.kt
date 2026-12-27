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

internal class SlotView(
    val machine: UUID,
    val owner: UUID,
    val preview: Boolean = false,
    val page: Int = 0,
) : InventoryHolder {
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

  fun values(player: Player, machine: SlotMachine): Map<String, String> =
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

  fun text(message: String, player: Player, machine: SlotMachine): String =
      ampersandToSection(slotText(message, values(player, machine)))

  fun sound(player: Player, machine: SlotMachine, key: String) {
    runCatching {
          player.playSound(player.location, machine.yaml.getString("sounds.$key.key")!!, 1f, 1f)
        }
        .onFailure { plugin.logger.warning("slot: sounds.${key}を再生できません。") }
  }

  fun fail(player: Player, machine: SlotMachine, message: String) {
    player.sendMessage(text(message, player, machine))
    sound(player, machine, "error")
  }

  fun message(key: String, fallback: String): String =
      catalog.config.getString(key)?.takeUnless {
        it == "permission.denied" || it == "money.notenough" || it == "play.goodluck"
      } ?: fallback

  fun open(
      player: Player,
      machine: SlotMachine,
      currentInventory: (Pair<UUID, UUID>) -> Inventory?,
  ) {
    if (machine.prizes.isEmpty()) {
      fail(player, machine, "&cこの台には景品が設定されていません。")
      return
    }
    if (!catalog.permitted(player, machine)) {
      fail(player, machine, message("permissionDenied", "&cこの台を使う権限がありません。"))
      return
    }
    currentInventory(player.uniqueId to machine.id)?.let {
      player.openInventory(it)
      return
    }
    val view = SlotView(machine.id, player.uniqueId)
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

  fun lever(player: Player, machine: SlotMachine, activated: Boolean): ItemStack {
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
    val view = SlotView(machine.id, player.uniqueId, true, safePage)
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
}
