package icu.oyasai.games.weapons

import icu.oyasai.games.FakeEntity
import icu.oyasai.games.FakeItemStack
import icu.oyasai.games.FakePlayer
import icu.oyasai.games.FakeServer
import icu.oyasai.games.fake
import java.io.File
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.*
import net.kyori.adventure.text.Component
import org.bukkit.Chunk
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.sign.Side
import org.bukkit.block.sign.SignSide
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.damage.DamageSource
import org.bukkit.entity.*
import org.bukkit.event.Event
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockDispenseEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.block.SignChangeEvent
import org.bukkit.event.entity.*
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.vehicle.VehicleDamageEvent
import org.bukkit.event.world.EntitiesLoadEvent
import org.bukkit.event.world.EntitiesUnloadEvent
import org.bukkit.event.world.WorldLoadEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.Isolated

@Isolated
class WeaponDevicesFlowTest {
  @TempDir lateinit var folder: File

  private val remote =
      weapon(
          "Remote",
          Material.LEVER,
          "Explosive_Devices.Enable" to true,
          "Explosive_Devices.Device_Type" to "remote",
          "Explosive_Devices.Device_Info" to "2-1B-Example",
          "Explosive_Devices.Sounds_Deploy" to "CLICK-1-1-0",
          "Explosive_Devices.Sounds_Trigger" to "FIZZ-1-1-0",
          "Explosive_Devices.Message_Disarm" to "&adisarmed",
          "Explosive_Devices.Message_Trigger_Placer" to "&c<victim> hit <shooter>",
          "Explosive_Devices.Message_Trigger_Victim" to "&cowned by <shooter>",
          "Explosions.Enable" to true,
          "Explosions.Explosion_Delay" to 3,
      )
  private val bomb =
      weapon(
          "Bomb",
          Material.FLINT,
          "Explosive_Devices.Enable" to true,
          "Explosive_Devices.Device_Type" to "itembomb",
          "Explosive_Devices.Device_Info" to "2,12,159,159~14",
          "Explosions.Enable" to true,
          "Explosions.Explosion_Delay" to 4,
      )
  private val mine =
      weapon(
          "Mine",
          Material.TNT,
          "Explosive_Devices.Enable" to true,
          "Explosive_Devices.Device_Type" to "landmine",
          "Explosive_Devices.Device_Info" to "46,MINECART",
          "Explosions.Enable" to true,
          "Extras.One_Time_Use" to true,
      )

  private fun trapWeapon(flags: String) =
      weapon(
          "Trap",
          Material.APPLE,
          "Explosive_Devices.Enable" to true,
          "Explosive_Devices.Device_Type" to "trap",
          "Explosive_Devices.Device_Info" to flags,
          "Explosions.Enable" to true,
      )

  private val shield =
      weapon(
          "Shield",
          Material.IRON_SWORD,
          "Riot_Shield.Enable" to true,
          "Riot_Shield.Durability_Loss_Per_Hit" to 40,
          "Riot_Shield.Sounds_Blocked" to "ANVIL_LAND-1-1-0",
          "Riot_Shield.Sounds_Break" to "ITEM_BREAK-1-1-0",
      )
  private val sold =
      weapon(
          "Sold",
          Material.BOOK,
          "SignShops.Enable" to true,
          "SignShops.Sign_Gun_ID" to 17,
          "SignShops.Price" to "264-3",
      )

  private fun run(vararg weapons: WeaponDefinition, test: Scene.() -> Unit) {
    FakeServer(folder).use {
      val fixture = WeaponFixture(this, *weapons)
      Scene(this, fixture, fixture.devices(), player("Alice"), player("Bob", x = 40.0)).test()
    }
  }

