package icu.oyasai.games

import com.destroystokyo.paper.profile.PlayerProfile
import io.papermc.paper.datacomponent.item.ResolvableProfile
import io.papermc.paper.plugin.configuration.PluginMeta
import java.io.File
import java.lang.classfile.ClassFile
import java.lang.constant.ClassDesc
import java.lang.invoke.MethodHandles
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.Optional
import java.util.UUID
import java.util.function.Consumer
import java.util.logging.Logger
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.OfflinePlayer
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockState
import org.bukkit.block.data.BlockData
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.FallingBlock
import org.bukkit.entity.Firework
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.FireworkMeta
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.PluginManager
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitScheduler
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector
import sun.misc.Unsafe

private val unsafe =
    Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        as Unsafe

/** Instantiates registry-backed abstract API classes whose behavior the test never calls. */
internal fun <T : Any> concreteSubclass(type: Class<T>): T {
  val name = ClassDesc.of("icu.oyasai.games.Fake${type.simpleName}")
  val bytes =
      ClassFile.of().build(name) { builder ->
        builder.withFlags(ClassFile.ACC_PUBLIC).withSuperclass(ClassDesc.of(type.name))
      }
  val generated = MethodHandles.lookup().defineHiddenClass(bytes, false).lookupClass()
  return type.cast(unsafe.allocateInstance(generated))
}

internal val legacyText: LegacyComponentSerializer = LegacyComponentSerializer.legacySection()

/**
 * A Bukkit interface backed by a property bag: `setX(v)`/`x(v)` stores, `getX()`/`isX()`/`x()`
 * reads. Every other call is recorded in [calls] and answers the return type's empty value.
 */
internal open class Fake(vararg val types: Class<*>) {
  val state = mutableMapOf<String, Any?>()
  val calls = mutableListOf<Pair<String, List<Any?>>>()
  val answers = mutableMapOf<String, (List<Any?>) -> Any?>()
  val pdc = mutableMapOf<NamespacedKey, Any>()

  class Handler(val owner: Fake) : InvocationHandler {
    override fun invoke(self: Any, method: Method, args: Array<out Any?>?): Any? =
        when (method.name) {
          "equals" -> self === args!![0]
          "hashCode" -> System.identityHashCode(self)
          "toString" -> "Fake${owner.types.first().simpleName}"
          else -> owner.invoke(method, args?.toList().orEmpty())
        }
  }

  val proxy: Any by lazy {
    Proxy.newProxyInstance(Fake::class.java.classLoader, types, Handler(this))
  }

  inline fun <reified T> cast(): T = proxy as T

  fun called(name: String) = calls.filter { it.first == name }.map { it.second }

  protected open fun invoke(method: Method, args: List<Any?>): Any? {
    val name = method.name
    calls += name to args
    answers[name]?.let {
      return it(args)
    }
    if (name == "getPersistentDataContainer") return container
    val setter = Regex("set[A-Z].*").matches(name) && args.size == 1
    val fluent = method.returnType == Void.TYPE && args.size == 1 && !name.startsWith("send")
    if (setter || fluent) {
      state[property(name)] = args.single().let { (it as? Vector)?.clone() ?: it }
      return if (method.returnType == java.lang.Boolean.TYPE) true else null
    }
    val value = if (args.isEmpty()) state[property(name)] else null
    return (value as? Location)?.clone() ?: (value as? Vector)?.clone() ?: value ?: empty(method)
  }

  private val container: PersistentDataContainer by lazy {
    Proxy.newProxyInstance(
        Fake::class.java.classLoader,
        arrayOf(PersistentDataContainer::class.java),
    ) { _, method, args ->
      val key = args?.firstOrNull() as? NamespacedKey
      when (method.name) {
        "set" -> {
          pdc[key!!] = args[2]
          null
        }
        "get" -> pdc[key]
        "has" -> {
          val value = pdc[key]
          value != null &&
              (args!!.size == 1 ||
                  (args[1] as PersistentDataType<*, *>).primitiveType.isInstance(value))
        }
        "remove" -> {
          pdc.remove(key)
          null
        }
        "getKeys" -> pdc.keys.toSet()
        "isEmpty" -> pdc.isEmpty()
        else -> error("Unexpected PDC method: ${method.name}")
      }
    } as PersistentDataContainer
  }

