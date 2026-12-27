package icu.oyasai.games.tntrun

import kotlin.test.Test
import kotlin.test.assertEquals
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority

class TntrunModuleAnnotationTest {
  @Test
  fun `global config keys match supported key boundaries`() {
    val supported =
        listOf(
            "onjoin.fillhunger",
            "onjoin.fillhealth",
            "sounds.arenastart.enabled",
            "sounds.itemselect.sound",
            "sounds.blockbreak.pitch",
            "items.vote.use",
            "items.info.slot",
            "items.shop.material",
            "items.stats.name",
            "items.leave.use",
        )
    val unsupported =
        listOf(
            "onjoin.fillhunger.extra",
            "x.onjoin.fillhunger",
            "sounds.arenastart.enabled.extra",
            "sounds.arenastart.enabledx",
            "sounds.other.enabled",
            "sounds.arenastart.extra.enabled",
            "items.vote.use.extra",
            "items.vote.usex",
            "items.other.use",
            "items.vote.extra.use",
        )

    supported.forEach { assertEquals(true, globalKey(it), it) }
    unsupported.forEach { assertEquals(false, globalKey(it), it) }
  }

  @Test
  fun `all module and recovery event annotations remain fixed`() {
    val actual =
        TntrunModule::class.java.declaredMethods.mapNotNull { it.handlerSpec() } +
            TntrunModule::class
                .java
                .declaredFields
                .single { it.name == "recovery" }
                .type
                .declaredMethods
                .mapNotNull { it.handlerSpec() }

    assertEquals(34, actual.size)
    assertEquals(expectedHandlers, actual.toSet())
  }

  private fun java.lang.reflect.Method.handlerSpec(): HandlerSpec? {
    val handler = getAnnotation(EventHandler::class.java) ?: return null
    return HandlerSpec(
        name = name,
        eventType = parameterTypes.single().simpleName,
        priority = handler.priority,
        ignoreCancelled = handler.ignoreCancelled,
    )
  }

  private data class HandlerSpec(
      val name: String,
      val eventType: String,
      val priority: EventPriority,
      val ignoreCancelled: Boolean,
  )

  private companion object {
    val expectedHandlers =
        setOf(
            HandlerSpec("joined", "PlayerJoinEvent", EventPriority.NORMAL, false),
            HandlerSpec("respawn", "PlayerRespawnEvent", EventPriority.NORMAL, false),
            HandlerSpec("foreignEnabled", "PluginEnableEvent", EventPriority.NORMAL, false),
            HandlerSpec("click", "PlayerInteractEvent", EventPriority.HIGHEST, false),
            HandlerSpec("inventory", "InventoryClickEvent", EventPriority.HIGHEST, false),
            HandlerSpec(
                "interactEntity",
                "PlayerInteractEntityEvent",
                EventPriority.HIGHEST,
                false,
            ),
            HandlerSpec("damageEntity", "EntityDamageByEntityEvent", EventPriority.HIGHEST, false),
            HandlerSpec("bucket", "PlayerBucketEmptyEvent", EventPriority.HIGHEST, false),
            HandlerSpec("bucketFill", "PlayerBucketFillEvent", EventPriority.HIGHEST, false),
            HandlerSpec("grow", "BlockGrowEvent", EventPriority.NORMAL, false),
            HandlerSpec("spread", "BlockSpreadEvent", EventPriority.NORMAL, false),
            HandlerSpec("physics", "BlockPhysicsEvent", EventPriority.NORMAL, false),
            HandlerSpec("hunger", "FoodLevelChangeEvent", EventPriority.HIGHEST, false),
            HandlerSpec("drag", "InventoryDragEvent", EventPriority.NORMAL, false),
            HandlerSpec("drop", "PlayerDropItemEvent", EventPriority.NORMAL, false),
            HandlerSpec("pickup", "EntityPickupItemEvent", EventPriority.NORMAL, false),
            HandlerSpec("swap", "PlayerSwapHandItemsEvent", EventPriority.NORMAL, false),
            HandlerSpec("quit", "PlayerQuitEvent", EventPriority.NORMAL, false),
            HandlerSpec("death", "PlayerDeathEvent", EventPriority.NORMAL, false),
            HandlerSpec("damage", "EntityDamageEvent", EventPriority.HIGHEST, true),
            HandlerSpec("flight", "PlayerToggleFlightEvent", EventPriority.HIGHEST, false),
            HandlerSpec("teleportEvent", "PlayerTeleportEvent", EventPriority.HIGHEST, false),
            HandlerSpec("command", "PlayerCommandPreprocessEvent", EventPriority.HIGHEST, false),
            HandlerSpec("breakBlock", "BlockBreakEvent", EventPriority.HIGHEST, false),
            HandlerSpec("placeBlock", "BlockPlaceEvent", EventPriority.HIGHEST, false),
            HandlerSpec("entityBlock", "EntityChangeBlockEvent", EventPriority.HIGHEST, false),
            HandlerSpec("explode", "EntityExplodeEvent", EventPriority.NORMAL, false),
            HandlerSpec("blockExplode", "BlockExplodeEvent", EventPriority.NORMAL, false),
            HandlerSpec("flow", "BlockFromToEvent", EventPriority.NORMAL, false),
            HandlerSpec("burn", "BlockBurnEvent", EventPriority.NORMAL, false),
            HandlerSpec("fade", "BlockFadeEvent", EventPriority.NORMAL, false),
            HandlerSpec("form", "BlockFormEvent", EventPriority.NORMAL, false),
            HandlerSpec("piston", "BlockPistonExtendEvent", EventPriority.NORMAL, false),
            HandlerSpec("pistonBack", "BlockPistonRetractEvent", EventPriority.NORMAL, false),
        )
  }
}