  private class Scene(
      val server: FakeServer,
      val fixture: WeaponFixture,
      var devices: WeaponDevices,
      val alice: FakePlayer,
      val bob: FakePlayer,
  ) {
    val explosions
      get() = server.spawned<TNTPrimed>().size

    fun use(who: FakePlayer, action: Action, item: ItemStack) =
        fixture.click(who, action, item).also(devices::interact)

    fun useOn(who: FakePlayer, item: ItemStack, block: Block) =
        PlayerInteractEvent(
                who.player,
                Action.RIGHT_CLICK_BLOCK,
                item,
                block,
                BlockFace.UP,
                EquipmentSlot.HAND,
            )
            .also { who.inventory.slots[0] = item }
            .also(devices::interact)

    fun place(who: FakePlayer, w: WeaponDefinition, x: Int): BlockPlaceEvent {
      val block = server.block(x, 64, 0).apply { type = w.material }
      val event =
          BlockPlaceEvent(
              block.cast(),
              block.tile.cast(),
              server.block(x, 63, 0).cast(),
              fixture.item(w),
              who.player,
              true,
              EquipmentSlot.HAND,
          )
      devices.place(event)
      return event
    }
  }

  /** Clicks in the air report `isCancelled` from the start, so look at the item use instead. */
  private val PlayerInteractEvent.refused
    get() = useItemInHand() == Event.Result.DENY

  private fun <T> read(target: Any, name: String): T {
    @Suppress("UNCHECKED_CAST")
    return target.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(target) as T
  }

  private val damageSource =
      Proxy.newProxyInstance(
          DamageSource::class.java.classLoader,
          arrayOf(DamageSource::class.java),
      ) { _, _, _ ->
        null
      } as DamageSource

  @Test
  fun `device event handlers keep their events priorities and cancellation filters`() {
    assertEquals(
        """
        breakBlock BlockBreakEvent HIGHEST true
        chest InventoryOpenEvent HIGHEST true
        despawn ItemDespawnEvent NORMAL true
        dispense BlockDispenseEvent HIGHEST true
        entitiesLoaded EntitiesLoadEvent NORMAL false
        entitiesUnloaded EntitiesUnloadEvent NORMAL false
        interact PlayerInteractEvent LOWEST false
        mineDamage VehicleDamageEvent HIGHEST true
        mineDamageAccepted VehicleDamageEvent MONITOR true
        mobPlate EntityInteractEvent HIGHEST true
        pickup EntityPickupItemEvent HIGHEST true
        place BlockPlaceEvent HIGHEST true
        plate PlayerInteractEvent HIGHEST true
        quit PlayerQuitEvent NORMAL false
        shield EntityDamageByEntityEvent HIGHEST true
        sign SignChangeEvent HIGHEST true
        worldLoaded WorldLoadEvent NORMAL false
        """
            .trimIndent()
            .lines(),
        handlers(WeaponDevices::class.java),
    )
  }

  @Test
  fun `remote placement is journaled a tick later and limited including pending blocks`() =
      run(remote) {
        assertFalse(place(alice, remote, 1).isCancelled)
        assertFalse(place(alice, remote, 2).isCancelled)
        assertTrue(place(alice, remote, 3).isCancelled)
        assertFalse(place(bob, remote, 4).isCancelled)
        assertFalse(dataFile(folder).exists())
        server.tick()
        assertEquals(Material.PLAYER_HEAD, server.block(1, 64, 0).type)
        assertEquals(1, server.block(1, 64, 0).tile.called("update").size)
        assertEquals(List(2) { Material.LEVER }, alice.inventory.items.map { it.type })
        assertTrue(place(alice, remote, 5).isCancelled)
        val saved = YamlConfiguration.loadConfiguration(dataFile(folder))
        val first = saved.getConfigurationSection("devices.0")!!
        assertEquals(
            setOf("weapon", "owner", "nonce", "world", "x", "y", "z"),
            first.getKeys(false),
        )
        assertEquals("Remote", first.getString("weapon"))
        assertEquals(alice.entity.uuid.toString(), first.getString("owner"))
        assertEquals(server.worldId.toString(), first.getString("world"))
        assertEquals(1.0, first.getDouble("x"))
        assertEquals(
            setOf("0", "1", "2"),
            saved.getConfigurationSection("devices")!!.getKeys(false),
        )
        assertEquals(listOf("weapons-devices.yml"), folder.list()!!.toList())
        assertEquals(List(3) { "ui.button.click" }, fixture.sounds())
      }

  @Test
  fun `a placement vetoed after the handler releases its reservation`() =
      run(remote) {
        val vetoed = place(alice, remote, 1)
        vetoed.isCancelled = true
        server.tick()
        assertEquals(Material.LEVER, server.block(1, 64, 0).type)
        assertFalse(dataFile(folder).exists())
        assertFalse(place(alice, remote, 2).isCancelled)
        assertFalse(place(alice, remote, 3).isCancelled)
      }

