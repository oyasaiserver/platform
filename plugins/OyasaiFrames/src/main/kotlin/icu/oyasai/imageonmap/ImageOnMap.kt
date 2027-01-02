package icu.oyasai.imageonmap

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldguard.WorldGuard
import com.sk89q.worldguard.bukkit.WorldGuardPlugin
import icu.oyasai.frames.OyasaiFrames
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.MapId
import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.BitSet
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Rotation
import org.bukkit.block.BlockFace
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.TabExecutor
import org.bukkit.entity.GlowItemFrame
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.hanging.HangingBreakEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.server.MapInitializeEvent
import org.bukkit.event.world.EntitiesUnloadEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.MapMeta
import org.bukkit.map.MapCanvas
import org.bukkit.map.MapRenderer
import org.bukkit.map.MapView
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin

internal enum class TomapAction {
  CREATE,
  LIST,
  ALL,
  INFO,
  GIVE,
  DELETE,
  RECOMPRESS,
  DEDUPE,
  REMOVE,
  GLOW,
  WHERE,
  USAGE,
}

internal fun tomapAction(args: List<String>): TomapAction =
    when {
      args.firstOrNull()?.startsWith("http://") == true ||
          args.firstOrNull()?.startsWith("https://") == true -> TomapAction.CREATE
      args.firstOrNull() == "list" -> TomapAction.LIST
      args.firstOrNull() == "all" -> TomapAction.ALL
      args.firstOrNull() == "info" -> TomapAction.INFO
      args.firstOrNull() == "give" -> TomapAction.GIVE
      args.firstOrNull() == "delete" -> TomapAction.DELETE
      args.firstOrNull() == "recompress" -> TomapAction.RECOMPRESS
      args.firstOrNull() == "dedupe" -> TomapAction.DEDUPE
      args.firstOrNull() == "remove" -> TomapAction.REMOVE
      args.firstOrNull() == "glow" -> TomapAction.GLOW
      args.firstOrNull() == "where" -> TomapAction.WHERE
      else -> TomapAction.USAGE
    }

internal fun exceedsLimit(current: Int, added: Int, limit: Int, bypass: Boolean): Boolean =
    !bypass && current.toLong() + added > limit

internal fun allNearbyReceived(
    imageId: Long,
    nearbyPlayers: Collection<UUID>,
    sentImages: Map<UUID, Set<Long>>,
): Boolean = nearbyPlayers.all { imageId in sentImages[it].orEmpty() }

open class ImageOnMap : JavaPlugin(), Listener, TabExecutor {
  private val dbThread = Executors.newSingleThreadExecutor { r -> Thread(r, "imageonmap-db") }
  private val imageThreads = Executors.newFixedThreadPool(2) { r -> Thread(r, "imageonmap-image") }
  private val permits = Semaphore(2)
  private val active = mutableSetOf<UUID>()
  private val pendingMaps = mutableSetOf<Int>()
  private val mapIds = BitSet()
  private val animations = AnimationIndex()
  private val animatedFrames = mutableMapOf<Long, MutableMap<UUID, ItemFrame>>()
  private val frameImages = mutableMapOf<UUID, Long>()
  private val shownFrames = mutableMapOf<Long, Int>()
  private val sentImages = mutableMapOf<UUID, MutableSet<Long>>()
  private val pushQueues = mutableMapOf<UUID, ArrayDeque<Pair<Long, Int>>>()
  private val viewerBudgets = mutableMapOf<UUID, ViewerMapBudget>()
  private var ticks = 0L
  private var pushPerTick = 20
  private var maxMapsPerViewer = 3000
  private val removing = mutableSetOf<UUID>()
  private val frameRecords = mutableMapOf<UUID, FrameRecord>()
  private val suspected = mutableSetOf<UUID>()
  private val unloaded = mutableSetOf<UUID>()
  private var removalScheduled = false
  private val frameQueue = ArrayDeque<UUID>()
  private val queued = mutableSetOf<UUID>()
  private var adoptionInFlight = false
  private val gui = mutableMapOf<UUID, Gui>()
  private lateinit var store: MapStore
  private lateinit var marker: NamespacedKey
  private lateinit var managedKey: NamespacedKey
  private lateinit var legacyKey: NamespacedKey
  private lateinit var glowKey: NamespacedKey
  private var ready = false
  private var recompressRunning = false
  private var dedupeRunning = false

  private data class Gui(
      val inventory: Inventory,
      val page: Int,
      val entries: List<Listing>,
      val owner: UUID? = null,
      val admin: Boolean = false,
      val all: Boolean = false,
      val confirm: Long? = null,
      val deleteStage: Int = 0,
  )

  override fun onEnable() {
    marker = NamespacedKey("imageonmap", "splatter")
    managedKey = NamespacedKey("imageonmap", "managed")
    legacyKey = NamespacedKey("imageonmap", "legacy")
    glowKey = NamespacedKey("imageonmap", "glow")
    saveDefaultConfig()
    try {
      ImageSource.registerWebp()
      store = MapStore(dataFolder.resolve("pictures.db"))
      pushPerTick = getConfig().getInt("animation.push-maps-per-tick", 50).coerceAtLeast(1)
      maxMapsPerViewer = getConfig().getInt("animation.max-maps-per-viewer", 3000).coerceAtLeast(1)
      val (ids, frames, savedAnimations) =
          dbThread
              .submit(
                  java.util.concurrent.Callable {
                    store.open()
                    Triple(store.mapIds(), store.allFrames(), store.animations())
                  }
              )
              .get()
      mapIds.or(ids)
      savedAnimations.forEach(animations::add)
      frames.forEach { frameRecords[it.uuid] = it }
      ready = true
    } catch (e: Exception) {
      logger.severe("ImageOnMap disabled: ${e.cause?.message ?: e.message}")
      return
    }
    server.pluginManager.registerEvents(this, this)
    getCommand("tomap")?.setExecutor(this)
    server.scheduler.runTaskTimer(this, Runnable(::processFrameQueue), 1L, 1L)
    server.scheduler.runTaskTimer(this, Runnable(::animationTick), 1L, 1L)
    server.worlds.forEach { world ->
      world.loadedChunks.forEach { chunk ->
        chunk.entities.filterIsInstance<ItemFrame>().forEach(::considerFrame)
      }
    }
    server.onlinePlayers.forEach { inspectInventory(it) }
  }

  override fun onDisable() {
    ready = false
    imageThreads.shutdownNow()
    ImageSource.close()
    if (::store.isInitialized) runCatching { dbThread.submit { store.close() }.get() }
    dbThread.shutdown()
  }

  private fun <T> database(block: () -> T): CompletableFuture<T> =
      CompletableFuture.supplyAsync(block, dbThread)

  private fun main(block: () -> Unit) {
    if (isEnabled) server.scheduler.runTask(this, Runnable(block))
  }

  private fun error(e: Throwable): String = (e.cause ?: e).message?.take(100) ?: "処理に失敗しました"

  private fun message(sender: CommandSender, text: String) = sender.sendMessage(text)

  private class OnceRenderer(@Volatile var tile: MapTile? = null) : MapRenderer(false) {
    @Volatile var drawn = false

    override fun isExplorerMap(): Boolean = false

    override fun render(view: MapView, canvas: MapCanvas, player: Player) {
      val image = tile ?: return
      image.draw(canvas)
      drawn = true
      tile = null
    }
  }

  private class BlankRenderer : MapRenderer(false) {
    private var drawn = false

    override fun isExplorerMap(): Boolean = false

    override fun render(view: MapView, canvas: MapCanvas, player: Player) {
      if (drawn) return
      val clear = java.awt.Color(0, 0, 0, 0)
      for (x in 0 until 128) for (y in 0 until 128) canvas.setPixelColor(x, y, clear)
      drawn = true
    }
  }

