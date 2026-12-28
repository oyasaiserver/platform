package icu.oyasai.games.bedwars

import java.util.UUID
import org.bukkit.*
import org.bukkit.block.Container
import org.bukkit.entity.*
import org.bukkit.event.entity.ItemMergeEvent
import org.bukkit.event.inventory.*
import org.bukkit.event.player.*
import org.bukkit.inventory.*
import org.bukkit.persistence.PersistentDataType

internal class BedWarsInventoryEvents(
    private val members: Map<UUID, BwMember>,
    private val currentFiles: () -> BedWarsFiles,
    private val currentDisplay: () -> BedWarsDisplay,
    private val entityKey: NamespacedKey,
    private val guarded: (BwMatch, () -> Unit) -> Unit,
    private val arenaAt: (Location) -> BwMatch?,
    private val setting: (BwMatch, String) -> Boolean,
    private val isOwnEnderChest: (BwMember, Inventory) -> Boolean,
    private val cleanupWoodenSword: (BwMember) -> Unit,
    private val ensureWoodenSword: (BwMember) -> Unit,
) {
  private val files
    get() = currentFiles()

  private val display
    get() = currentDisplay()

  fun openInventory(event: InventoryOpenEvent) {
    val location = event.inventory.location
    if (location == null) {
      val p = members[event.player.uniqueId] ?: return
      val inventory = event.inventory
      if (
          inventory.type != InventoryType.CRAFTING &&
              !BedWarsShop.isMenu(inventory) &&
              !display.isMenu(inventory) &&
              !isOwnEnderChest(p, inventory)
      )
          event.isCancelled = true
      return
    }
    val match = arenaAt(location)
    val p = members[event.player.uniqueId]
    if (p != null && (match == null || match !== p.match)) {
      event.isCancelled = true
      return
    }
    if (match == null) return
    if (p == null || p.match !== match || !combatReady(p) || event.inventory.holder is Entity)
        event.isCancelled = true
    else if (location.block.state is Container)
        guarded(match) { match.terrain.beforeChange(location.block) }
  }

  fun click(event: InventoryClickEvent) {
    val p = members[event.whoClicked.uniqueId]
    if (p == null) {
      if (event.view.topInventory.location?.let { arenaAt(it) } != null) event.isCancelled = true
      return
    }
    if (!combatReady(p)) {
      event.isCancelled = true
      return
    }
    if (
        event.slotType == InventoryType.SlotType.ARMOR &&
            files.sba.getBoolean("disable-armor-inventory-movement", true)
    )
        event.isCancelled = true
    if (
        event.view.topInventory.type in setOf(InventoryType.CRAFTING, InventoryType.WORKBENCH) &&
            event.slotType == InventoryType.SlotType.RESULT &&
            !setting(p.match, "allow-crafting")
    )
        event.isCancelled = true
    val top = event.view.topInventory
    val chest =
        top.type in
            setOf(
                InventoryType.CHEST,
                InventoryType.BARREL,
                InventoryType.ENDER_CHEST,
                InventoryType.SHULKER_BOX,
            )
    if (chest && files.sba.getBoolean("block-players-putting-certain-items-onto-chest", true)) {
      val movingIntoChest =
          when {
            event.isShiftClick && event.clickedInventory !== top ->
                isRestrictedContainerItem(event.currentItem?.type)
            event.clickedInventory === top && event.click == ClickType.SWAP_OFFHAND ->
                isRestrictedContainerItem(event.whoClicked.inventory.itemInOffHand.type)
            event.clickedInventory === top && event.hotbarButton >= 0 ->
                isRestrictedContainerItem(
                    event.whoClicked.inventory.getItem(event.hotbarButton)?.type
                )
            event.clickedInventory === top -> isRestrictedContainerItem(event.cursor.type)
            event.action == InventoryAction.COLLECT_TO_CURSOR ->
                isRestrictedContainerItem(event.cursor.type)
            else -> false
          }
      if (movingIntoChest) {
        event.isCancelled = true
        return
      }
      val placedSwordIntoChest =
          (event.clickedInventory === top &&
              (event.cursor.type.name.endsWith("_SWORD") ||
                  (event.hotbarButton >= 0 &&
                      event.whoClicked.inventory
                          .getItem(event.hotbarButton)
                          ?.type
                          ?.name
                          ?.endsWith("_SWORD") == true) ||
                  (event.click == ClickType.SWAP_OFFHAND &&
                      event.whoClicked.inventory.itemInOffHand.type.name.endsWith("_SWORD")))) ||
              (event.isShiftClick &&
                  event.clickedInventory !== top &&
                  event.currentItem?.type?.name?.endsWith("_SWORD") == true)
      if (placedSwordIntoChest) ensureWoodenSword(p)
      val tookUpgradedSword =
          event.clickedInventory === top &&
              event.currentItem?.type?.name?.let {
                it.endsWith("_SWORD") && it != "WOODEN_SWORD"
              } == true
      if (tookUpgradedSword) cleanupWoodenSword(p)
    }
  }

  fun isRestrictedContainerItem(material: Material?): Boolean {
    val name = material?.name ?: return false
    return name == "WOODEN_SWORD" ||
        name == "SHEARS" ||
        name == "COMPASS" ||
        name.endsWith("HELMET") ||
        name.endsWith("CHESTPLATE") ||
        name.endsWith("LEGGINGS") ||
        name.endsWith("BOOTS") ||
        name.endsWith("PICKAXE") ||
        name.endsWith("AXE")
  }

  fun drag(event: InventoryDragEvent) {
    val p = members[event.whoClicked.uniqueId]
    if (p == null) {
      if (event.view.topInventory.location?.let { arenaAt(it) } != null) event.isCancelled = true
      return
    }
    if (!combatReady(p)) {
      event.isCancelled = true
      return
    }
    val top = event.view.topInventory
    val intoTop = event.rawSlots.any { it < top.size }
    if (!intoTop) return
    val isChest =
        top.type in
            setOf(
                InventoryType.CHEST,
                InventoryType.BARREL,
                InventoryType.ENDER_CHEST,
                InventoryType.SHULKER_BOX,
            )
    if (isChest && !BedWarsShop.isMenu(top) && !display.isMenu(top)) {
      if (
          files.sba.getBoolean("block-players-putting-certain-items-onto-chest", true) &&
              isRestrictedContainerItem(event.oldCursor.type)
      ) {
        event.isCancelled = true
      } else if (event.oldCursor.type.name.endsWith("_SWORD")) {
        ensureWoodenSword(p)
      }
    } else {
      event.isCancelled = true
    }
  }

  fun swap(event: PlayerSwapHandItemsEvent) {
    if (members[event.player.uniqueId]?.let { !combatReady(it) } == true) event.isCancelled = true
  }

  fun itemMerge(event: ItemMergeEvent) {
    if (
        event.entity.persistentDataContainer.has(entityKey, PersistentDataType.STRING) &&
            files.config.getBoolean("spawner-disable-merge", false)
    )
        event.isCancelled = true
  }

  fun hopper(event: InventoryPickupItemEvent) {
    if (event.item.persistentDataContainer.has(entityKey, PersistentDataType.STRING))
        event.isCancelled = true
  }

  fun inventoryMove(event: InventoryMoveItemEvent) {
    if (
        event.source.location?.let { arenaAt(it) } != null ||
            event.destination.location?.let { arenaAt(it) } != null
    )
        event.isCancelled = true
  }
}