  private fun property(name: String) =
      Regex("^(set|get|is|has)(?=[A-Z])").replace(name, "").replaceFirstChar(Char::lowercase)

  private fun empty(method: Method): Any? =
      when (method.returnType) {
        java.lang.Boolean.TYPE -> false
        Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        java.lang.Short.TYPE -> 0.toShort()
        else -> if (List::class.java == method.returnType) emptyList<Any>() else null
      }
}

internal class FakeMeta : Fake(ItemMeta::class.java, Damageable::class.java) {
  val flags = sortedSetOf<ItemFlag>()
  val enchants = mutableMapOf<Any, Int>()

  init {
    answers["addItemFlags"] = { args ->
      @Suppress("UNCHECKED_CAST") flags.addAll(args.single() as Array<ItemFlag>)
    }
    answers["addEnchant"] = { args ->
      enchants[args[0]!!] = args[1] as Int
      true
    }
  }

  fun copy(): FakeMeta =
      FakeMeta().also {
        it.state += state
        it.pdc += pdc
        it.flags += flags
        it.enchants += enchants
      }
}

/** Item data with the server's copy semantics: `getItemMeta` never exposes the stored meta. */
internal class FakeItemStack(
    private var material: Material,
    private var count: Int = 1,
    private var meta: FakeMeta? = null,
) : ItemStack() {
  override fun getType() = material

  override fun getAmount() = count

  override fun setAmount(amount: Int) {
    count = amount
  }

  override fun hasItemMeta() = meta != null

  override fun getItemMeta(): ItemMeta = (meta?.copy() ?: FakeMeta()).cast()

  override fun setItemMeta(itemMeta: ItemMeta?): Boolean {
    meta = itemMeta?.let { fake(it) as FakeMeta }?.copy()
    return true
  }

  override fun getMaxStackSize() = 64

  override fun isSimilar(stack: ItemStack?) = stack?.type == material

  override fun clone(): ItemStack = FakeItemStack(material, count, meta?.copy())

  override fun equals(other: Any?) = this === other

  override fun hashCode() = System.identityHashCode(this)

  override fun toString() = "$count x $material"
}

internal fun fakeMeta(item: ItemStack): FakeMeta = fake(item.itemMeta) as FakeMeta

/**
 * Player heads resolve profiles through a server-only bridge; hand back the profile's own proxy.
 */
private val profileBridge: Unit by lazy {
  val type = Class.forName("io.papermc.paper.datacomponent.item.ItemComponentTypesBridge")
  val bridge =
      Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
        check(method.name == "resolvableProfile") { "Unexpected bridge method: ${method.name}" }
        Fake(ResolvableProfile::class.java).apply { state["profile"] = args[0] }.proxy
      }
  val field = type.getField("BRIDGE")
  @Suppress("DEPRECATION")
  unsafe.putObjectVolatile(
      unsafe.staticFieldBase(field),
      unsafe.staticFieldOffset(field),
      Optional.of(bridge),
  )
}

/** The bag behind a proxy created by [Fake]. */
internal fun fake(proxy: Any): Fake = (Proxy.getInvocationHandler(proxy) as Fake.Handler).owner

/** Inventory slots only; the hotbar slot 0 is the main hand. */
internal class FakeInventory(size: Int, private val holder: InventoryHolder? = null) :
    Fake(PlayerInventory::class.java) {
  val slots = arrayOfNulls<ItemStack>(size)

  init {
    answers["getSize"] = { slots.size }
    answers["getHolder"] = { holder }
    answers["getItem"] = { slots[it[0] as Int] }
    answers["setItem"] = {
      slots[it[0] as Int] = it[1] as ItemStack?
      null
    }
    answers["getItemInMainHand"] = { slots[0] ?: FakeItemStack(Material.AIR) }
    answers["setItemInMainHand"] = {
      slots[0] = it[0] as ItemStack?
      null
    }
    answers["getItemInOffHand"] = { FakeItemStack(Material.AIR) }
    answers["getContents"] = { slots.clone() }
    answers["getStorageContents"] = { slots.clone() }
    answers["setStorageContents"] = {
      (it[0] as Array<*>).forEachIndexed { index, item -> slots[index] = item as ItemStack? }
      null
    }
    answers["firstEmpty"] = { slots.indexOfFirst { slot -> slot == null } }
    answers["addItem"] = { args ->
      val left = hashMapOf<Int, ItemStack>()
      (args[0] as Array<*>).forEachIndexed { index, item ->
        val slot = slots.indexOfFirst { it == null }
        if (slot < 0) left[index] = item as ItemStack else slots[slot] = item as ItemStack
      }
      left
    }
    answers["containsAtLeast"] = { args ->
      val wanted = args[0] as ItemStack
      slots.filterNotNull().filter { it.type == wanted.type }.sumOf { it.amount } >= args[1] as Int
    }
    answers["removeItem"] = { args ->
      for (wanted in args[0] as Array<*>) {
        var left = (wanted as ItemStack).amount
        for ((index, item) in slots.withIndex()) {
          if (left == 0 || item?.type != wanted.type) continue
          val taken = minOf(left, item.amount)
          left -= taken
          if (taken == item.amount) slots[index] = null else item.amount -= taken
        }
      }
      hashMapOf<Int, ItemStack>()
    }
  }

  val items
    get() = slots.filterNotNull()
}

