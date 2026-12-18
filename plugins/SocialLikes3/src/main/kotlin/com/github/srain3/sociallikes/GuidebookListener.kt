package com.github.srain3.sociallikes

import com.github.srain3.sociallikes.Tools.color
import com.github.srain3.sociallikes.datas.Data
import com.github.srain3.sociallikes.datas.GuidebookRules
import com.github.srain3.sociallikes.datas.SLDatabase
import com.github.srain3.sociallikes.gui.GuidebookBookUI
import java.util.UUID
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.block.Sign
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.player.PlayerEditBookEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTakeLecternBookEvent
import org.bukkit.inventory.EquipmentSlot

internal data class GuideTeleportRecord(val buildId: Int, val atMillis: Long)

internal fun canGuideTeleport(
    destinationLiked: Boolean,
    lastTeleport: GuideTeleportRecord?,
    nowMillis: Long,
    cooldownMillis: Long,
): Boolean =
    destinationLiked || lastTeleport == null || nowMillis - lastTeleport.atMillis >= cooldownMillis

internal fun guidebookCooldownMillis(seconds: Int): Long = seconds.coerceAtLeast(0).toLong() * 1000

object GuidebookListener : Listener {

  private val addModes = mutableMapOf<UUID, Int>()
  private val descriptionModes = mutableMapOf<UUID, Int>()
  private val lastTeleports = mutableMapOf<UUID, GuideTeleportRecord>()
  private val plainText = PlainTextComponentSerializer.plainText()

  fun startAddMode(player: org.bukkit.entity.Player, guidebookId: Int) {
    descriptionModes.remove(player.uniqueId)
    addModes[player.uniqueId] = guidebookId
    player.sendMessage(Tools.socialLikesLOGO + " &e編集キーを持って、追加するSL看板を右クリックしてください。".color())
  }

  fun startDescriptionMode(player: org.bukkit.entity.Player, guidebookId: Int) {
    addModes.remove(player.uniqueId)
    descriptionModes[player.uniqueId] = guidebookId
  }