  @Test
  fun `left click detonates only own remotes and clears the head after the delay`() =
      run(remote) {
        place(alice, remote, 1)
        place(bob, remote, 4)
        server.tick()
        assertTrue(use(alice, Action.LEFT_CLICK_AIR, fixture.item(remote)).refused)
        assertEquals(1, server.block(1, 64, 0).tile.called("setProfile").size)
        assertEquals("§c hit Alice", alice.messages.single())
        assertEquals(0, explosions)
        server.tick(2)
        assertEquals(Material.PLAYER_HEAD, server.block(1, 64, 0).type)
        server.tick()
        assertEquals(1, explosions)
        assertEquals(Material.AIR, server.block(1, 64, 0).type)
        assertEquals(Material.PLAYER_HEAD, server.block(4, 64, 0).type)
        val saved = YamlConfiguration.loadConfiguration(dataFile(folder))
        assertEquals(4.0, saved.getDouble("devices.0.x"))
        assertNull(saved.get("devices.1"))
      }

  @Test
  fun `saved remotes survive a restart and unloaded worlds stay in the journal`() =
      run(remote) {
        place(alice, remote, 1)
        server.tick()
        val other = UUID(3, 3)
        val saved = YamlConfiguration.loadConfiguration(dataFile(folder))
        saved.createSection(
            "devices.1",
            saved.getConfigurationSection("devices.0")!!.getValues(false) +
                ("world" to other.toString()),
        )
        saved.save(dataFile(folder))
        devices = fixture.devices()
        assertEquals(1, read<List<Any>>(devices, "remotes").size)
        assertEquals(1, read<List<Any>>(devices, "dormant").size)
        assertTrue(place(alice, remote, 2).isCancelled, "the dormant device counts")
        devices.close()
        assertEquals(
            other.toString(),
            YamlConfiguration.loadConfiguration(dataFile(folder)).getString("devices.1.world"),
        )
        val world =
            icu.oyasai.games.Fake(World::class.java).apply {
              answers["getUID"] = { other }
              answers["getName"] = { "other" }
            }
        devices.worldLoaded(WorldLoadEvent(world.cast()))
        assertEquals(2, read<List<Any>>(devices, "remotes").size)
        assertEquals(0, read<List<Any>>(devices, "dormant").size)
        read<MutableList<Any>>(devices, "remotes").removeLast()
        use(alice, Action.LEFT_CLICK_AIR, fixture.item(remote))
        server.tick(3)
        assertEquals(1, explosions)
      }

  @Test
  fun `owners disarm by breaking and strangers set the device off`() =
      run(remote) {
        place(alice, remote, 1)
        place(alice, remote, 2)
        server.tick()
        val own = BlockBreakEvent(server.block(1, 64, 0).cast(), alice.player)
        devices.breakBlock(own)
        assertFalse(own.isCancelled)
        assertFalse(own.isDropItems)
        assertTrue(alice.messages.isEmpty())
        server.tick()
        assertEquals(listOf("§adisarmed"), alice.messages)
        val stranger = BlockBreakEvent(server.block(2, 64, 0).cast(), bob.player)
        devices.breakBlock(stranger)
        assertTrue(stranger.isCancelled)
        assertEquals("§cBob hit Alice", alice.messages.last())
        assertEquals(listOf("§cowned by Alice"), bob.messages)
        server.tick(3)
        assertEquals(1, explosions)
        assertTrue(read<List<Any>>(devices, "remotes").isEmpty())
      }

  @Test
  fun `item bombs respect the limit then change color explode and disappear`() =
      run(bomb) {
        repeat(3) { use(alice, Action.RIGHT_CLICK_AIR, fixture.item(bomb)) }
        use(bob, Action.RIGHT_CLICK_AIR, fixture.item(bomb))
        val thrown = server.alive<Item>()
        assertEquals(3, thrown.size)
        assertEquals(Int.MAX_VALUE, thrown[0].state["pickupDelay"])
        assertEquals(true, thrown[0].state["unlimitedLifetime"])
        assertEquals(1.2, (thrown[0].state["velocity"] as Vector).length(), 1e-6)
        use(alice, Action.LEFT_CLICK_AIR, fixture.item(bomb))
        assertEquals(
            listOf(Material.RED_TERRACOTTA, Material.RED_TERRACOTTA, Material.WHITE_TERRACOTTA),
            thrown.map { (it.state["itemStack"] as ItemStack).type },
        )
        // A second click during the delay must not detonate the same bombs again.
        use(alice, Action.LEFT_CLICK_AIR, fixture.item(bomb))
        server.tick(3)
        assertEquals(0, explosions)
        server.tick()
        assertEquals(2, explosions)
        assertEquals(listOf(false, false, true), thrown.map { it.valid })
      }

