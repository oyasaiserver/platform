package io.oyasai.particles.security

import io.oyasai.particles.gui.AreaEditorHolder
import io.oyasai.particles.gui.AreaGuiManager
import io.oyasai.particles.integration.WorldGuardHook
import io.oyasai.particles.item.ParticleItemFactory
import io.oyasai.particles.model.AreaShape
import io.oyasai.particles.model.ParticleEffectConfig
import io.oyasai.particles.selection.AreaLimitValidator
import io.oyasai.particles.selection.AreaLimitsConfig
import io.oyasai.particles.selection.SelectionManager
import io.oyasai.particles.selection.ValidationResult
import io.oyasai.particles.service.AreaService
import io.oyasai.particles.storage.YamlAreaRepository
import java.nio.file.Path
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.plugin.PluginManager
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito

class ParticlePermissionsAndValidatorTest {

  @TempDir lateinit var tempDir: Path

  @Test
  fun `permissions allow group jokyu and honor explicit deny and admin`() {
    val regular = Mockito.mock(Player::class.java)
    Mockito.`when`(regular.hasPermission(ParticlePermissions.USE)).thenReturn(true)
    assertTrue(ParticlePermissions.canToggleVisual(regular))
    assertFalse(ParticlePermissions.canUseEditor(regular))
    assertFalse(ParticlePermissions.canCreateArea(regular))

    val jokyu = Mockito.mock(Player::class.java)
    Mockito.`when`(jokyu.hasPermission(ParticlePermissions.JOKYU_GROUP)).thenReturn(true)
    assertTrue(ParticlePermissions.canUseEditor(jokyu))
    assertTrue(ParticlePermissions.canCreateArea(jokyu))
    assertFalse(ParticlePermissions.isAdmin(jokyu))

    val deniedJokyu = Mockito.mock(Player::class.java)
    Mockito.`when`(deniedJokyu.hasPermission(ParticlePermissions.JOKYU_GROUP)).thenReturn(true)
    Mockito.`when`(deniedJokyu.isPermissionSet(ParticlePermissions.CREATE)).thenReturn(true)
    Mockito.`when`(deniedJokyu.hasPermission(ParticlePermissions.CREATE)).thenReturn(false)
    Mockito.`when`(deniedJokyu.isPermissionSet(ParticlePermissions.WAND)).thenReturn(true)
    Mockito.`when`(deniedJokyu.hasPermission(ParticlePermissions.WAND)).thenReturn(false)
    assertFalse(ParticlePermissions.canCreateArea(deniedJokyu))
    assertFalse(ParticlePermissions.canUseEditor(deniedJokyu))

    val admin = Mockito.mock(Player::class.java)
    Mockito.`when`(admin.hasPermission(ParticlePermissions.ADMIN)).thenReturn(true)
    assertTrue(ParticlePermissions.isAdmin(admin))
    assertTrue(ParticlePermissions.canUseEditor(admin))
    assertTrue(ParticlePermissions.canCreateArea(admin))
    assertTrue(ParticlePermissions.canGive(admin))
    assertTrue(ParticlePermissions.canViewHistory(admin))
    assertTrue(ParticlePermissions.canRollback(admin))
  }

