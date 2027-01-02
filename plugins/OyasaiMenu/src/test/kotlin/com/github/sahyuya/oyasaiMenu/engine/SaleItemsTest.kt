package com.github.sahyuya.oyasaiMenu.engine

import java.lang.reflect.Proxy
import kotlin.test.*
import org.bukkit.Material
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack

class SaleItemsTest {
  private class Stack(val key: String, var size: Int) : ItemStack() {
    override fun getType() = Material.STONE

    override fun getAmount() = size

    override fun setAmount(amount: Int) {
      size = amount
    }

    override fun clone() = Stack(key, size)

    override fun equals(other: Any?) = other is Stack && key == other.key && size == other.size

    override fun hashCode() = 31 * key.hashCode() + size
  }

  private val slots = mutableListOf<Stack?>(Stack("a", 12), Stack("b", 3), Stack("skip", 1))
  private val inv =
      Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Inventory::class.java)) {
          _,
          method,
          args ->
        val slot = args[0] as Int
        when (method.name) {
          "getItem" -> slots[slot]
          "setItem" -> {
            slots[slot] = args[1] as Stack?
            null
          }
          else -> error(method.name)
        }
      } as Inventory
  private val items = SaleItems(inv, mapOf(0 to 4, 1 to 3))

  @Test
  fun replacingOneSlotInvalidatesTheWholeReservation() {
    slots[1] = Stack("other", 3)
    assertFalse(items.reserve())
    assertEquals(Stack("a", 12), slots[0])
    assertEquals(Stack("other", 3), slots[1])
  }

  @Test
  fun partialStacksAndEmptySlotsAreRestoredWithoutOverwritingReplacements() {
    assertTrue(items.reserve())
    assertEquals(Stack("a", 8), slots[0])
    assertNull(slots[1])
    slots[1] = Stack("other", 1)
    val fallback = mutableListOf<ItemStack>()
    items.restore(true, fallback::add)
    assertEquals(Stack("a", 12), slots[0])
    assertEquals(Stack("other", 1), slots[1])
    assertEquals(Stack("skip", 1), slots[2])
    assertEquals(listOf<ItemStack>(Stack("b", 3)), fallback)
  }

  @Test
  fun closingTheGuiReturnsOnlyReservedQuantitiesToThePlayer() {
    assertTrue(items.reserve())
    val returned = mutableListOf<ItemStack>()
    items.restore(false, returned::add)
    assertEquals(listOf<ItemStack>(Stack("a", 4), Stack("b", 3)), returned)
    assertEquals(Stack("a", 8), slots[0])
    assertNull(slots[1])
  }
}