  @Test
  fun `quitting and closing remove item bombs without exploding them`() =
      run(bomb) {
        use(alice, Action.RIGHT_CLICK_AIR, fixture.item(bomb))
        use(bob, Action.RIGHT_CLICK_AIR, fixture.item(bomb))
        val (own, other) = server.alive<Item>()
        @Suppress("DEPRECATION") devices.quit(PlayerQuitEvent(alice.player, null as Component?))
        assertEquals(listOf(false, true), listOf(own.valid, other.valid))
        devices.close()
        assertFalse(other.valid)
        assertTrue(dataFile(folder).exists())
        server.tick(20)
        assertEquals(0, explosions)
        assertEquals(0, server.pendingTasks, "closing stops the mine scan")
      }

  @Test
  fun `bomb entities from an earlier session are discarded when their chunk loads`() =
      run(bomb) {
        use(alice, Action.RIGHT_CLICK_AIR, fixture.item(bomb))
        val current = server.alive<Item>().single()
        val stale = server.entity(server.at(5.0, 64.0, 5.0), Item::class.java)
        stale.pdc += current.pdc
        val ordinary = server.entity(server.at(5.0, 64.0, 5.0), Item::class.java)
        devices.entitiesLoaded(
            EntitiesLoadEvent(
                icu.oyasai.games
                    .Fake(Chunk::class.java)
                    .apply {
                      state["world"] = server.world.proxy
                    }
                    .cast(),
                listOf(current.cast(), stale.cast(), ordinary.cast()),
            )
        )
        assertEquals(
            listOf(true, false, true),
            listOf(current.valid, stale.valid, ordinary.valid),
        )
      }

  @Test
  fun `mines honor placement vetoes and explode once for others only`() =
      run(mine) {
        val stack = fixture.item(mine, 3)
        server.onEvent = { (it as? EntityPlaceEvent)?.isCancelled = true }
        assertTrue(useOn(alice, stack, server.block(0, 64, 0).cast()).isCancelled)
        assertTrue(server.alive<Minecart>().isEmpty())
        assertEquals(3, stack.amount)
        server.onEvent = {}
        useOn(alice, stack, server.block(0, 64, 0).cast())
        val cart = server.alive<Minecart>().single()
        val fuse = fake(cart.passengers.single()) as FakeEntity
        assertEquals(Material.TNT, (fuse.state["itemStack"] as ItemStack).type)
        assertEquals(2, stack.amount)
        alice.entity.location = cart.location
        server.tick(4)
        assertTrue(cart.valid, "the owner does not trigger it")
        bob.entity.location = cart.location
        server.tick(2)
        assertEquals(listOf(false, false), listOf(cart.valid, fuse.valid))
        server.tick(6)
        assertEquals(1, explosions)
      }

  @Test
  fun `attacked mines take no damage and explode when the hit is accepted`() =
      run(mine) {
        useOn(alice, fixture.item(mine), server.block(0, 64, 0).cast())
        val cart = server.alive<Minecart>().single()
        val hit = VehicleDamageEvent(cart.cast(), damageSource, bob.player, 5.0)
        devices.mineDamage(hit)
        assertEquals(0.0, hit.damage)
        assertEquals(0, explosions)
        devices.mineDamageAccepted(hit)
        assertEquals(1, explosions)
        assertFalse(cart.valid)
      }

  private fun Scene.armed(w: WeaponDefinition, amount: Int = 1): ItemStack {
    val item = fixture.item(w, amount)
    assertTrue(use(alice, Action.LEFT_CLICK_AIR, item).refused)
    return item
  }