  fun handleSignRightClick(event: PlayerInteractEvent, sign: Sign): Boolean {
    if (event.hand != EquipmentSlot.HAND) return false
    val item = event.player.inventory.itemInMainHand
    val editorId = GuidebookService.editorId(item) ?: return false
    if (descriptionModes[event.player.uniqueId] == editorId) return false
    event.isCancelled = true
    if (!ready(event.player)) return true
    if (addModes[event.player.uniqueId] == editorId) {
      val build =
          Events.readSignId(sign)?.let(Data::getSLData)
              ?: Data.getSLDataAll().firstOrNull {
                it.worldName == sign.world.name &&
                    it.loc.blockX == sign.x &&
                    it.loc.blockY == sign.y &&
                    it.loc.blockZ == sign.z
              }
      if (
          build == null ||
              build.worldName != sign.world.name ||
              build.loc.blockX != sign.x ||
              build.loc.blockY != sign.y ||
              build.loc.blockZ != sign.z ||
              (!Tools.isSLSign(sign) && !Tools.isLegacySLSign(sign))
      ) {
        event.player.sendMessage(Tools.socialLikesLOGO + " &c有効なSL看板ではありません。".color())
        return true
      }
      if (GuidebookService.addBuild(event.player, editorId, build)) {
        addModes.remove(event.player.uniqueId)
        GuidebookBookUI.openEditor(event.player, editorId)
      }
      return true
    }

    GuidebookBookUI.openEditor(event.player, editorId)
    return true
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
  fun onInteract(event: PlayerInteractEvent) {
    if (event.hand != EquipmentSlot.HAND) return
    val item = event.player.inventory.itemInMainHand
    val touristId = GuidebookService.touristId(item)
    if (touristId != null) {
      if (!ready(event.player)) {
        event.isCancelled = true
        return
      }
      when (event.action) {
        Action.LEFT_CLICK_AIR,
        Action.LEFT_CLICK_BLOCK -> {
          event.isCancelled = true
          teleport(event.player, touristId)
        }
        Action.RIGHT_CLICK_AIR,
        Action.RIGHT_CLICK_BLOCK ->
            if (opensBook(event)) {
              event.isCancelled = true
              openTouristInfo(event.player, touristId)
            }
        else -> Unit
      }
      return
    }

    val editorId = GuidebookService.editorId(item) ?: return
    if (descriptionModes[event.player.uniqueId] == editorId && opensBook(event)) return
    if (!ready(event.player)) {
      event.isCancelled = true
      return
    }
    if (opensBook(event)) {
      event.isCancelled = true
      GuidebookBookUI.openEditor(event.player, editorId)
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun onEditBook(event: PlayerEditBookEvent) {
    val guidebookId =
        event.newBookMeta.persistentDataContainer.get(
            GuidebookService.editorKey,
            org.bukkit.persistence.PersistentDataType.INTEGER,
        ) ?: return
    event.isSigning = false
    if (descriptionModes[event.player.uniqueId] != guidebookId) return
    descriptionModes.remove(event.player.uniqueId)

    val page = event.newBookMeta.pages().firstOrNull()?.let(plainText::serialize).orEmpty()
    val maxLines = GuidebookService.descriptionMaxLines()
    val description = GuidebookRules.description(page, maxLines)
    event.newBookMeta = event.newBookMeta.apply { pages(listOf(Component.text(description.text))) }
    if (description.truncated) {
      event.player.sendMessage(Tools.socialLikesLOGO + " &e説明文は${maxLines}行までに切り詰めました。".color())
    }
    GuidebookService.setDescription(event.player, guidebookId, description.text)
    Bukkit.getScheduler()
        .runTask(
            Tools.plugin,
            Runnable { GuidebookBookUI.openEditor(event.player, guidebookId) },
        )
  }

  /** 右クリックで本を開いてよいか。看板・チェストなど元から右クリック操作があるブロックはそちらを優先する */
  private fun opensBook(event: PlayerInteractEvent): Boolean =
      event.action == Action.RIGHT_CLICK_AIR ||
          (event.action == Action.RIGHT_CLICK_BLOCK &&
              !isInteractableBlock(event.clickedBlock?.type))

  // Paper 26.3ではMaterial.isInteractable/BlockType.isInteractableがともに非推奨で代替APIが未提供のため局所抑制
  @Suppress("DEPRECATION")
  private fun isInteractableBlock(material: org.bukkit.Material?): Boolean =
      material?.isInteractable == true

  @EventHandler
  fun onJoin(event: PlayerJoinEvent) {
    GuidebookBookUI.removeViewBooks(event.player)
  }

  @EventHandler
  fun onCloseInventory(event: InventoryCloseEvent) {
    (event.player as? org.bukkit.entity.Player)?.let { GuidebookBookUI.closed(it, event.view) }
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun onTakeLecternBook(event: PlayerTakeLecternBookEvent) {
    if (GuidebookBookUI.isViewBook(event.player.openInventory.topInventory.getItem(0))) {
      event.isCancelled = true
    }
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    addModes.remove(event.player.uniqueId)
    descriptionModes.remove(event.player.uniqueId)
    GuidebookBookUI.clear(event.player.uniqueId)
  }

  fun teleport(player: org.bukkit.entity.Player, guidebookId: Int, buildId: Int? = null) {
    val guidebook = SLDatabase.loadGuidebookBlocking(guidebookId)
    if (guidebook == null || !guidebook.published) {
      player.sendMessage(Tools.socialLikesLOGO + " &cこのガイドブックは現在公開されていません。".color())
      return
    }
    if (buildId != null && buildId !in SLDatabase.loadGuidebookEntriesBlocking(guidebookId)) {
      player.sendMessage(Tools.socialLikesLOGO + " &cこのガイドブックは現在公開されていません。".color())
      return
    }
    val destinationLiked =
        buildId?.let { Data.getSLData(it)?.likes?.contains(player.uniqueId) == true } == true
    withTeleportCooldown(player, destinationLiked) {
      if (buildId == null) GuidebookService.teleportToNext(player, guidebook)
      else buildId.takeIf { GuidebookService.teleportToBuild(player, it) }
    }
  }

  private fun withTeleportCooldown(
      player: org.bukkit.entity.Player,
      destinationLiked: Boolean,
      teleport: () -> Int?,
  ) {
    val now = System.currentTimeMillis()
    val cooldownMillis =
        guidebookCooldownMillis(Tools.plugin.config.getInt("guidebook.teleportCooldownSeconds", 30))
    val lastTeleport = lastTeleports[player.uniqueId]
    if (
        !canGuideTeleport(
            destinationLiked,
            lastTeleport,
            now,
            cooldownMillis,
        )
    ) {
      val remaining = cooldownMillis - (now - lastTeleport!!.atMillis)
      player.sendMessage(
          Tools.socialLikesLOGO + " &eあと${(remaining + 999) / 1000}秒で再び案内できます。".color()
      )
      return
    }
    val teleportedBuildId = teleport() ?: return
    if (!destinationLiked) {
      lastTeleports[player.uniqueId] = GuideTeleportRecord(teleportedBuildId, now)
    }
  }

  private fun openTouristInfo(player: org.bukkit.entity.Player, guidebookId: Int) {
    val guidebook = SLDatabase.loadGuidebookBlocking(guidebookId)
    if (guidebook == null || !guidebook.published) {
      player.sendMessage(Tools.socialLikesLOGO + " &cこのガイドブックは現在公開されていません。".color())
      return
    }
    GuidebookBookUI.openInfo(player, guidebook)
  }

  private fun ready(player: org.bukkit.entity.Player): Boolean {
    if (Data.loading) return true
    player.sendMessage(Tools.socialLikesLOGO + " &e現在ロード作業中です、しばらくお待ち下さい。".color())
    return false
  }
}
