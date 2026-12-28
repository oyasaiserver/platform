package icu.oyasai.games.pvp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockBurnEvent
import org.bukkit.event.block.BlockFadeEvent
import org.bukkit.event.block.BlockFromToEvent
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.event.block.BlockIgniteEvent
import org.bukkit.event.block.BlockPistonExtendEvent
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.block.BlockSpreadEvent
import org.bukkit.event.block.LeavesDecayEvent
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.EntitySpawnEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.hanging.HangingBreakEvent
import org.bukkit.event.hanging.HangingPlaceEvent
import org.bukkit.event.inventory.CraftItemEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerPickupArrowEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerTeleportEvent

class PvpModuleAnnotationTest {
  private data class ExpectedHandler(
      val event: Class<out Event>,
      val priority: EventPriority = EventPriority.NORMAL,
      val ignoreCancelled: Boolean = false,
  )

  @Test
  fun `module event registration contract retains event types priorities and cancellation policy`() {
    val expected =
        mapOf(
            "onQuit" to ExpectedHandler(PlayerQuitEvent::class.java),
            "onDamage" to
                ExpectedHandler(EntityDamageEvent::class.java, EventPriority.HIGHEST, true),
            "onProjectile" to
                ExpectedHandler(ProjectileHitEvent::class.java, ignoreCancelled = true),
            "onActualDeath" to ExpectedHandler(PlayerDeathEvent::class.java, EventPriority.HIGHEST),
            "onRespawn" to ExpectedHandler(PlayerRespawnEvent::class.java),
            "onMove" to ExpectedHandler(PlayerMoveEvent::class.java, ignoreCancelled = true),
            "onInteract" to ExpectedHandler(PlayerInteractEvent::class.java, EventPriority.HIGHEST),
            "onBreak" to ExpectedHandler(BlockBreakEvent::class.java, EventPriority.HIGHEST, true),
            "onPlace" to ExpectedHandler(BlockPlaceEvent::class.java, EventPriority.HIGHEST, true),
            "onExplosion" to
                ExpectedHandler(EntityExplodeEvent::class.java, EventPriority.HIGHEST, true),
            "onBlockExplosion" to
                ExpectedHandler(
                    org.bukkit.event.block.BlockExplodeEvent::class.java,
                    EventPriority.HIGHEST,
                    true,
                ),
            "onDrop" to ExpectedHandler(PlayerDropItemEvent::class.java, ignoreCancelled = true),
            "onPickup" to
                ExpectedHandler(EntityPickupItemEvent::class.java, ignoreCancelled = true),
            "onPickupArrow" to
                ExpectedHandler(PlayerPickupArrowEvent::class.java, ignoreCancelled = true),
            "onClick" to ExpectedHandler(InventoryClickEvent::class.java, ignoreCancelled = true),
            "onDrag" to ExpectedHandler(InventoryDragEvent::class.java, ignoreCancelled = true),
            "onCommand" to
                ExpectedHandler(PlayerCommandPreprocessEvent::class.java, ignoreCancelled = true),
            "onFood" to ExpectedHandler(FoodLevelChangeEvent::class.java, ignoreCancelled = true),
            "onIgnite" to ExpectedHandler(BlockIgniteEvent::class.java, ignoreCancelled = true),
            "onBurn" to ExpectedHandler(BlockBurnEvent::class.java, ignoreCancelled = true),
            "onSpread" to ExpectedHandler(BlockSpreadEvent::class.java, ignoreCancelled = true),
            "onGrow" to ExpectedHandler(BlockGrowEvent::class.java, ignoreCancelled = true),
            "onEntitySpawn" to
                ExpectedHandler(EntitySpawnEvent::class.java, ignoreCancelled = true),
            "onCraft" to ExpectedHandler(CraftItemEvent::class.java, ignoreCancelled = true),
            "onHanging" to ExpectedHandler(HangingBreakEvent::class.java, ignoreCancelled = true),
            "onHangingPlace" to
                ExpectedHandler(HangingPlaceEvent::class.java, ignoreCancelled = true),
            "onFlow" to ExpectedHandler(BlockFromToEvent::class.java, ignoreCancelled = true),
            "onDecay" to
                ExpectedHandler(
                    LeavesDecayEvent::class.java,
                    ignoreCancelled = true,
                ),
            "onFade" to ExpectedHandler(BlockFadeEvent::class.java, ignoreCancelled = true),
            "onSpawn" to ExpectedHandler(CreatureSpawnEvent::class.java, ignoreCancelled = true),
            "onPiston" to
                ExpectedHandler(BlockPistonExtendEvent::class.java, ignoreCancelled = true),
            "onPistonRetract" to
                ExpectedHandler(BlockPistonRetractEvent::class.java, ignoreCancelled = true),
            "onTeleport" to
                ExpectedHandler(PlayerTeleportEvent::class.java, ignoreCancelled = true),
        )
    val methods =
        PvpModule::class.java.declaredMethods.filter {
          it.isAnnotationPresent(EventHandler::class.java)
        }

    assertEquals(33, methods.size)
    assertEquals(expected.keys, methods.map { it.name }.toSet())
    for (method in methods) {
      val handler = assertNotNull(method.getAnnotation(EventHandler::class.java), method.name)
      val contract = expected.getValue(method.name)
      assertEquals(contract.event, method.parameterTypes.single(), method.name)
      assertEquals(contract.priority, handler.priority, method.name)
      assertEquals(contract.ignoreCancelled, handler.ignoreCancelled, method.name)
    }
  }
}