  private fun Scene.pickUp(who: FakePlayer, item: ItemStack): Pair<Boolean, FakeEntity> {
    val dropped = server.entity(server.at(1.0, 64.0, 1.0), Item::class.java)
    dropped.state["itemStack"] = item
    val event = EntityPickupItemEvent(who.player, dropped.cast(), 0)
    devices.pickup(event)
    return event.isCancelled to dropped
  }

  @Test
  fun `armed traps fire on pickup by others and are used up`() =
      run(trapWeapon("true-true-true-false-true")) {
        val w = fixture.catalog.definitions.getValue("trap")
        assertFalse(pickUp(bob, fixture.item(w)).first, "unarmed")
        val item = armed(w, 2)
        assertFalse(pickUp(alice, item).first, "own trap")
        val (cancelled, dropped) = pickUp(bob, item)
        assertTrue(cancelled)
        assertTrue(dropped.valid)
        assertEquals(1, item.amount)
        assertFalse(pickUp(bob, item).second.valid)
        assertEquals(2, explosions)
        val despawn =
            ItemDespawnEvent(
                server
                    .entity(server.at(0.0, 0.0, 0.0), Item::class.java)
                    .apply { state["itemStack"] = armed(w) }
                    .cast(),
                server.at(0.0, 0.0, 0.0),
            )
        devices.despawn(despawn)
        assertTrue(despawn.isCancelled)
      }

  @Test
  fun `reusable traps stay after chests and dispensers and flags disable each trigger`() {
    run(trapWeapon("true-false-true-true-false")) {
      val item = armed(fixture.catalog.definitions.getValue("trap"))
      assertFalse(pickUp(bob, item).first)
      val chest = icu.oyasai.games.FakeInventory(27)
      chest.slots[4] = item
      chest.answers["getLocation"] = { server.at(1.0, 64.0, 1.0) }
      val view = icu.oyasai.games.Fake(InventoryView::class.java)
      view.state["topInventory"] = chest.proxy
      view.state["player"] = bob.player
      val open = InventoryOpenEvent(view.cast())
      devices.chest(open)
      assertTrue(open.isCancelled)
      assertEquals(1, item.amount)
      val dispense = BlockDispenseEvent(server.block(0, 64, 0).cast(), item, Vector(0.0, 0.0, 0.0))
      devices.dispense(dispense)
      assertTrue(dispense.isCancelled)
      assertEquals(2, explosions)
    }
  }

  @Test
  fun `pressure plates set off framed traps unless the frame is someone else's`() =
      run(trapWeapon("false-false-true-false-false")) {
        val w = fixture.catalog.definitions.getValue("trap")
        fun frame(owner: FakePlayer?) =
            server.entity(server.at(1.0, 64.0, 1.0), ItemFrame::class.java).apply {
              state["item"] = armed(w, 2)
              answers["setItem"] = {
                state["item"] = it[0]
                null
              }
              if (owner != null)
                  pdc[org.bukkit.NamespacedKey("frames", "gakubuchi_owner")] =
                      owner.entity.uuid.toString()
            }
        val free = frame(null)
        val mismatched = frame(bob)
        val plate = server.block(0, 64, 0).apply { type = Material.STONE_PRESSURE_PLATE }
        devices.plate(
            PlayerInteractEvent(bob.player, Action.PHYSICAL, null, plate.cast(), BlockFace.SELF)
        )
        assertEquals(1, explosions)
        assertEquals(1, (free.state["item"] as ItemStack).amount)
        assertEquals(2, (mismatched.state["item"] as ItemStack).amount)
        free.state["item"] = armed(w, 2)
        val zombie = server.entity(server.at(0.0, 64.0, 0.0), Zombie::class.java)
        devices.mobPlate(EntityInteractEvent(zombie.cast(), plate.cast()))
        assertEquals(2, explosions)
        plate.type = Material.STONE
        devices.mobPlate(EntityInteractEvent(zombie.cast(), plate.cast()))
        assertEquals(2, explosions)
      }

  @Suppress("DEPRECATION")
  private fun attack(
      victim: FakePlayer,
      damager: FakePlayer,
      cause: EntityDamageEvent.DamageCause = EntityDamageEvent.DamageCause.ENTITY_ATTACK,
  ) = EntityDamageByEntityEvent(damager.player, victim.player, cause, damageSource, 6.0)