  private fun attach(view: MapView, load: Boolean = true) {
    val id = view.id
    if (
        !ready ||
            !mapIds[id] ||
            view.renderers.any { it is OnceRenderer || it is BlankRenderer } ||
            !pendingMaps.add(id)
    )
        return
    view.renderers.toList().forEach(view::removeRenderer)
    val renderer = OnceRenderer()
    view.addRenderer(renderer)
    if (!load) return
    database { store.tile(id) }
        .whenComplete { tile, failure ->
          main {
            pendingMaps.remove(id)
            if (failure != null) logger.warning("Map $id: ${error(failure)}")
            else if (tile != null && renderer in view.renderers) renderer.tile = tile
          }
        }
  }

  private fun attachItem(item: ItemStack?) {
    val meta = item?.itemMeta as? MapMeta ?: return
    if (meta.hasMapId()) server.getMap(meta.mapId)?.let { attach(it) }
  }

  private fun blank(ids: List<Int>) {
    ids.forEach { id ->
      val view = server.getMap(id) ?: return@forEach
      view.renderers.toList().forEach(view::removeRenderer)
      view.addRenderer(BlankRenderer())
      view.setLocked(true)
      server.onlinePlayers.forEach { it.sendMap(view) }
    }
  }

  private fun inspectInventory(player: Player) {
    player.inventory.contents.forEach(::attachItem)
  }

  @EventHandler fun mapInit(e: MapInitializeEvent) = attach(e.map)

  private fun mapId(item: ItemStack): Int? =
      (item.itemMeta as? MapMeta)?.let { if (it.hasMapId()) animations.base(it.mapId) else null }

  private fun untrack(uuid: UUID) {
    frameImages.remove(uuid)?.let { imageId ->
      animatedFrames[imageId]?.remove(uuid)
      if (animatedFrames[imageId].isNullOrEmpty()) {
        animatedFrames.remove(imageId)
        shownFrames.remove(imageId)
      }
    }
  }

  private fun track(frame: ItemFrame, baseId: Int) {
    val imageId = animations.tile(baseId)?.imageId
    if (frameImages[frame.uniqueId] != imageId) untrack(frame.uniqueId)
    if (imageId != null) {
      if (frame.uniqueId !in animatedFrames[imageId].orEmpty()) shownFrames.remove(imageId)
      frameImages[frame.uniqueId] = imageId
      animatedFrames.getOrPut(imageId) { mutableMapOf() }[frame.uniqueId] = frame
    }
  }

  private fun nearby(player: Player, frame: ItemFrame): Boolean =
      player.world == frame.world && player.location.distanceSquared(frame.location) <= 64.0 * 64

  private fun animationTick() {
    ticks++
    if (ticks % 20L == 1L) {
      server.onlinePlayers.forEach { player ->
        val sent = sentImages.getOrPut(player.uniqueId) { mutableSetOf() }
        val queue = pushQueues.getOrPut(player.uniqueId) { ArrayDeque() }
        val budget = viewerBudgets.getOrPut(player.uniqueId) { ViewerMapBudget() }
        val playerLocation = player.location
        val nearbyImages = animatedFrames.mapNotNull { (imageId, frames) ->
          val animation = animations.animations[imageId] ?: return@mapNotNull null
          val distance =
              frames.values
                  .asSequence()
                  .filter { it.isValid && it.world == player.world }
                  .map { playerLocation.distanceSquared(it.location) }
                  .filter { it <= 64.0 * 64 }
                  .minOrNull() ?: return@mapNotNull null
          NearbyImage(imageId, animation.ids.size, distance)
        }
        budget
            .admitNearby(
                nearbyImages.filter { image ->
                  image.id !in sent && queue.none { it.first == image.id }
                },
                maxMapsPerViewer,
            )
            .forEach { imageId ->
              val animation = animations.animations.getValue(imageId)
              animation.ids.forEach { id ->
                queue.addLast(imageId to id)
                server.getMap(id)?.let { attach(it, false) }
              }
              database { store.tilesForPush(imageId) }
                  .whenComplete { tiles, failure ->
                    main {
                      if (failure != null) {
                        logger.warning("Image $imageId: ${error(failure)}")
                        val remaining = queue.count { it.first == imageId }
                        queue.removeIf { it.first == imageId }
                        budget.releaseQueued(remaining)
                        sentImages[player.uniqueId]?.remove(imageId)
                      } else if (imageId in animations.animations) {
                        tiles.forEach { (id, tile) ->
                          pendingMaps.remove(id)
                          server
                              .getMap(id)
                              ?.renderers
                              ?.filterIsInstance<OnceRenderer>()
                              ?.firstOrNull()
                              ?.let { if (!it.drawn) it.tile = tile }
                        }
                      }
                    }
                  }
            }
        if (queue.size > 1) {
          val distances = nearbyImages.associate { it.id to it.distanceSquared }
          val ordered =
              queue.sortedWith(
                  compareBy<Pair<Long, Int>> { distances[it.first] ?: Double.POSITIVE_INFINITY }
                      .thenBy { it.first }
              )
          queue.clear()
          queue.addAll(ordered)
        }
      }
    }
    server.onlinePlayers.forEach { player ->
      val queue = pushQueues[player.uniqueId] ?: return@forEach
      val budget = viewerBudgets[player.uniqueId] ?: return@forEach
      var sent = 0
      while (sent < pushPerTick && queue.isNotEmpty()) {
        val (imageId, mapId) = queue.first()
        val view = if (imageId in animations.animations) server.getMap(mapId) else null
        if (view == null) {
          val remaining = queue.count { it.first == imageId }
          queue.removeIf { it.first == imageId }
          budget.releaseQueued(remaining)
          sentImages[player.uniqueId]?.remove(imageId)
          continue
        }
        attach(view)
        val renderer = view.renderers.filterIsInstance<OnceRenderer>().firstOrNull()
        if (renderer == null || (renderer.tile == null && !renderer.drawn)) break
        // ponytail: vanilla も額縁の地図をプレイヤーごとに 1 回送るため、最初の 1 周は最大 2 回送信される。
        player.sendMap(view)
        sent++
        queue.removeFirst()
        budget.delivered()
        if (queue.firstOrNull()?.first != imageId) sentImages[player.uniqueId]?.add(imageId)
      }
    }
    animatedFrames.forEach { (imageId, frames) ->
      val animation = animations.animations[imageId] ?: return@forEach
      val viewers =
          server.onlinePlayers.filter { player ->
            frames.values.any { it.isValid && nearby(player, it) }
          }
      if (viewers.isEmpty()) return@forEach
      val current =
          if (allNearbyReceived(imageId, viewers.map { it.uniqueId }, sentImages))
              animation.frameAt(ticks)
          else 0
      if (shownFrames[imageId] == current) return@forEach
      // ponytail: 上限を超えた人が 1 人でも近くにいると全員にコマ 0 を見せる。人ごとに見せ分けるには額縁のアイテムを個別のパケットで送る必要がある。
      frames.values.removeIf { !it.isValid }
      frames.values.forEach { frame ->
        val currentId =
            (frame.item.itemMeta as? MapMeta)?.takeIf { it.hasMapId() }?.mapId ?: return@forEach
        val baseId = animations.base(currentId)
        val tile = animations.tile(baseId) ?: return@forEach
        val nextId = animation.slots[current * animation.tiles + tile.tile]
        if (nextId != currentId) frame.setItem(item(nextId), false)
      }
      shownFrames[imageId] = current
    }
  }

  private fun managed(frame: ItemFrame): Boolean =
      frame.persistentDataContainer.get(managedKey, PersistentDataType.BYTE) == 1.toByte()

  private fun legacy(frame: ItemFrame): Boolean =
      frame.persistentDataContainer.get(legacyKey, PersistentDataType.BYTE) == 1.toByte()

  private fun mark(frame: ItemFrame, legacy: Boolean) {
    frame.persistentDataContainer.set(managedKey, PersistentDataType.BYTE, 1)
    frame.persistentDataContainer.set(legacyKey, PersistentDataType.BYTE, if (legacy) 1 else 0)
    frame.isFixed = true
    frame.setItemDropChance(0f)
  }