internal class FakeEntity(val server: FakeServer, val id: Int, vararg types: Class<*>) :
    Fake(*types) {
  val uuid = UUID(0, id.toLong())
  var location = Location(server.world.cast(), 0.0, 64.0, 0.0)
  var valid = true
  val passengers = mutableListOf<Entity>()

  init {
    if (types.first() == Firework::class.java)
        state["fireworkMeta"] = Fake(FireworkMeta::class.java).proxy
    answers["getUniqueId"] = { uuid }
    answers["getEntityId"] = { id }
    answers["getType"] = { EntityType.entries.first { it.entityClass == types.first() } }
    answers["getWorld"] = { location.world }
    answers["getLocation"] = { location.clone() }
    answers["getEyeLocation"] = { location.clone().add(0.0, 1.6, 0.0) }
    answers["isValid"] = { valid }
    answers["getPassengers"] = { passengers.toList() }
    answers["addPassenger"] = { passengers.add(it[0] as Entity) }
    answers["teleport"] = {
      location = (it[0] as Location).clone()
      true
    }
    answers["remove"] = {
      valid = false
      null
    }
    answers["getNearbyEntities"] = {
      server.nearby(location, it[0] as Double, it[1] as Double, it[2] as Double) - cast<Entity>()
    }
  }
}

internal class FakePlayer(server: FakeServer, id: Int, name: String) {
  val inventory = FakeInventory(36)
  val entity = FakeEntity(server, id, Player::class.java)
  val player: Player = entity.cast()
  var online = true

  /** Chat lines in delivery order, with section-sign colors. */
  val messages = mutableListOf<String>()

  init {
    entity.state["gameMode"] = GameMode.SURVIVAL
    entity.answers["getName"] = { name }
    entity.answers["getInventory"] = { inventory.proxy }
    entity.answers["isOnline"] = { online }
    entity.answers["hasPermission"] = { false }
    entity.answers["sendMessage"] = {
      messages +=
          when (val message = it[0]) {
            is Component -> legacyText.serialize(message)
            else -> message.toString()
          }
      null
    }
  }
}

internal class FakeBlock(val server: FakeServer, val x: Int, val y: Int, val z: Int) :
    Fake(Block::class.java) {
  var type = Material.AIR
    set(value) {
      field = value
      tile = tileOf(value)
    }

  /** Data survives until the type changes, as with a block entity. */
  var tile = tileOf(type)
  val location
    get() = Location(server.world.cast(), x.toDouble(), y.toDouble(), z.toDouble())

  init {
    answers["getType"] = { type }
    answers["setType"] = {
      type = it[0] as Material
      null
    }
    answers["isPassable"] = { type.isAir }
    answers["getLocation"] = { location }
    answers["getWorld"] = { server.world.proxy }
    answers["getX"] = { x }
    answers["getY"] = { y }
    answers["getZ"] = { z }
    answers["getState"] = { tile.proxy }
    answers["getRelative"] = {
      val face = it[0] as BlockFace
      server.block(x + face.modX, y + face.modY, z + face.modZ).proxy
    }
  }

  private fun tileOf(type: Material) =
      Fake(
          when {
            type.name.endsWith("_HEAD") -> org.bukkit.block.Skull::class.java
            type.name.endsWith("_SIGN") -> org.bukkit.block.Sign::class.java
            else -> BlockState::class.java
          }
      )
}