  @Test
  fun `shields block frontal attacks wear down and break`() =
      run(shield) {
        val item = fixture.item(shield)
        alice.inventory.slots[0] = item
        alice.entity.location = server.at(0.0, 64.0, 0.0).setDirection(Vector(1.0, 0.0, 0.0))
        bob.entity.location = server.at(-3.0, 64.0, 0.0)
        assertFalse(attack(alice, bob).also(devices::shield).isCancelled, "from behind")
        bob.entity.location = server.at(3.0, 64.0, 0.0)
        assertFalse(
            attack(alice, bob, EntityDamageEvent.DamageCause.FIRE).also(devices::shield).isCancelled
        )
        repeat(2) { assertTrue(attack(alice, bob).also(devices::shield).isCancelled) }
        assertEquals(80, icu.oyasai.games.fakeMeta(item).state["damage"])
        assertEquals(1, item.amount)
        attack(alice, bob).also(devices::shield)
        assertEquals(0, item.amount)
        assertEquals("entity.item.break", fixture.sounds().last())
      }

  @Test
  fun `sign shops sell for the exact price and cannot be broken`() =
      run(sold) {
        val block = server.block(0, 64, 0).apply { type = Material.OAK_SIGN }
        val side = icu.oyasai.games.Fake(SignSide::class.java)
        side.answers["line"] = { Component.text("[CS]17") }
        block.tile.answers["getSide"] = {
          assertEquals(Side.FRONT, it[0])
          side.proxy
        }
        val price = FakeItemStack(Material.DIAMOND, 2)
        useOn(alice, price, block.cast())
        assertEquals(listOf(Material.DIAMOND), alice.inventory.items.map { it.type })
        price.amount = 5
        assertTrue(useOn(alice, price, block.cast()).isCancelled)
        assertEquals(
            listOf(Material.DIAMOND to 2, Material.BOOK to 1),
            alice.inventory.items.map { it.type to it.amount },
        )
        val broken = BlockBreakEvent(block.cast(), alice.player)
        devices.breakBlock(broken)
        assertTrue(broken.isCancelled)
        fun write(text: String) =
            SignChangeEvent(
                    block.cast(),
                    alice.player,
                    mutableListOf<Component>(Component.text(text)),
                    Side.FRONT,
                )
                .also(devices::sign)
                .isCancelled
        alice.entity.answers["hasPermission"] = { false }
        assertTrue(write("[CS]17"))
        assertFalse(write("[CS]18"), "no such weapon")
        assertFalse(write("hello"))
        alice.entity.answers["hasPermission"] = { it[0] == "oyasaigames.weapons.admin" }
        assertFalse(write("[CS]17"))
      }

  @Test
  fun `a bomb is remembered where its chunk unloaded`() =
      run(bomb) {
        use(alice, Action.RIGHT_CLICK_AIR, fixture.item(bomb))
        val thrown = server.alive<Item>().single()
        thrown.location = server.at(50.0, 70.0, 50.0)
        val chunk =
            icu.oyasai.games.Fake(Chunk::class.java).apply { state["world"] = server.world.proxy }
        devices.entitiesUnloaded(EntitiesUnloadEvent(chunk.cast(), listOf(thrown.cast())))
        val state = read<Map<UUID, Any>>(devices, "bombs").values.single()
        assertEquals(server.at(50.0, 70.0, 50.0), read(state, "location"))
      }

  @Test
  fun `disabled worlds neither deploy nor trigger devices`() =
      run(bomb, remote) {
        place(alice, remote, 2)
        server.tick()
        fixture.catalog.general.set("Disabled_Worlds", listOf("world"))
        val stranger = BlockBreakEvent(server.block(2, 64, 0).cast(), bob.player)
        devices.breakBlock(stranger)
        assertTrue(stranger.isCancelled)
        use(alice, Action.LEFT_CLICK_AIR, fixture.item(remote))
        server.tick(3)
        assertEquals(0, explosions)
        assertEquals(Material.PLAYER_HEAD, server.block(2, 64, 0).type)
        assertFalse(use(alice, Action.RIGHT_CLICK_AIR, fixture.item(bomb)).refused)
        assertTrue(place(alice, remote, 1).isCancelled)
        assertTrue(server.alive<Item>().isEmpty())
      }
}