  private fun record(frame: ItemFrame, id: Int, legacy: Boolean) =
      FrameRecord(
          frame.uniqueId,
          id,
          frame.world.uid,
          frame.location.blockX,
          frame.location.blockY,
          frame.location.blockZ,
          frame.facing.name,
          System.currentTimeMillis(),
          legacy,
      )

  private fun remember(frame: ItemFrame, id: Int, legacy: Boolean) {
    track(frame, id)
    val old = frameRecords[frame.uniqueId]
    val current = record(frame, id, legacy)
    if (
        old?.let {
          it.mapId == current.mapId &&
              it.world == current.world &&
              it.x == current.x &&
              it.y == current.y &&
              it.z == current.z &&
              it.facing == current.facing &&
              it.legacy == current.legacy
        } == true
    )
        return
    val updated =
        current.copy(
            placedAt = old?.placedAt ?: current.placedAt,
            detected = old?.detected ?: !current.legacy,
        )
    frameRecords[frame.uniqueId] = updated
    database { store.saveFrames(listOf(updated)) }
        .whenComplete { _, failure ->
          if (failure != null) logger.warning("Frame save: ${error(failure)}")
        }
  }

  private fun forget(uuid: UUID) {
    untrack(uuid)
    frameRecords.remove(uuid)
    database { store.deleteFrames(listOf(uuid)) }
        .whenComplete { _, failure ->
          if (failure != null) logger.warning("Frame deletion: ${error(failure)}")
        }
  }

  private fun locker() = (this as OyasaiFrames).locker()

  private fun lockOwner(frame: ItemFrame): UUID? {
    return (this as OyasaiFrames).lockOwner(frame)
  }

  internal open fun canBuild(player: Player, at: Location): Boolean {
    if (!runCatching { server.pluginManager.isPluginEnabled("WorldGuard") }.getOrDefault(false))
        return true
    val local = WorldGuardPlugin.inst().wrapPlayer(player)
    val world = BukkitAdapter.adapt(at.world)
    val platform = WorldGuard.getInstance().platform
    return platform.sessionManager.hasBypass(local, world) ||
        platform.regionContainer.createQuery().testBuild(BukkitAdapter.adapt(at), local)
  }

  private fun clearDeleted(frame: ItemFrame) {
    if (legacy(frame)) {
      frame.setItem(ItemStack(Material.AIR), false)
      frame.persistentDataContainer.remove(managedKey)
      frame.persistentDataContainer.remove(legacyKey)
      frame.isFixed = false
      frame.setItemDropChance(1f)
    } else {
      locker()?.db?.unlockFrame(frame.uniqueId)
      discard(frame)
    }
  }

  private fun discard(frame: ItemFrame) {
    removing.add(frame.uniqueId)
    frame.remove()
    removing.remove(frame.uniqueId)
  }

  private fun considerFrame(frame: ItemFrame) {
    val id = mapId(frame.item)
    if (managed(frame)) {
      if (id == null || !mapIds[id]) enqueue(frame)
      else {
        attachItem(frame.item)
        remember(frame, id, legacy(frame))
      }
    } else if (id != null && mapIds[id]) {
      attachItem(frame.item)
      enqueue(frame)
    }
  }

  private fun enqueue(frame: ItemFrame) {
    if (queued.add(frame.uniqueId)) frameQueue.addLast(frame.uniqueId)
  }

  @EventHandler
  fun entityAdded(e: EntityAddToWorldEvent) {
    val frame = e.entity as? ItemFrame ?: return
    considerFrame(frame)
  }

  @EventHandler
  fun entityRemoved(e: EntityRemoveFromWorldEvent) {
    val frame = e.entity as? ItemFrame ?: return
    untrack(frame.uniqueId)
    if (!managed(frame) || frame.uniqueId in removing) return
    suspected.add(frame.uniqueId)
    scheduleRemovalCheck()
  }

  private fun scheduleRemovalCheck() {
    if (!removalScheduled) {
      removalScheduled = true
      server.scheduler.runTaskLater(this, Runnable(::resolveRemovals), 1L)
    }
  }

  @EventHandler
  fun entitiesUnload(e: EntitiesUnloadEvent) {
    e.entities.filterIsInstance<ItemFrame>().forEach {
      untrack(it.uniqueId)
      unloaded.add(it.uniqueId)
    }
    if (unloaded.isNotEmpty()) scheduleRemovalCheck()
  }

  private fun resolveRemovals() {
    removedFrames(suspected, unloaded) { server.getEntity(it) != null }
        .forEach { uuid ->
          forget(uuid)
          locker()?.db?.unlockFrame(uuid)
        }
    suspected.clear()
    unloaded.clear()
    removalScheduled = false
  }

