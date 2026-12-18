package com.github.srain3.painttools.commands

import com.github.srain3.painttools.events.PlayerClickEvent
import com.github.srain3.painttools.tools.ToolBox
import com.github.srain3.painttools.tools.configs.MapData
import com.github.srain3.painttools.tools.configs.MapIdList
import com.github.srain3.painttools.tools.configs.MapIdList.checkID
import com.github.srain3.painttools.tools.configs.MapIdList.saveID
import com.github.srain3.painttools.tools.frameLookVector
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.block.ShulkerBox
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryType
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockStateMeta
import org.bukkit.inventory.meta.MapMeta
import org.bukkit.map.MapCanvas
import org.bukkit.map.MapRenderer
import org.bukkit.map.MapView
import org.bukkit.persistence.PersistentDataType

/** コマンド「/painttools」を処理する */
object PaintToolsCmd : CommandExecutor {
  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (command.name != "painttools") return false
    if (!sender.hasPermission("painttools.command.painttools")) return false

    if (args.isEmpty()) return false
    when (args[0]) {
      // 白紙のキャンバスを取得させる
      "canvas" -> {
        if (sender !is Player) {
          if (args.size == 2) {
            Bukkit.getServer().onlinePlayers.forEach {
              if (it.name == args[1]) {
                if (it.inventory.firstEmpty() == -1) {
                  sender.sendMessage(
                      ToolBox.colorMessage("[PaintTools] &c${it.name}のインベントリに空きがありません!")
                  )
                  return true
                }
                val mapView = Bukkit.createMap(it.world)
                val id = getID()
                val leftovers = it.inventory.addItem(createMap(mapView, id))
                leftovers.values.forEach { item -> it.world.dropItemNaturally(it.location, item) }
                saveID(id)
                return true
              }
            }
          }
          return false
        } else {
          if (!sender.hasPermission("painttools.command.painttools.canvas")) return false
          var id = getID()
          var isNewId = true
          if (args.size == 2) {
            val requestedId = args[1].toIntOrNull()
            if (requestedId != null) {
              if (!checkID(requestedId)) {
                sender.sendMessage(ToolBox.colorMessage("[PaintTools] &cそのIDは存在しません!"))
                return true
              }
              if (!canManageCanvasId(sender, requestedId)) {
                sender.sendMessage(ToolBox.colorMessage("[PaintTools] &cそのIDを操作する権限がありません!"))
                return true
              }
              id = requestedId
              isNewId = false
            }
          }
          if (sender.inventory.firstEmpty() == -1) {
            sender.sendMessage(ToolBox.colorMessage("[PaintTools] &cインベントリに空きがありません!"))
            return true
          }
          if (isNewId) {
            saveID(id)
          }
          val mapView = Bukkit.createMap(sender.world)
          val leftovers = sender.inventory.addItem(createMap(mapView, id))
          leftovers.values.forEach { item -> sender.world.dropItemNaturally(sender.location, item) }
        }

        return true
      }
      // キャンバスのロックをする
      "lock" -> {
        if (sender !is Player) return false
        if (!sender.hasPermission("painttools.canvas.use")) return false
        if (args.size == 2) {
          if (args[1].toIntOrNull() == null) return false
          val id = args[1].toInt()
          if (checkID(id)) {
            if (!canManageCanvasId(sender, id)) {
              sender.sendMessage(ToolBox.colorMessage("[PaintTools] &cそのIDを操作する権限がありません!"))
              return true
            }
            // 存在するIDが
            if (MapIdList.checkLockID(id)) {
              // ロックされている場合
              sender.sendMessage(ToolBox.colorMessage("[PaintTools] &e既にLockされているIDです。"))
            } else {
              // ロックされていない場合
              MapIdList.setLockID(id)
              sender.sendMessage(ToolBox.colorMessage("[PaintTools] &6${id}&aをLockしました!"))
            }
          } else {
            // 存在しないIDの場合
            sender.sendMessage(ToolBox.colorMessage("[PaintTools] &cそのIDは存在しません!"))
          }
        }
        return true
      }
      // キャンバスをアンロックする
      "unlock" -> {
        if (sender !is Player) return false
        if (!sender.hasPermission("painttools.canvas.use")) return false
        if (args.size == 2) {
          if (args[1].toIntOrNull() == null) return false
          val id = args[1].toInt()
          if (checkID(id)) {
            if (!canManageCanvasId(sender, id)) {
              sender.sendMessage(ToolBox.colorMessage("[PaintTools] &cそのIDを操作する権限がありません!"))
              return true
            }
            // 存在するIDが
            if (MapIdList.removeLockID(id)) {
              // アンロック出来た場合
              sender.sendMessage(ToolBox.colorMessage("[PaintTools] &6${id}&aをunLockしました!"))
            } else {
              // アンロック出来なかった場合
              sender.sendMessage(ToolBox.colorMessage("[PaintTools] &eこのIDはLockされていません。"))
            }
          } else {
            // 存在しないIDの場合
            sender.sendMessage(ToolBox.colorMessage("[PaintTools] &cそのIDは存在しません!"))
          }
        }
        return true
      }
      // Dyeを詰めたシュルカーインベントリを開かせる
      "dye" -> {
        if (sender is Player) {
          if (!sender.hasPermission("painttools.command.painttools.dye")) return false
          if (args.size == 2) {
            if (!sender.isOp) return false
            Bukkit.getServer().onlinePlayers.forEach {
              if (it.name == args[1]) {
                it.openInventory(giveDyeInv() ?: return true)
                sender.sendMessage(
                    ToolBox.colorMessage("[PaintTools] &6${it.name}&aにDyeBoxを開かせました")
                )
              }
            }
          } else {
            sender.openInventory(giveDyeInv() ?: return true)
            sender.sendMessage(ToolBox.colorMessage("[PaintTools] &aDyeBoxを開きました"))
          }
          return true
        } else {
          if (args.size == 2) {
            Bukkit.getServer().onlinePlayers.forEach {
              if (it.name == args[1]) {
                it.openInventory(giveDyeInv() ?: return true)
                sender.sendMessage(
                    ToolBox.colorMessage("[PaintTools] &6${it.name}&aにDyeBoxを開かせました")
                )
                return true
              }
            }
          }
        }
      }
      // ブラシサイズ変更
      "brushsize" -> {
        if (sender !is Player) return false
        if (!sender.hasPermission("painttools.canvas.use")) return false
        if (args.size == 2) {
          val size = args[1].toIntOrNull() ?: return false
          if ((0..20).contains(size)) {
            PlayerClickEvent.setBrushSize(sender.uniqueId, size)
            sender.sendMessage(ToolBox.colorMessage("[PaintTools] &aサイズを&6${size}&aに変更しました!"))
          } else {
            sender.sendMessage(ToolBox.colorMessage("[PaintTools] &c0~20で指定して下さい!"))
          }
          return true
        }
      }
      // 1~3分前の状態にキャンバスを戻す
      "undo" -> {
        if (sender !is Player) return false
        if (!sender.hasPermission("painttools.canvas.use")) return false
        if (args.size == 2) {
          when (val num = args[1].toIntOrNull()) {
            null -> {
              sender.sendMessage(ToolBox.colorMessage("[PaintTools] &c1~3で指定して下さい!"))
            }

            in 1..3 -> {
              // 1~3分前に戻す
              undoCommand(sender, num)
            }
          }
        } else {
          // 1分前に戻す
          undoCommand(sender, 1)
        }
        return true
      }
    }
    return false
  }

  private fun createMap(mapView: MapView, id: Int): ItemStack {
    mapView.renderers.clear()
    mapView.isTrackingPosition = false
    mapView.isUnlimitedTracking = false

    val mapRenderer =
        object : MapRenderer() {
          override fun render(map: MapView, canvas: MapCanvas, player: Player) {}

          override fun isExplorerMap(): Boolean = false
        }
    mapView.addRenderer(mapRenderer)

    val mapItem = ItemStack(Material.FILLED_MAP)
    val mapMeta = mapItem.itemMeta as MapMeta

    mapMeta.mapView = mapView
    mapMeta.displayName(Component.text("Canvas: $id"))
    mapMeta.lore(
        listOf(
            LegacyComponentSerializer.legacySection()
                .deserialize(ToolBox.colorMessage("&a額縁に飾ってから"))
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE),
            LegacyComponentSerializer.legacySection()
                .deserialize(ToolBox.colorMessage("&a各種染料で右クリックすると描けます"))
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE),
        )
    )
    mapMeta.persistentDataContainer.set(
        ToolBox.pl.paintIdKey,
        PersistentDataType.INTEGER,
        id,
    )
    mapItem.itemMeta = mapMeta

    return mapItem
  }

  /** かぶりのないIDを出す */
  private fun getID(): Int {
    var id = MapIdList.getLastID().plus(1)
    while (MapIdList.exists(id)) { // 保存済みの未登録キャンバスとも衝突させない
      id++
    }
    return id
  }

  private val boxItem = ItemStack(Material.SHULKER_BOX)

  /** Dyeを詰めたシュルカーボックスアイテムを作る */
  fun createDyeSet() {
    val meta = boxItem.itemMeta
    val sBox = (meta as BlockStateMeta).blockState as ShulkerBox
    val inv = Bukkit.createInventory(null, InventoryType.SHULKER_BOX, Component.text("Dye Box"))
    ToolBox.dyeList.forEach { inv.addItem(ItemStack(it, 1)) }
    val paper = ItemStack(Material.PAPER, 1)
    val pMeta = paper.itemMeta
    pMeta?.lore(listOf(Component.text("canvas用の消しゴムアイテム")))
    paper.itemMeta = pMeta
    inv.addItem(paper)

    val feather = ItemStack(Material.FEATHER, 1)
    val fMeta = feather.itemMeta
    fMeta?.displayName(Component.text("255,255,255"))
    fMeta?.lore(
        listOf(
                "canvas用 色が自由なペン(非推奨)",
                "左クリックで名前決定用AnvilGUIを開く",
                "[255,255,255]か[#FFFFFF]で指定して下さい",
                "1,1,1の色だと透過します",
                "マイクラのマップカラーにない色は描けませんが",
                "データは正確に残ります",
            )
            .map(Component::text)
    )
    fMeta?.let {
      val cmd = it.customModelDataComponent
      cmd.setFloats(listOf(831f))
      it.setCustomModelDataComponent(cmd)
    }
    feather.itemMeta = fMeta
    inv.addItem(feather)

    val inkSac = ItemStack(Material.INK_SAC, 1)
    val inkMeta = inkSac.itemMeta
    inkMeta?.lore(listOf(Component.text("canvas用 色を暗くさせるアイテム")))
    inkSac.itemMeta = inkMeta
    inv.addItem(inkSac)

    val sugar = ItemStack(Material.SUGAR, 1)
    val sugarMeta = sugar.itemMeta
    sugarMeta?.lore(listOf(Component.text("canvas用 色を明るくさせるアイテム")))
    sugar.itemMeta = sugarMeta
    inv.addItem(sugar)

    sBox.inventory.contents = inv.contents
    meta.blockState = sBox
    boxItem.itemMeta = meta
    return
  }

  private fun giveDyeInv(): Inventory? {
    val meta = boxItem.itemMeta ?: return null
    val box = (meta as BlockStateMeta).blockState as ShulkerBox
    val inv = Bukkit.createInventory(null, InventoryType.SHULKER_BOX)
    inv.contents = box.inventory.contents.clone()
    return inv
  }

  private fun extractCanvasId(item: ItemStack?): Int? {
    if (item == null || item.type != Material.FILLED_MAP) return null
    val mapMeta = item.itemMeta as? MapMeta ?: return null
    return mapMeta.persistentDataContainer.get(
        ToolBox.pl.paintIdKey,
        PersistentDataType.INTEGER,
    )
  }

  private fun canManageCanvasId(sender: Player, id: Int): Boolean {
    if (sender.isOp) return true
    if (sender.inventory.contents.any { extractCanvasId(it) == id }) return true
    val vec = frameLookVector(sender.eyeLocation)
    val entity =
        sender.world
            .rayTraceEntities(sender.eyeLocation, vec, 8.0, 0.025) { it is ItemFrame }
            ?.hitEntity as? ItemFrame ?: return false
    return extractCanvasId(entity.item) == id && ToolBox.pl.canModify(entity, sender)
  }

  /** undo処理 */
  private fun undoCommand(sender: Player, num: Int) {
    val vec = frameLookVector(sender.eyeLocation)

    val entity =
        sender.world
            .rayTraceEntities(sender.eyeLocation, vec, 8.0, 0.025) { it is ItemFrame }
            ?.hitEntity
    if (entity is ItemFrame) {
      if (!ToolBox.canModify(entity, sender)) return
      val mapMeta = entity.item.itemMeta as? MapMeta ?: return
      val id =
          mapMeta.persistentDataContainer.get(
              ToolBox.pl.paintIdKey,
              PersistentDataType.INTEGER,
          ) ?: return
      if (!checkID(id)) return
      if (MapIdList.checkLockID(id)) {
        sender.sendMessage(ToolBox.colorMessage("[PaintTools] &cLockされたIDです!"))
        return
      }
      val data = MapData.undoCash?.get(num, id) ?: return
      val view = mapMeta.mapView ?: return
      val mMap = MapData.loadMapData(id) ?: return
      mMap.cash = data.toMutableMap()
      mMap.changed()
      for (render in view.renderers) {
        view.removeRenderer(render)
      }
      view.addRenderer(mMap.render())
      sender.sendMessage(ToolBox.colorMessage("[PaintTools] &6ID:${id} &aを&6${num}分前&aに戻しました!"))
    }
    return
  }
}