  @Test
  fun `validator blocks overlapping other player area unless admin`() {
    val ownerA = UUID.randomUUID()
    val ownerB = UUID.randomUUID()
    val service = AreaService(YamlAreaRepository(tempDir.toFile()))
    service.load()
    service.createArea(
        id = "area_a",
        name = "a",
        worldName = "lifeworld",
        ownerUuid = ownerA,
        ownerName = "PlayerA",
        shape = AreaShape.Box.of(0, 64, 0, 10, 70, 10),
        effect = ParticleEffectConfig(),
        createdFromItem = false,
    )
    val areaB =
        service.createArea(
            id = "area_b",
            name = "b",
            worldName = "lifeworld",
            ownerUuid = ownerB,
            ownerName = "PlayerB",
            shape = AreaShape.Box.of(30, 64, 30, 40, 70, 40),
            effect = ParticleEffectConfig(),
            createdFromItem = false,
        )

    val wgHook = createNoWorldGuardHook()
    val world = Mockito.mock(World::class.java)
    Mockito.`when`(world.name).thenReturn("lifeworld")

    val limits = AreaLimitsConfig(10, 64, 65536L, 32.0, 64)
    val validator = AreaLimitValidator(limits, service, wgHook)

    val playerB = Mockito.mock(Player::class.java)
    Mockito.`when`(playerB.uniqueId).thenReturn(ownerB)
    Mockito.`when`(playerB.hasPermission(ParticlePermissions.JOKYU_GROUP)).thenReturn(true)

    val overlapResult =
        validator.validateNewArea(playerB, world, AreaShape.Box.of(8, 64, 8, 15, 70, 15))
    assertTrue(overlapResult is ValidationResult.Error)

    val updateOverlapResult =
        validator.validateShapeAndProtection(
            playerB,
            world,
            AreaShape.Box.of(5, 64, 5, 35, 70, 35),
            excludeAreaId = areaB.id,
        )
    assertTrue(updateOverlapResult is ValidationResult.Error)

    val selfUpdateResult =
        validator.validateShapeAndProtection(
            playerB,
            world,
            AreaShape.Box.of(25, 64, 25, 42, 70, 42),
            excludeAreaId = areaB.id,
        )
    assertEquals(ValidationResult.Ok, selfUpdateResult)

    val admin = Mockito.mock(Player::class.java)
    Mockito.`when`(admin.uniqueId).thenReturn(ownerB)
    Mockito.`when`(admin.hasPermission(ParticlePermissions.ADMIN)).thenReturn(true)
    assertEquals(
        ValidationResult.Ok,
        validator.validateNewArea(admin, world, AreaShape.Box.of(8, 64, 8, 15, 70, 15)),
    )
  }

  @Test
  fun `gui blocks reclaim on command-created areas and rejects non-owners`() {
    val ownerA = UUID.randomUUID()
    val ownerB = UUID.randomUUID()
    val service = AreaService(YamlAreaRepository(tempDir.toFile()))
    service.load()
    val cmdArea =
        service.createArea(
            id = "area_cmd",
            name = "cmd",
            worldName = "lifeworld",
            ownerUuid = ownerA,
            ownerName = "PlayerA",
            shape = AreaShape.Box.of(0, 64, 0, 5, 70, 5),
            effect = ParticleEffectConfig(),
            createdFromItem = false,
        )

    val itemFactory = Mockito.mock(ParticleItemFactory::class.java)
    val selectionManager = SelectionManager()
    val wgHook = createNoWorldGuardHook()
    val validator = AreaLimitValidator(AreaLimitsConfig(10, 64, 65536L, 32.0, 64), service, wgHook)
    val guiManager = AreaGuiManager(service, itemFactory, selectionManager, validator)

    val playerA = Mockito.mock(Player::class.java)
    Mockito.`when`(playerA.uniqueId).thenReturn(ownerA)
    Mockito.`when`(playerA.name).thenReturn("PlayerA")
    Mockito.`when`(playerA.hasPermission(ParticlePermissions.JOKYU_GROUP)).thenReturn(true)

    val inv = Mockito.mock(Inventory::class.java)
    val holder = AreaEditorHolder(areaId = cmdArea.id).apply { confirmReclaim = true }
    guiManager.handleEditorClick(playerA, holder, inv, AreaGuiManager.SLOT_RECLAIM, false)
    assertNotNull(service.findById(cmdArea.id))
    Mockito.verifyNoInteractions(itemFactory)
    Mockito.verify(playerA, Mockito.never()).inventory

    val playerB = Mockito.mock(Player::class.java)
    Mockito.`when`(playerB.uniqueId).thenReturn(ownerB)
    Mockito.`when`(playerB.name).thenReturn("PlayerB")
    Mockito.`when`(playerB.hasPermission(ParticlePermissions.JOKYU_GROUP)).thenReturn(true)

    val otherHolder = AreaEditorHolder(areaId = cmdArea.id).apply { confirmDelete = true }
    guiManager.handleEditorClick(playerB, otherHolder, inv, AreaGuiManager.SLOT_DELETE, false)
    assertNotNull(service.findById(cmdArea.id))
    Mockito.verify(playerB).closeInventory()
  }

  private fun createMockPlugin(): JavaPlugin {
    val pluginManager = Mockito.mock(PluginManager::class.java)
    val server = Mockito.mock(Server::class.java)
    Mockito.`when`(server.pluginManager).thenReturn(pluginManager)
    val plugin = Mockito.mock(JavaPlugin::class.java)
    Mockito.`when`(plugin.server).thenReturn(server)
    Mockito.`when`(plugin.name).thenReturn("OyasaiParticles")
    return plugin
  }

  private fun createNoWorldGuardHook(): WorldGuardHook = WorldGuardHook(createMockPlugin())
}
