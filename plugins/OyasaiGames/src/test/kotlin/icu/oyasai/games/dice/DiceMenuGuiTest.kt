package icu.oyasai.games.dice

import icu.oyasai.games.FakeInventory
import icu.oyasai.games.FakePlayer
import icu.oyasai.games.FakeServer
import icu.oyasai.games.fake
import icu.oyasai.games.fakeMeta
import kotlin.test.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.inventory.Inventory
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated

@Isolated
class DiceMenuGuiTest {
  private fun text(value: Any?) =
      if (value == null) "-" else MiniMessage.miniMessage().serialize(value as Component)

  /** One line per slot, then its lore, so that any visible difference shows up in the diff. */
  private fun describe(inventory: FakeInventory) = buildString {
    appendLine("title ${text(inventory.state["title"])}")
    inventory.slots.forEachIndexed { slot, item ->
      val meta = fakeMeta(item!!)
      append("$slot ${item.type} x${item.amount} ${meta.flags}")
      append(" enchants=${meta.enchants.values} glint=${meta.state["enchantmentGlintOverride"]}")
      appendLine(" name=${text(meta.state["displayName"])}")
      if (meta.state["customName"] != null)
          assertEquals(meta.state["displayName"], meta.state["customName"])
      (meta.state["lore"] as List<*>?)?.forEach { appendLine("  | ${text(it)}".trimEnd()) }
    }
  }

  private fun FakeServer.open(
      player: FakePlayer,
      mode: DiceMode,
      broadcast: Boolean,
      receive: Boolean,
  ): FakeInventory {
    val items = DiceItem(plugin)
    val manager = DiceManager(plugin, items)
    manager.setChatReceiveEnabled(player.player, receive)
    DiceMenuGui.open(player.player, mode, broadcast, items, manager)
    val opened = player.entity.called("openInventory").last().single() as Inventory
    assertTrue(opened.holder is DiceMenuHolder)
    assertSame(opened, opened.holder!!.inventory)
    return fake(opened) as FakeInventory
  }

  private fun check(name: String, actual: String) {
    val expected = javaClass.getResource("/dice/$name.txt")?.readText().orEmpty()
    if (expected != actual) {
      val out = java.io.File("build/dice-$name.txt").apply { writeText(actual) }
      assertEquals(expected, actual, "Actual menu written to $out")
    }
  }

  @Test
  fun `the menu for one public die is unchanged`() =
      FakeServer().use {
        check("menu-public", describe(open(player("Alice"), DiceMode.ONE_D6, true, true)))
      }

  @Test
  fun `the menu for private dice with chat off is unchanged`() =
      FakeServer().use {
        val mode = DiceMode(DiceType.D20, 3)
        check("menu-private", describe(open(player("Alice"), mode, false, false)))
      }

  @Test
  fun `every kind and count marks exactly its own buttons as selected`() =
      FakeServer().use {
        val player = player("Alice")
        for (type in DiceType.entries) for (count in 1..10) {
          val menu = open(player, DiceMode(type, count), false, false)
          val selected =
              menu.slots.withIndex().filter { fakeMeta(it.value!!).enchants.isNotEmpty() }
          assertEquals(
              setOf(kindSlots.getValue(type), countSlots[count - 1]),
              selected.map { it.index }.toSet(),
          )
        }
      }

  private val kindSlots =
      mapOf(
          DiceType.D4 to 1,
          DiceType.D6 to 2,
          DiceType.D8 to 3,
          DiceType.D10 to 4,
          DiceType.D12 to 5,
          DiceType.D20 to 6,
          DiceType.D100 to 7,
          DiceType.D2 to 13,
      )
  private val countSlots = (20..24) + (29..33)
}