/** One world, a manually advanced scheduler, and a record of what the code under test did. */
internal class FakeServer(private val dataFolder: File? = null) {
  private class Task(
      val action: Runnable,
      var due: Long,
      val period: Long,
      val order: Int,
  ) {
    var cancelled = false
    val handle =
        Fake(BukkitTask::class.java).apply {
          answers["cancel"] = {
            cancelled = true
            null
          }
          answers["isCancelled"] = { cancelled }
          answers["getTaskId"] = { order }
        }
  }

  private val tasks = mutableListOf<Task>()
  private var scheduled = 0
  private var nextId = 100
  var now = 0L
    private set

  val pendingTasks
    get() = tasks.count { !it.cancelled }

  val world = Fake(World::class.java)
  val worldId: UUID = UUID(7, 7)
  val entities = mutableListOf<FakeEntity>()
  val players = mutableListOf<FakePlayer>()
  private val blocks = mutableMapOf<Triple<Int, Int, Int>, FakeBlock>()

  /** Answers block ray traces: start, direction, distance. */
  var rayTrace: (Location, Vector, Double) -> RayTraceResult? = { _, _, _ -> null }

  /** Runs for every event the code under test fires itself. */
  var onEvent: (Event) -> Unit = {}
  val events = mutableListOf<Event>()

  private val scheduler =
      Fake(BukkitScheduler::class.java).apply {
        answers["runTaskLater"] = { schedule(it[1] as Runnable, it[2] as Long, 0) }
        answers["runTaskTimer"] = { schedule(it[1] as Runnable, it[2] as Long, it[3] as Long) }
        answers["cancelTask"] = { args ->
          tasks.filter { it.order == args[0] }.forEach { it.cancelled = true }
          null
        }
      }
  private val pluginManager =
      Fake(PluginManager::class.java).apply {
        answers["callEvent"] = {
          val event = it[0] as Event
          events += event
          onEvent(event)
          null
        }
      }
  val server =
      Fake(Server::class.java).apply {
        answers["getScheduler"] = { scheduler.proxy }
        answers["getPluginManager"] = { this@FakeServer.pluginManager.proxy }
        answers["getCurrentTick"] = { now.toInt() }
        answers["getWorlds"] = { listOf(world.proxy) }
        answers["getWorld"] = { world.proxy.takeIf { _ -> it[0] == worldId } }
        answers["getPlayer"] = { args ->
          players.firstOrNull { it.online && it.entity.uuid == args[0] }?.player
        }
        answers["getOnlinePlayers"] = { players.filter { it.online }.map { it.player } }
        answers["getEntity"] = { args ->
          entities.firstOrNull { it.valid && it.uuid == args[0] }?.proxy
        }
        answers["getOfflinePlayer"] = { args ->
          Fake(OfflinePlayer::class.java)
              .apply {
                state["uniqueId"] = UUID(9, 9)
                state["name"] = args[0]
              }
              .proxy
        }
        answers["createProfile"] = { args ->
          Fake(PlayerProfile::class.java).apply { state["name"] = args[1] }.proxy
        }
        answers["createBlockData"] = { args ->
          Fake(BlockData::class.java).apply { state["material"] = args[0] }.proxy
        }
        answers["createInventory"] = {
          FakeInventory(it[1] as Int, it[0] as InventoryHolder?)
              .apply { state["title"] = it[2] }
              .proxy
        }
      }