  private fun processFrameQueue() {
    if (adoptionInFlight) return
    val frames = buildList {
      repeat(minOf(50, frameQueue.size)) {
        val uuid = frameQueue.removeFirst()
        queued.remove(uuid)
        val frame = server.getEntity(uuid) as? ItemFrame
        if (frame?.isValid == true) add(frame)
      }
    }
    if (frames.isEmpty()) return
    adoptionInFlight = true
    val ids = frames.mapNotNull { mapId(it.item) }.distinct()
    database { ids.associateWith(store::ownerByMap) }
        .whenComplete { owners, failure ->
          main {
            adoptionInFlight = false
            if (failure != null) {
              logger.warning("Frame adoption: ${error(failure)}")
              return@main
            }
            frames.forEach { frame ->
              if (!frame.isValid) return@forEach
              val id = mapId(frame.item)
              if (managed(frame)) {
                if (id == null || !mapIds[id]) {
                  forget(frame.uniqueId)
                  clearDeleted(frame)
                } else remember(frame, id, legacy(frame))
              } else if (id != null && mapIds[id]) {
                if (id !in owners) {
                  enqueue(frame)
                  return@forEach
                }
                mark(frame, true)
                remember(frame, id, true)
                // ponytail: Runtime locks use the image author without looking up the placer;
                // reassignment to the placer happens only during migration.
                if (lockOwner(frame) == null) owners[id]?.let { locker()?.db?.lockFrame(frame, it) }
              }
            }
          }
        }
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun protectBreak(e: HangingBreakEvent) {
    val frame = e.entity as? ItemFrame ?: return
    if (managed(frame) && frame.uniqueId !in removing) e.isCancelled = true
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun protectDamage(e: EntityDamageByEntityEvent) {
    val frame = e.entity as? ItemFrame ?: return
    if (managed(frame)) e.isCancelled = true
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun protectAnyDamage(e: EntityDamageEvent) {
    if (e is EntityDamageByEntityEvent) return
    val frame = e.entity as? ItemFrame ?: return
    if (managed(frame)) e.isCancelled = true
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun protectInteract(e: PlayerInteractEntityEvent) {
    val frame = e.rightClicked as? ItemFrame ?: return
    if (managed(frame)) e.isCancelled = true
    if (mapId(e.player.inventory.getItem(e.hand))?.let(mapIds::get) == true) {
      e.isCancelled = true
      message(e.player, "壁を直接右クリックしてください")
    }
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun protectInteractAt(e: PlayerInteractAtEntityEvent) {
    val frame = e.rightClicked as? ItemFrame ?: return
    if (managed(frame)) e.isCancelled = true
    if (mapId(e.player.inventory.getItem(e.hand))?.let(mapIds::get) == true) e.isCancelled = true
  }

  @EventHandler fun join(e: PlayerJoinEvent) = inspectInventory(e.player)

  @EventHandler
  fun quit(e: PlayerQuitEvent) {
    gui.remove(e.player.uniqueId)
    clearPushed(e.player)
    viewerBudgets.remove(e.player.uniqueId)
  }

  @EventHandler fun changedWorld(e: PlayerChangedWorldEvent) = clearPushed(e.player)

  @EventHandler fun respawn(e: PlayerRespawnEvent) = clearPushed(e.player)

  private fun clearPushed(player: Player) {
    sentImages.remove(player.uniqueId)
    pushQueues.remove(player.uniqueId)
    viewerBudgets[player.uniqueId]?.reset()
  }

  @EventHandler
  fun inventoryClose(e: InventoryCloseEvent) {
    val player = e.player as? Player ?: return
    if (gui[player.uniqueId]?.inventory === e.inventory) gui.remove(player.uniqueId)
  }

  @EventHandler
  fun held(e: PlayerItemHeldEvent) {
    main { attachItem(e.player.inventory.getItem(e.newSlot)) }
  }

  @EventHandler
  fun pickup(e: EntityPickupItemEvent) {
    if (e.entity is Player) attachItem(e.item.itemStack)
  }

  @EventHandler
  fun swap(e: PlayerSwapHandItemsEvent) {
    attachItem(e.mainHandItem)
    attachItem(e.offHandItem)
  }

  @EventHandler
  fun inventoryClick(e: InventoryClickEvent) {
    val player = e.whoClicked as? Player ?: return
    val state = gui[player.uniqueId]
    if (state != null && e.view.topInventory === state.inventory) {
      e.isCancelled = true
      if (e.clickedInventory !== state.inventory) return
      if (state.confirm != null) {
        if (state.deleteStage > 0) {
          if (!player.hasPermission("imageonmap.deleteother")) return
          if (state.deleteStage == 1 && e.rawSlot == 22) openDeleteStage2(player, state)
          else if (state.deleteStage == 2 && e.rawSlot == 40) deleteImage(player, state)
          else if (e.rawSlot == 31) returnFromConfirm(player, state)
        } else if (e.rawSlot == 22) {
          val owner = player.uniqueId
          database { store.hide(owner, state.confirm) }
              .whenComplete { _, failure ->
                main {
                  if (gui[player.uniqueId] !== state) return@main
                  if (failure != null) message(player, "非表示にできません: ${error(failure)}")
                  else openList(player, state.page, owner, false, false)
                }
              }
        } else if (e.rawSlot == 31) returnFromConfirm(player, state)
      } else if (e.rawSlot in 0 until state.entries.size) {
        val entry = state.entries[e.rawSlot]
        if (e.isRightClick) {
          if (state.admin) {
            if (player.hasPermission("imageonmap.deleteother"))
                openDeleteConfirm(player, entry.id, state)
          } else openConfirm(player, state, entry.id)
        } else if (
            player.hasPermission(if (state.admin) "imageonmap.getother" else "imageonmap.get")
        )
            givePoster(player, entry.id)
      } else if (e.rawSlot == 45 && state.page > 0)
          openList(player, state.page - 1, state.owner, state.admin, state.all)
      else if (e.rawSlot == 53 && state.entries.size == 45)
          openList(player, state.page + 1, state.owner, state.admin, state.all)
      return
    }
    main { inspectInventory(player) }
  }

  @EventHandler
  fun inventoryDrag(e: InventoryDragEvent) {
    val p = e.whoClicked as? Player ?: return
    gui[p.uniqueId]?.let { if (e.view.topInventory === it.inventory) e.isCancelled = true }
    main { inspectInventory(p) }
  }

  private fun item(id: Int): ItemStack =
      ItemStack(Material.FILLED_MAP).also {
        it.setData(DataComponentTypes.MAP_ID, MapId.mapId(id))
        attachItem(it)
      }

  private fun splatter(poster: Poster): ItemStack =
      item(poster.ids[0]).also {
        if (poster.ids.size == 1) return@also
        val meta = it.itemMeta as MapMeta
        meta.persistentDataContainer.set(marker, PersistentDataType.BYTE, 1)
        meta.setEnchantmentGlintOverride(true)
        meta.displayName(Component.text("ポスター ${poster.columns}×${poster.rows}"))
        meta.lore(listOf(Component.text("壁の左下を右クリックして貼る"), Component.text("/tomap remove で外す")))
        it.itemMeta = meta
      }

  private fun deliver(player: Player, item: ItemStack) {
    player.inventory.addItem(item).values.forEach {
      player.world.dropItemNaturally(player.location, it)
    }
  }

  private fun icon(material: Material, name: String): ItemStack =
      ItemStack(material).also {
        val meta = it.itemMeta
        meta.displayName(Component.text(name))
        it.itemMeta = meta
      }

  private fun givePoster(player: Player, id: Long) {
    database { store.poster(id) }
        .whenComplete { poster, failure ->
          main {
            if (failure != null || poster == null) message(player, "画像の索引を読めません")
            else {
              deliver(player, splatter(poster))
              message(player, "画像を渡しました")
            }
          }
        }
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!ready) return true
    when (tomapAction(args.toList())) {
      TomapAction.CREATE -> {
        if (!sender.hasPermission("imageonmap.new")) return denied(sender)
        val player = sender as? Player ?: return playerOnly(sender)
        val resize =
            when {
              args.size == 1 -> null
              args.size == 2 && args[1] == "resize" -> 1 to 1
              args.size == 4 && args[1] == "resize" -> {
                val w = args[2].toIntOrNull()
                val h = args[3].toIntOrNull()
                if (w == null || h == null || w <= 0 || h <= 0) {
                  message(sender, "使えない引数です")
                  return true
                }
                w to h
              }
              else -> {
                message(sender, "使えない引数です")
                return true
              }
            }
        create(player, args[0], resize)
      }
      TomapAction.LIST -> {
        val player = sender as? Player ?: return playerOnly(sender)
        if (args.size == 1) {
          if (!sender.hasPermission("imageonmap.list")) return denied(sender)
          openList(player, 0, player.uniqueId, false, false)
        } else if (args.size == 2) {
          if (!sender.hasPermission("imageonmap.listother")) return denied(sender)
          // getOfflinePlayer(name) は未知の名前で Mojang へ同期問い合わせしうるので、キャッシュだけ引く
          val target = server.getOfflinePlayerIfCached(args[1])
          if (target == null) message(sender, "プレイヤーが見つかりません")
          else openList(player, 0, target.uniqueId, true, false)
        } else usage(sender)
      }
      TomapAction.ALL -> {
        if (!sender.hasPermission("imageonmap.listother")) return denied(sender)
        val player = sender as? Player ?: return playerOnly(sender)
        if (args.size == 1) openList(player, 0, null, true, true) else usage(sender)
      }
      TomapAction.INFO -> {
        val player = sender as? Player ?: return playerOnly(sender)
        if (args.size == 1) showInfo(player) else usage(sender)
      }
      TomapAction.GIVE -> {
        if (!sender.hasPermission("imageonmap.give")) return denied(sender)
        val target = args.getOrNull(1)?.let(server::getPlayerExact)
        val id = args.getOrNull(2)?.toLongOrNull()
        if (args.size != 3 || target == null || id == null) usage(sender)
        else givePoster(target, id)
      }
      TomapAction.DELETE -> {
        if (!sender.hasPermission("imageonmap.deleteother")) return denied(sender)
        val player = sender as? Player ?: return playerOnly(sender)
        val id = args.getOrNull(1)?.toLongOrNull()
        if (args.size != 2 || id == null) usage(sender) else openDeleteConfirm(player, id, null)
      }
      TomapAction.RECOMPRESS -> {
        if (!sender.hasPermission("imageonmap.deleteother")) return denied(sender)
        val id = args.getOrNull(1)?.toLongOrNull()
        if (args.size != 2 || (args[1] != "all" && (id == null || id <= 0))) usage(sender)
        else recompress(sender, if (args[1] == "all") null else id)
      }
      TomapAction.DEDUPE -> {
        if (!sender.hasPermission("imageonmap.deleteother")) return denied(sender)
        if (args.size != 1) usage(sender) else dedupe(sender)
      }
      TomapAction.REMOVE -> {
        if (!sender.hasPermission("imageonmap.removesplattermap")) return denied(sender)
        val player = sender as? Player ?: return playerOnly(sender)
        if (args.size == 1) removeFrames(player) else usage(sender)
      }
      TomapAction.GLOW -> {
        if (!sender.hasPermission("imageonmap.placesplattermap")) return denied(sender)
        val player = sender as? Player ?: return playerOnly(sender)
        when {
          args.size == 1 -> toggleGlow(player)
          args.size == 2 && args[1] in setOf("on", "off") -> {
            val on = args[1] == "on"
            player.persistentDataContainer.set(glowKey, PersistentDataType.BYTE, if (on) 1 else 0)
            message(player, if (on) "これから貼る絵は輝く額縁にします" else "これから貼る絵は普通の額縁にします")
          }
          else -> usage(sender)
        }
      }
      TomapAction.WHERE -> {
        if (!sender.hasPermission("imageonmap.listother")) return denied(sender)
        val id = args.getOrNull(1)?.toLongOrNull()
        if (args.size != 2 || id == null) usage(sender) else where(sender, id)
      }
      TomapAction.USAGE -> usage(sender)
    }
    return true
  }

  private fun denied(sender: CommandSender): Boolean {
    message(sender, "権限がありません")
    return true
  }

  private fun playerOnly(sender: CommandSender): Boolean {
    message(sender, "プレイヤー専用です")
    return true
  }

  private fun recompress(sender: CommandSender, imageId: Long?) {
    if (recompressRunning) {
      message(sender, "作り直しは実行中です")
      return
    }
    recompressRunning = true
    val ids =
        if (imageId == null) database { store.recompressCandidates() }
        else CompletableFuture.completedFuture(listOf(imageId))
    ids.whenComplete { candidates, failure ->
      main {
        if (failure != null) {
          recompressRunning = false
          message(sender, "対象の取得に失敗しました: ${error(failure)}")
          return@main
        }
        var converted = 0
        var skipped = 0
        var failed = 0
        var before = 0L
        var after = 0L
        val pending = ArrayDeque(candidates)
        fun next() {
          val id = pending.removeFirstOrNull()
          if (id == null) {
            recompressRunning = false
            message(
                sender,
                "作り直し完了: ${converted}件、変更前 ${before}B、変更後 ${after}B（対象外 ${skipped}件、失敗 ${failed}件）",
            )
            message(sender, "DB ファイル自体の容量は VACUUM するまで縮みません")
            return
          }
          database { store.recompressImage(id) }
              .whenComplete { result, problem ->
                main {
                  if (problem != null) {
                    failed++
                    logger.warning("Recompress failed image=$id: ${error(problem)}")
                    message(sender, "画像 $id の作り直しに失敗しました: ${error(problem)}")
                  } else if (result == null) {
                    skipped++
                  } else {
                    converted++
                    before += result.before
                    after += result.after
                    logger.info(
                        "Recompressed image=${result.imageId} maps=${result.maps} before=${result.before}B after=${result.after}B"
                    )
                  }
                  if (pending.isEmpty()) next()
                  else server.scheduler.runTaskLater(this, Runnable(::next), 20L)
                }
              }
        }
        next()
      }
    }
  }

  private fun dedupe(sender: CommandSender) {
    if (dedupeRunning) {
      message(sender, "重複保存の整理は実行中です")
      return
    }
    dedupeRunning = true
    message(sender, "重複保存の整理を開始します")
    var maps = 0L
    var before = 0L
    var added = 0L
    fun next() {
      database { store.readDedupeBatch() }
          .thenCompose { rows ->
            CompletableFuture.supplyAsync({ prepareDedupeRows(rows) }, imageThreads)
          }
          .thenCompose { rows -> database { store.writeDedupeBatch(rows) } }
          .whenComplete { batch, failure ->
            main {
              if (failure != null) {
                dedupeRunning = false
                logger.warning("Dedupe failed: ${error(failure)}")
                message(sender, "重複保存の整理に失敗しました: ${error(failure)}。再実行すると残りから続けます")
                return@main
              }
              maps += batch.maps
              before += batch.before
              added += batch.added
              if (batch.maps == 0) {
                dedupeRunning = false
                message(sender, "重複保存の整理完了: ${maps}枚、移動前 ${before}B、blobs に追加 ${added}B")
                message(sender, "DB ファイル自体の容量は VACUUM するまで縮みません")
              } else {
                server.scheduler.runTaskLater(this, Runnable(::next), 20L)
              }
            }
          }
    }
    next()
  }

  private fun usage(sender: CommandSender) {
    message(sender, "使い方:")
    if (sender.hasPermission("imageonmap.new")) message(sender, "/tomap <URL> [resize [幅 高さ]]")
    if (sender.hasPermission("imageonmap.list")) message(sender, "/tomap list")
    message(sender, "/tomap info（見ている額縁か手に持った地図）")
    if (sender.hasPermission("imageonmap.listother")) {
      message(sender, "/tomap list <プレイヤー> / all")
      message(sender, "/tomap where <画像ID>")
    }
    if (sender.hasPermission("imageonmap.give")) message(sender, "/tomap give <プレイヤー> <画像ID>")
    if (sender.hasPermission("imageonmap.deleteother")) {
      message(sender, "/tomap delete <画像ID>")
      message(sender, "/tomap recompress <画像ID|all>")
      message(sender, "/tomap dedupe")
    }
    if (sender.hasPermission("imageonmap.removesplattermap")) message(sender, "/tomap remove")
    if (sender.hasPermission("imageonmap.placesplattermap")) {
      message(sender, "/tomap glow（見ている絵を輝く額縁と普通の額縁で切り替え）")
      message(sender, "/tomap glow <on|off>（これから貼る絵を輝く額縁にするか）")
    }
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> {
    val options =
        when {
          args.size == 1 ->
              buildList {
                if (sender.hasPermission("imageonmap.list")) add("list")
                add("info")
                if (sender.hasPermission("imageonmap.listother")) {
                  add("all")
                  add("where")
                }
                if (sender.hasPermission("imageonmap.give")) add("give")
                if (sender.hasPermission("imageonmap.deleteother")) {
                  add("delete")
                  add("recompress")
                  add("dedupe")
                }
                if (sender.hasPermission("imageonmap.removesplattermap")) add("remove")
                if (sender.hasPermission("imageonmap.placesplattermap")) add("glow")
              }
          args.size == 2 && args[0] == "list" && sender.hasPermission("imageonmap.listother") ->
              server.onlinePlayers.map { it.name }
          args.size == 2 && args[0] == "give" && sender.hasPermission("imageonmap.give") ->
              server.onlinePlayers.map { it.name }
          args.size == 2 &&
              args[0] == "recompress" &&
              sender.hasPermission("imageonmap.deleteother") ->
              listOf("all") + animations.animations.keys.map(Long::toString)
          args.size == 2 && args[0].startsWith("http") && sender.hasPermission("imageonmap.new") ->
              listOf("resize")
          else -> emptyList()
        }
    return options.filter { it.startsWith(args.last(), ignoreCase = true) }
  }

  private fun create(player: Player, url: String, resize: Pair<Int, Int>?) {
    val bypass = player.hasPermission("imageonmap.bypasssize")
    val maxTiles = getConfig().getInt("animation.max-tiles", 16).coerceAtLeast(1)
    val maxFrames = getConfig().getInt("animation.max-frames", 60).coerceAtLeast(1)
    val maxMaps = getConfig().getInt("animation.max-maps", 500).coerceAtLeast(1)
    val maxMapsPerPlayer =
        getConfig().getInt("animation.max-maps-per-player", 2000).coerceAtLeast(1)
    val minDelay = getConfig().getInt("animation.min-delay-ticks", 2).coerceAtLeast(1)
    if (resize != null && !bypass && resize.first.toLong() * resize.second > 100) {
      message(player, "100 枚を超えています")
      return
    }
    if (player.uniqueId in active || !permits.tryAcquire()) {
      message(player, "混雑しています")
      return
    }
    active.add(player.uniqueId)
    val owner = player.uniqueId
    player.sendActionBar(Component.text("画像を読み込み中…"))
    database { if (bypass) 0 else store.animatedMapCount(owner) }
        .thenCompose { current ->
          CompletableFuture.supplyAsync(
              {
                val fetched = ImageSource.fetch(url)
                current to
                    (fetched to
                        ImageSource.prepare(
                            fetched.bytes,
                            resize,
                            bypass,
                            maxTiles,
                            maxFrames,
                            minDelay,
                        ))
              },
              imageThreads,
          )
        }
        .whenComplete { result, failure ->
          main {
            if (failure != null) {
              failCreate(player, url, failure)
              return@main
            }
            val (current, prepared) = result
            val (fetched, tiles) = prepared
            if (!player.isOnline) {
              failCreate(player, url, IllegalStateException("プレイヤーが退出しました"))
              return@main
            }
            if (tiles.delays.isNotEmpty() && !bypass) {
              if (current >= maxMapsPerPlayer) {
                failCreate(
                    player,
                    url,
                    IllegalArgumentException("動く画像の地図は現在 $current 枚、上限 $maxMapsPerPlayer 枚です"),
                )
                return@main
              }
              if (exceedsLimit(tiles.storedTiles.size, 0, maxMaps, false)) {
                failCreate(
                    player,
                    url,
                    IllegalArgumentException(
                        "地図が多すぎます（${tiles.storedTiles.size} 枚、上限 $maxMaps 枚）。コマ数か大きさを減らしてください"
                    ),
                )
                return@main
              }
            }
            database {
                  if (tiles.delays.isNotEmpty() && !bypass) store.animatedMapCount(owner) else 0
                }
                .whenComplete { latest, latestFailure ->
                  main {
                    if (latestFailure != null) {
                      failCreate(player, url, latestFailure)
                      return@main
                    }
                    if (
                        tiles.delays.isNotEmpty() &&
                            exceedsLimit(latest, tiles.storedTiles.size, maxMapsPerPlayer, bypass)
                    ) {
                      failCreate(
                          player,
                          url,
                          IllegalArgumentException("動く画像の地図は現在 $latest 枚、上限 $maxMapsPerPlayer 枚です"),
                      )
                      return@main
                    }
                    val ids =
                        try {
                          List(tiles.storedTiles.size) { Bukkit.createMap(player.world).id }
                        } catch (e: Exception) {
                          failCreate(player, url, e)
                          return@main
                        }
                    val slots = tiles.slots.map(ids::get)
                    database {
                          val id =
                              store.create(
                                  owner,
                                  tiles.columns,
                                  tiles.rows,
                                  ids,
                                  tiles.storedTiles,
                                  tiles.delays,
                                  tiles.firstSlots,
                                  slots,
                                  tiles.staticBlobs,
                                  url,
                                  fetched.url,
                              )
                          id to store.storedBytes(id)
                        }
                        .whenComplete { saved, saveFailure ->
                          main {
                            if (saveFailure != null) failCreate(player, url, saveFailure)
                            else {
                              val (id, storedBytes) = saved
                              ids.forEach(mapIds::set)
                              if (tiles.delays.isNotEmpty())
                                  animations.add(
                                      Animation(
                                          id,
                                          tiles.columns,
                                          tiles.rows,
                                          ids,
                                          slots,
                                          tiles.delays,
                                      )
                                  )
                              database { store.poster(id) }
                                  .whenComplete { poster, readFailure ->
                                    main {
                                      active.remove(player.uniqueId)
                                      permits.release()
                                      if (readFailure != null || poster == null)
                                          message(player, "保存後の索引を読めません")
                                      else {
                                        deliver(player, splatter(poster))
                                        org.bukkit.Bukkit.getPluginManager()
                                            .callEvent(
                                                icu.oyasai.frames.api.event
                                                    .OyasaiFramesTelemetryEvent(
                                                        domain = "frames",
                                                        action = "picture_upload",
                                                        actorUuid = player.uniqueId,
                                                        actorName = player.name,
                                                        location = player.location,
                                                        entityKey = id.toString(),
                                                        numVal = ids.size.toDouble(),
                                                        payload =
                                                            mapOf(
                                                                "columns" to tiles.columns,
                                                                "rows" to tiles.rows,
                                                                "frames" to tiles.frames,
                                                            ),
                                                    )
                                            )
                                        message(
                                            player,
                                            "画像を作成しました (${tiles.columns}×${tiles.rows}、${tiles.frames} コマ、地図 ${ids.size} 枚)",
                                        )
                                        if (tiles.delays.isNotEmpty())
                                            logger.info(
                                                "Animated image created image=$id frames=${tiles.frames} maps=${ids.size} slots=${slots.size} storedBytes=$storedBytes"
                                            )
                                      }
                                    }
                                  }
                            }
                          }
                        }
                  }
                }
          }
        }
  }

  private fun failCreate(player: Player, url: String, failure: Throwable) {
    active.remove(player.uniqueId)
    permits.release()
    val host = runCatching { URI(url).host }.getOrNull() ?: "unknown"
    val raw = error(failure).replace(Regex("https?://\\S+", RegexOption.IGNORE_CASE), "[URL]")
    val reason =
        if (raw.any { it in 'ぁ'..'ん' || it in '一'..'龯' }) raw.replace(url, "[URL]")
        else "通信または保存に失敗しました"
    logger.warning("Image request player=${player.name} host=$host reason=$reason")
    message(player, "画像を作成できません: $reason")
  }

  private fun show(player: Player, state: Gui) {
    player.openInventory(state.inventory)
    gui[player.uniqueId] = state
  }

  private fun ownerName(id: UUID): String = Bukkit.getOfflinePlayer(id).name ?: id.toString()

  private fun openList(player: Player, page: Int, owner: UUID?, admin: Boolean, all: Boolean) {
    database { store.listings(owner, page * 45, admin) }
        .whenComplete { entries, failure ->
          main {
            if (!player.isOnline) return@main
            if (failure != null) {
              message(player, "一覧を読めません: ${error(failure)}")
              return@main
            }
            val inv =
                server.createInventory(
                    null,
                    54,
                    Component.text(
                        "${if (all) "全員" else if (admin) "指定プレイヤー" else "自分"}の画像 ${page+1}"
                    ),
                )
            entries.forEachIndexed { i, entry ->
              val icon = entry.firstMap?.let(::item) ?: icon(Material.PAPER, "地図なし")
              val meta = icon.itemMeta
              meta.displayName(Component.text(entry.name ?: "画像 #${entry.id}"))
              meta.lore(
                  buildList {
                    add(Component.text("${entry.columns}×${entry.rows}"))
                    if (admin) add(Component.text("作成者: ${ownerName(entry.owner)}"))
                    if (entry.hidden) add(Component.text("隠し中"))
                    add(Component.text(if (admin) "左: 受け取る / 右: 削除" else "左: 受け取る / 右: 非表示"))
                  }
              )
              icon.itemMeta = meta
              inv.setItem(i, icon)
            }
            if (page > 0) inv.setItem(45, icon(Material.ARROW, "前のページ"))
            if (entries.size == 45) inv.setItem(53, icon(Material.ARROW, "次のページ"))
            show(player, Gui(inv, page, entries, owner, admin, all))
          }
        }
  }

  private fun openConfirm(player: Player, state: Gui, id: Long) {
    val inv = server.createInventory(null, 54, Component.text("画像を一覧から隠す"))
    inv.setItem(22, icon(Material.LIME_WOOL, "非表示にする"))
    inv.setItem(31, icon(Material.RED_WOOL, "戻る"))
    show(player, state.copy(inventory = inv, confirm = id))
  }

  private fun returnFromConfirm(player: Player, state: Gui) {
    if (state.entries.isEmpty()) player.closeInventory()
    else openList(player, state.page, state.owner, state.admin, state.all)
  }

  private fun openDeleteConfirm(player: Player, id: Long, back: Gui?) {
    val previous = player.openInventory.topInventory
    database { store.details(id) }
        .whenComplete { details, failure ->
          main {
            if (
                !player.isOnline ||
                    player.openInventory.topInventory !== previous ||
                    (back != null && gui[player.uniqueId] !== back)
            )
                return@main
            if (failure != null) {
              message(player, "画像を読めません: ${error(failure)}")
              return@main
            }
            if (details == null) {
              message(player, "画像が見つかりません")
              return@main
            }
            val inv = server.createInventory(null, 54, Component.text("画像 #$id を削除"))
            val preview = details.mapIds.firstOrNull()?.let(::item) ?: icon(Material.PAPER, "地図なし")
            val meta = preview.itemMeta
            meta.displayName(Component.text("画像 #$id"))
            meta.lore(
                listOf(
                    Component.text("作成者: ${ownerName(details.owner)}"),
                    Component.text("${details.columns}×${details.rows} / ${details.mapIds.size}枚"),
                )
            )
            preview.itemMeta = meta
            inv.setItem(13, preview)
            inv.setItem(22, icon(Material.LIME_WOOL, "削除する"))
            inv.setItem(31, icon(Material.RED_WOOL, "やめる"))
            show(
                player,
                (back ?: Gui(inv, 0, emptyList(), admin = true)).copy(
                    inventory = inv,
                    confirm = id,
                    deleteStage = 1,
                ),
            )
          }
        }
  }

  private fun openDeleteStage2(player: Player, state: Gui) {
    val inv = server.createInventory(null, 54, Component.text("削除の最終確認"))
    inv.setItem(40, icon(Material.RED_WOOL, "本当に削除（取り消せません。額縁に飾った絵も消えます）"))
    inv.setItem(31, icon(Material.LIME_WOOL, "やめる"))
    show(player, state.copy(inventory = inv, deleteStage = 2))
  }

  private fun deleteImage(player: Player, state: Gui) {
    val id = state.confirm ?: return
    gui.remove(player.uniqueId)
    player.closeInventory()
    database {
          val deleted = store.delete(id)
          val frameIds =
              deleted?.let { store.framesForMaps(it.mapIds).map(FrameRecord::uuid) } ?: emptyList()
          if (frameIds.isNotEmpty()) store.deleteFrames(frameIds)
          deleted
        }
        .whenComplete { result, failure ->
          main {
            if (failure != null) {
              message(player, "削除できません: ${error(failure)}")
              return@main
            }
            val deleted = result
            if (deleted == null) {
              message(player, "画像は既にありません")
              return@main
            }
            deleted.mapIds.forEach(mapIds::clear)
            val deletedIds = deleted.mapIds.toSet()
            frameRecords.entries.removeIf { it.value.mapId in deletedIds }
            server.worlds.forEach { world ->
              world.loadedChunks.forEach { chunk ->
                chunk.entities.filterIsInstance<ItemFrame>().forEach { frame ->
                  if (managed(frame) && mapId(frame.item) in deletedIds) {
                    untrack(frame.uniqueId)
                    clearDeleted(frame)
                    frameRecords.remove(frame.uniqueId)
                  }
                }
              }
            }
            blank(deleted.mapIds)
            animations.remove(id)
            animatedFrames.remove(id)
            shownFrames.remove(id)
            pushQueues.forEach { (viewer, queue) ->
              val remaining = queue.count { it.first == id }
              queue.removeIf { entry -> entry.first == id }
              viewerBudgets[viewer]?.releaseQueued(remaining)
            }
            sentImages.values.forEach { it.remove(id) }
            logger.info(
                "Image deleted by=${player.uniqueId} image=$id owner=${deleted.owner} size=${deleted.columns}x${deleted.rows} maps=${deleted.mapIds.size}"
            )
            message(player, "画像 #$id を削除しました")
          }
        }
  }

  private fun tileName(index: Int, columns: Int, rows: Int): String =
      if (columns * rows == 1) "1枚物" else "左上から ${index / columns + 1}行${index % columns + 1}列目"

  private fun showInfo(player: Player) {
    val frame = player.getTargetEntity(5) as? ItemFrame
    val frameMap = frame?.item?.let(::mapId)
    val handMap = mapId(player.inventory.itemInMainHand)
    val id =
        when {
          frameMap != null -> frameMap
          handMap != null -> handMap
          else -> {
            message(player, "ImageOnMap の地図ではありません")
            return
          }
        }
    val frameUuid = if (frameMap != null) frame.uniqueId else null
    if (frame != null && managed(frame) && frameMap != null) remember(frame, id, legacy(frame))
    database {
          Triple(
              store.detailsByMap(id),
              store.png(id) != null,
              frameUuid?.let(store::frame),
          )
        }
        .whenComplete { result, failure ->
          main {
            if (failure != null) {
              message(player, "索引を読めません: ${error(failure)}")
              return@main
            }
            val found = result.first
            val placement =
                result.third?.let { row ->
                  " / 持ち主: ${frame?.let(::lockOwner)?.let(::ownerName) ?: "ロックなし"} / 記録した日時: ${DATE.format(Instant.ofEpochMilli(row.placedAt))} / ${when { row.legacy -> "旧版から置き換え"
 row.detected -> "自動で記録（コピーなど）"
 else -> "/tomap で設置" }}"
                } ?: ""
            if (found == null) {
              message(
                  player,
                  (if (result.second) "索引なし（map ID $id）" else "ImageOnMap の地図ではありません") + placement,
              )
              return@main
            }
            val (details, index) = found
            val date = details.createdAt?.let { DATE.format(Instant.ofEpochMilli(it)) } ?: "不明（移行前）"
            message(
                player,
                "画像ID: ${details.id}（地図ID #$id、${tileName(index, details.columns, details.rows)}） / 作成者: ${ownerName(details.owner)} / ${details.columns}×${details.rows}・地図 ${details.mapIds.size} 枚 / 作成日時: $date / ${if (details.hidden) "隠し中" else "表示中"}$placement",
            )
            // 取得元の URL は op だけ
            if (player.hasPermission("imageonmap.listother")) message(player, imageUrls(details))
          }
        }
  }

  // Material.isInteractable / BlockType.isInteractable ともに Paper 26.3 で非推奨・代替 API なし
  @Suppress("DEPRECATION") private fun Material.isInteractableBlock(): Boolean = isInteractable

  private companion object {
    val DATE: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.of("Asia/Tokyo"))
  }

  private fun imageUrls(details: ImageDetails): String =
      if (details.sourceUrl == null && details.fetchedUrl == null) "URL の記録なし（記録前に作成）"
      else "入力URL: ${details.sourceUrl ?: "不明"} / 取得URL: ${details.fetchedUrl ?: "不明"}"

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun place(e: PlayerInteractEvent) {
    if (e.action != Action.RIGHT_CLICK_BLOCK || e.hand != EquipmentSlot.HAND) return
    val player = e.player
    val id = mapId(player.inventory.itemInMainHand) ?: return
    if (!mapIds[id]) return
    // チェストやドアはスニークしていなければ普通に開けさせる（vanilla と同じ）
    if (e.clickedBlock?.type?.isInteractableBlock() == true && !player.isSneaking) return
    e.isCancelled = true
    if (!player.hasPermission("imageonmap.placesplattermap")) {
      message(player, "権限がありません")
      return
    }
    val clicked = e.clickedBlock ?: return
    val face = e.blockFace
    val up = player.facing
    val glow = player.persistentDataContainer.get(glowKey, PersistentDataType.BYTE) == 1.toByte()
    database { store.mapIndex(id)?.first ?: Poster(0, null, 1, 1, listOf(id)) }
        .whenComplete { poster, failure ->
          main {
            if (failure != null || poster == null) {
              message(player, "画像の索引を読めません")
              return@main
            }
            if (!player.isOnline || mapId(player.inventory.itemInMainHand) != id || !mapIds[id])
                return@main
            val cells =
                PosterFrames.cells(
                    clicked.getRelative(face).location,
                    face,
                    up,
                    poster.columns,
                    poster.rows,
                )
            val reason = cells.firstNotNullOfOrNull { cell ->
              val back = cell.block.getRelative(face.oppositeFace)
              when {
                !back.type.isSolid -> "後ろのブロックが固体ではありません"
                !cell.block.isPassable -> "手前にブロックがあります"
                PosterFrames.occupying(cell, face) != null -> "額縁か絵画があります"
                else -> null
              }
            }
            if (reason != null) {
              message(player, "ここには貼れません（$reason）")
              return@main
            }
            if (cells.any { !canBuild(player, it) }) {
              message(player, "ここは建築できません")
              return@main
            }
            val spawned = mutableListOf<ItemFrame>()
            val records = mutableListOf<FrameRecord>()
            for ((i, cell) in cells.withIndex()) {
              val map =
                  poster.ids[
                          PosterFrames.mapIndex(
                              poster.columns,
                              poster.rows,
                              i % poster.columns,
                              i / poster.columns,
                          )]
              val frame =
                  try {
                    spawnFrame(
                        cell.clone().add(0.5, 0.5, 0.5),
                        glow,
                        face,
                        PosterFrames.rotation(face, up),
                        item(map),
                        false,
                        false,
                    )
                  } catch (failure: Exception) {
                    spawned.forEach(::rollbackFrame)
                    message(player, "ここには貼れません（額縁を出せませんでした）")
                    logger.warning("Frame spawn: ${error(failure)}")
                    return@main
                  }
              locker()?.db?.lockFrame(frame, player.uniqueId)
              spawned.add(frame)
              track(frame, map)
              records.add(record(frame, map, false))
            }
            records.forEach { frameRecords[it.uuid] = it }
            database { store.saveFrames(records) }
                .whenComplete { _, saveFailure ->
                  main {
                    if (saveFailure != null) {
                      spawned.forEach(::rollbackFrame)
                      message(player, "額縁を記録できません: ${error(saveFailure)}")
                    }
                  }
                }
          }
        }
  }

  private fun rollbackFrame(frame: ItemFrame) {
    locker()?.db?.unlockFrame(frame.uniqueId)
    forget(frame.uniqueId)
    discard(frame)
  }

  @Suppress("UNCHECKED_CAST")
  private fun spawnFrame(
      at: Location,
      glow: Boolean,
      face: BlockFace,
      rotation: Rotation,
      item: ItemStack,
      visible: Boolean,
      legacy: Boolean,
  ): ItemFrame =
      at.world.spawn(
          at,
          (if (glow) GlowItemFrame::class.java else ItemFrame::class.java) as Class<ItemFrame>,
      ) { f ->
        f.setFacingDirection(face, true)
        f.isVisible = visible
        mark(f, legacy)
        f.setItem(item, false)
        f.rotation = rotation
      }

  private fun toggleGlow(player: Player) =
      posterFrames(player, "切り替える") { hit, targets ->
        val glow = hit !is GlowItemFrame
        val records = mutableListOf<FrameRecord>()
        var failed = 0
        for (frame in targets) {
          if ((frame is GlowItemFrame) == glow) continue
          val id = mapId(frame.item) ?: continue
          val old = frameRecords[frame.uniqueId]
          val owner = lockOwner(frame)
          val legacy = legacy(frame)
          val at = frame.location.block.location.add(0.5, 0.5, 0.5)
          val face = frame.facing
          val rotation = frame.rotation
          val item = frame.item.clone()
          val visible = frame.isVisible
          locker()?.db?.unlockFrame(frame.uniqueId)
          discard(frame)
          forget(frame.uniqueId)
          // 出せなければ元の種類で出し直す（額縁を失わないため）
          val spawned =
              runCatching { spawnFrame(at, glow, face, rotation, item, visible, legacy) }
                  .recoverCatching {
                    failed++
                    spawnFrame(at, !glow, face, rotation, item, visible, legacy)
                  }
                  .onFailure { logger.severe("Glow frame respawn at $at: ${error(it)}") }
                  .getOrNull() ?: continue
          owner?.let { locker()?.db?.lockFrame(spawned, it) }
          track(spawned, id)
          val record =
              record(spawned, id, legacy).let { r ->
                old?.let { r.copy(placedAt = it.placedAt, detected = it.detected) } ?: r
              }
          frameRecords[spawned.uniqueId] = record
          records.add(record)
        }
        database { store.saveFrames(records) }
            .whenComplete { _, failure ->
              if (failure != null) logger.warning("Frame save: ${error(failure)}")
            }
        message(
            player,
            "額縁 ${records.size - failed} 枚を${if (glow) "輝く額縁" else "普通の額縁"}にしました" +
                if (failed > 0) "（$failed 枚は替えられませんでした）" else "",
        )
      }

  private fun removeFrames(player: Player) =
      posterFrames(player, "外す") { _, targets ->
        for (frame in targets) {
          if (frameRecords[frame.uniqueId]?.legacy == true) clearDeleted(frame)
          else {
            locker()?.db?.unlockFrame(frame.uniqueId)
            discard(frame)
          }
          forget(frame.uniqueId)
        }
        message(player, "額縁を ${targets.size} 枚外しました")
      }

  // 見ている額縁の絵の額縁を集め、ロックか建築の権限を確かめてから action を呼ぶ
  private fun posterFrames(
      player: Player,
      verb: String,
      action: (ItemFrame, List<ItemFrame>) -> Unit,
  ) {
    val hit = player.getTargetEntity(5) as? ItemFrame
    if (hit == null || !managed(hit)) {
      message(player, "管理している額縁が見つかりません")
      return
    }
    val id = mapId(hit.item) ?: return
    remember(hit, id, legacy(hit))
    database { store.mapIndex(id) }
        .whenComplete { result, failure ->
          main {
            if (failure != null) {
              message(player, "額縁の記録を読めません: ${error(failure)}")
              return@main
            }
            if (!hit.isValid || !managed(hit) || mapId(hit.item) != id) return@main
            val targets =
                if (result == null) listOf(hit)
                else
                    PosterFrames.matches(
                        hit,
                        result.first,
                        result.second,
                        ::managed,
                        animations::base,
                    )
            // 旧版のポスターには一部のタイルが欠けたものがある（本番で約180件）ので、見つかった分だけ外す
            if (targets.isEmpty()) {
              message(player, "額縁の記録が見つかりません")
              return@main
            }
            targets.forEach { frame ->
              mapId(frame.item)?.let { remember(frame, it, legacy(frame)) }
            }
            if (
                !player.isOp &&
                    targets.any { frame ->
                      val owner = lockOwner(frame)
                      if (owner != null) owner != player.uniqueId
                      else !canBuild(player, frame.location)
                    }
            ) {
              message(player, "${verb}権限がありません")
              return@main
            }
            action(hit, targets)
          }
        }
  }

  private fun where(sender: CommandSender, imageId: Long) {
    database {
          val details = store.details(imageId)
          details to store.framesForMaps(details?.mapIds ?: emptyList())
        }
        .whenComplete { result, failure ->
          main {
            if (failure != null || result == null) {
              message(sender, "場所を読めません: ${error(failure ?: IllegalStateException())}")
              return@main
            }
            if (result.first == null) {
              message(sender, "画像が見つかりません")
              return@main
            }
            message(sender, "画像 #$imageId: ${result.second.size} 枚")
            message(sender, imageUrls(result.first!!))
            result.second.take(20).forEach { row ->
              val world = server.getWorld(row.world)
              val status =
                  when {
                    world == null -> " [ワールドなし]"
                    !world.isChunkLoaded(row.x shr 4, row.z shr 4) -> " [未読み込み]"
                    world.getChunkAt(row.x shr 4, row.z shr 4).entities.none {
                      it.uniqueId == row.uuid
                    } -> " [見つからない]"
                    else -> ""
                  }
              message(sender, "${world?.name ?: row.world} ${row.x},${row.y},${row.z}$status")
            }
          }
        }
  }
}