  init {
    world.answers["getName"] = { "world" }
    world.answers["getUID"] = { worldId }
    world.answers["getPlayers"] = { players.filter { it.online }.map { it.player } }
    world.answers["isChunkLoaded"] = { true }
    world.answers["getBlockAt"] = { args ->
      val at = args[0] as? Location
      if (at != null) block(at.blockX, at.blockY, at.blockZ).proxy
      else block(args[0] as Int, args[1] as Int, args[2] as Int).proxy
    }
    world.answers["rayTraceBlocks"] = {
      rayTrace(it[0] as Location, it[1] as Vector, it[2] as Double)
    }
    world.answers["spawn"] = { args ->
      val entity = entity(args[0] as Location, args[1] as Class<*>)
      @Suppress("UNCHECKED_CAST") (args.getOrNull(2) as? Consumer<Any>)?.accept(entity.proxy)
      entity.proxy
    }
    world.answers["spawnEntity"] = {
      entity(it[0] as Location, (it[1] as EntityType).entityClass!!).proxy
    }
    world.answers["dropItem"] = { args ->
      entity(args[0] as Location, Item::class.java).apply { state["itemStack"] = args[1] }.proxy
    }
    world.answers["dropItemNaturally"] = world.answers.getValue("dropItem")
    world.answers["spawnFallingBlock"] = { args ->
      entity(args[0] as Location, FallingBlock::class.java)
          .apply { state["blockData"] = args[1] }
          .proxy
    }
    world.answers["getEntitiesByClass"] = { args ->
      entities.filter { it.valid && (args[0] as Class<*>).isInstance(it.proxy) }.map { it.proxy }
    }
    world.answers["getNearbyEntities"] = {
      nearby(it[0] as Location, it[1] as Double, it[2] as Double, it[3] as Double)
    }
  }

  fun entity(at: Location, vararg types: Class<*>) =
      FakeEntity(this, nextId++, *types).also {
        it.location = at.clone()
        entities += it
      }

  fun player(name: String, x: Double = 0.0, y: Double = 64.0, z: Double = 0.0) =
      FakePlayer(this, nextId++, name).also {
        it.entity.location = at(x, y, z)
        players += it
        entities += it.entity
      }

  fun at(x: Double, y: Double, z: Double) = Location(world.cast(), x, y, z)

  fun block(x: Int, y: Int, z: Int) = blocks.getOrPut(Triple(x, y, z)) { FakeBlock(this, x, y, z) }

  fun nearby(center: Location, x: Double, y: Double, z: Double): List<Entity> =
      entities
          .filter { it.valid }
          .filter {
            kotlin.math.abs(it.location.x - center.x) <= x &&
                kotlin.math.abs(it.location.y - center.y) <= y &&
                kotlin.math.abs(it.location.z - center.z) <= z
          }
          .map { it.cast<Entity>() }

  inline fun <reified T> spawned(): List<FakeEntity> = entities.filter {
    it.proxy is T && it.proxy !is Player
  }

  inline fun <reified T> alive(): List<FakeEntity> = spawned<T>().filter { it.valid }

  fun later(delay: Long, action: () -> Unit) {
    schedule(Runnable(action), delay, 0)
  }

  private fun schedule(action: Runnable, delay: Long, period: Long): Any {
    val task = Task(action, now + delay.coerceAtLeast(1), period, scheduled++)
    tasks += task
    return task.handle.proxy
  }

  fun tick(count: Int = 1) =
      repeat(count) {
        now++
        for (task in tasks.filter { it.due <= now }.sortedBy { it.order }) {
          if (task.cancelled) continue
          if (task.period > 0) task.due = now + task.period else task.cancelled = true
          task.action.run()
        }
        tasks.removeAll { it.cancelled }
      }

  val config = YamlConfiguration()

  val plugin: OyasaiGamesPlugin by lazy {
    val plugin = unsafe.allocateInstance(OyasaiGamesPlugin::class.java) as OyasaiGamesPlugin
    val meta =
        Fake(PluginMeta::class.java).apply {
          answers["getName"] = { "OyasaiGames" }
          answers["namespace"] = { "oyasaigames" }
          answers["getNamespace"] = { "oyasaigames" }
        }
    mapOf(
            "pluginMeta" to meta.proxy,
            "dataFolder" to dataFolder,
            "server" to server.proxy,
            "newConfig" to config,
            "logger" to Logger.getAnonymousLogger(),
        )
        .forEach { (name, value) ->
          JavaPlugin::class
              .java
              .getDeclaredField(name)
              .apply { isAccessible = true }
              .set(plugin, value)
        }
    plugin
  }

  /** Makes `Bukkit` answer from this server for the duration of [test]. */
  fun use(test: FakeServer.() -> Unit) {
    val field = Bukkit::class.java.getDeclaredField("server").apply { isAccessible = true }
    val previous = field.get(null)
    field.set(null, server.proxy)
    profileBridge
    try {
      test()
    } finally {
      field.set(null, previous)
    }
  }
}
