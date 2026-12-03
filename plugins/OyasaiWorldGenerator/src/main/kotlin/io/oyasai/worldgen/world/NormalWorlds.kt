package io.oyasai.worldgen.world

import io.oyasai.worldgen.config.OwgConfig
import io.oyasai.worldgen.gen.VoidGenerator
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.logging.Level
import org.bukkit.Bukkit
import org.bukkit.Difficulty
import org.bukkit.GameMode
import org.bukkit.GameRules
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.World
import org.bukkit.WorldCreator
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.SpawnCategory
import org.bukkit.plugin.java.JavaPlugin

internal data class NormalWorld(
    val name: String,
    val key: NamespacedKey,
    var environment: World.Environment = World.Environment.NORMAL,
    var generator: String = "",
    var difficulty: Difficulty = Difficulty.NORMAL,
    var pvp: Boolean = true,
    var allowFlight: Boolean = false,
    var monsterSpawn: Boolean = true,
    var animalSpawn: Boolean = true,
    var spawn: List<Double>? = null,
    var alias: String = "",
    var keepSpawnInMemory: Boolean = true,
    var autoLoad: Boolean = true,
    val kind: String =
        when (environment) {
          World.Environment.NETHER -> "nether"
          World.Environment.THE_END -> "the_end"
          else -> "normal"
        },
    var generation: WorldGeneration = WorldGeneration(),
    /** null: entering players keep their own mode. */
    var gameMode: GameMode? = null,
    var hunger: Boolean = true,
    var autoHeal: Boolean = true,
    var bedRespawn: Boolean = true,
    var anchorRespawn: Boolean = true,
    var adjustSpawn: Boolean = true,
    var allowWeather: Boolean = true,
    var allowAdvancementGrant: Boolean = true,
    var hidden: Boolean = false,
    var playerLimit: Int = -1,
    var portalForm: String = "all",
    var scale: Double = if (environment == World.Environment.NETHER) 8.0 else 1.0,
    var spawnCategories: Map<SpawnCategory, Boolean> = emptyMap(),
    var gameRules: Map<String, String> = emptyMap(),
) {
  fun allowsSpawn(category: SpawnCategory): Boolean =
      when (category) {
        SpawnCategory.MONSTER -> monsterSpawn
        SpawnCategory.ANIMAL -> animalSpawn
        else -> spawnCategories[category] ?: true
      }
}

internal fun loadNormalYaml(file: File): YamlConfiguration =
    YamlConfiguration().apply {
      options().pathSeparator('\u0000')
      // MV's serialized locations name classes unavailable without Multiverse-Core.
      loadFromString(file.readLines().filterNot { it.trim().startsWith("==:") }.joinToString("\n"))
    }

private inline fun <reified T : Enum<T>> normalEnumValue(value: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name.equals(value, true) } ?: fallback

internal fun normalWorldFolder(root: Path, key: NamespacedKey): File? {
  val dimensions = root.resolve("dimensions").toAbsolutePath().normalize()
  val target = dimensions.resolve(key.namespace).resolve(key.key).normalize()
  return target.takeIf { it.startsWith(dimensions) }?.toFile()
}

internal fun primaryWorldStorageRoot(): Path? {
  val path =
      Bukkit.getWorlds()
          .firstOrNull { it.key == NamespacedKey.minecraft("overworld") }
          ?.worldPath
          ?.toAbsolutePath()
          ?.normalize() ?: return null
  return if (
      path.fileName.toString() == "overworld" &&
          path.parent?.fileName?.toString() == "minecraft" &&
          path.parent?.parent?.fileName?.toString() == "dimensions"
  ) {
    path.parent.parent.parent
  } else path
}

internal class NormalWorlds(
    private val plugin: JavaPlugin,
    private val heightConfig: () -> OwgConfig,
) {
  private val file = File(plugin.dataFolder, "normal-worlds.yml")
  private val worlds = linkedMapOf<String, NormalWorld>()
  private val deferredGeneratorWorlds = mutableSetOf<String>()
  private var yaml = YamlConfiguration().apply { options().pathSeparator('\u0000') }

  fun entries(): Collection<NormalWorld> = worlds.values

  fun find(name: String): NormalWorld? =
      worlds[name]
          ?: worlds.values.firstOrNull {
            it.name.equals(name, true) || it.alias.equals(name, true) && it.alias.isNotEmpty()
          }

  fun entry(world: World): NormalWorld? =
      worlds[world.name]?.takeIf { it.key == world.key && it.environment == world.environment }

  fun reload() {
    val previouslyManaged = worlds.keys.toSet()
    readFile()
    Bukkit.getWorlds().forEach { world ->
      val entry = entry(world)
      if (entry != null) apply(entry, world)
      else if (world.name in previouslyManaged) world.removePluginChunkTickets(plugin)
    }
  }

  fun hasName(name: String): Boolean =
      find(name) != null || yaml.getKeys(false).any { it.equals(name, true) }

  fun folder(key: NamespacedKey): File? {
    return primaryWorldStorageRoot()?.let { normalWorldFolder(it, key) }
  }

  fun importCandidates(): List<String> =
      primaryWorldStorageRoot()
          ?.resolve("dimensions/minecraft")
          ?.toFile()
          ?.listFiles { file ->
            file.isDirectory &&
                !hasName(file.name) &&
                NamespacedKey.fromString("minecraft:${file.name}")?.let {
                  Bukkit.getWorld(it) == null
                } == true
          }
          ?.map { it.name }
          .orEmpty()

  fun initialize() {
    if (!file.exists()) {
      plugin.logger.warning("[OWG][normal] Starting with empty registry")
      save()
    }
    readFile()
  }

  private fun readFile() {
    val config = loadNormalYaml(file)
    worlds.clear()
    yaml = config
    for (name in config.getKeys(false)) {
      val section = config.getConfigurationSection(name) ?: continue
      val key =
          runCatching { NamespacedKey.fromString(section.getString("key").orEmpty()) }.getOrNull()
      if (key == null || !OwgConfig.isSafeWorldName(name) || name == "." || name == "..") {
        plugin.logger.warning("[OWG][normal] Invalid entry skipped")
        continue
      }
      val spawn = section.getDoubleList("spawn").takeIf { it.size == 5 }
      val kind =
          section.getString("kind")
              ?: when (section.getString("environment")?.lowercase(Locale.ROOT)) {
                "nether" -> "nether"
                "the_end" -> "the_end"
                else -> "normal"
              }
      if (
          kind !in setOf("normal", "flat", "void", "nether", "the_end") ||
              (kind == "nether" && section.getString("environment") != "nether") ||
              (kind == "the_end" && section.getString("environment") != "the_end") ||
              (kind in setOf("normal", "flat", "void") &&
                  section.getString("environment") != "normal") ||
              worlds.values.any { it.key == key } ||
              name in heightConfig().configuredWorldNames
      ) {
        plugin.logger.warning("[OWG][normal] Conflicting or invalid entry skipped: $name")
        continue
      }
      val entry =
          NormalWorld(
              name,
              key,
              normalEnumValue(section.getString("environment"), World.Environment.NORMAL),
              section.getString("generator").orEmpty(),
              normalEnumValue(section.getString("difficulty"), Difficulty.NORMAL),
              section.getBoolean("pvp", true),
              section.getBoolean("allow-flight", false),
              section.getBoolean("monster-spawn", true),
              section.getBoolean("animal-spawn", true),
              spawn,
              section.getString("alias").orEmpty(),
              section.getBoolean("keep-spawn-in-memory", true),
              section.getBoolean("auto-load", true),
              kind,
          )
      try {
        entry.readProperties(section)
      } catch (e: IllegalArgumentException) {
        plugin.logger.warning("[OWG][normal] Invalid setting in $name: ${e.message}")
        continue
      }
      worlds[name] = entry
    }
    plugin.logger.info("[OWG][normal] Registry loaded: ${worlds.size}")
  }

  private fun save(entries: Map<String, NormalWorld> = worlds, removed: String? = null) {
    val config =
        YamlConfiguration().apply {
          options().pathSeparator('\u0000')
          loadFromString(yaml.saveToString())
        }
    removed?.let { config.set(it, null) }
    for (entry in entries.values) {
      val section = config.getConfigurationSection(entry.name) ?: config.createSection(entry.name)
      section.set("key", entry.key.toString())
      section.set("environment", entry.environment.name.lowercase(Locale.ROOT))
      section.set("generator", entry.generator)
      section.set("kind", entry.kind)
      section.set("monster-spawn", entry.monsterSpawn)
      section.set("animal-spawn", entry.animalSpawn)
      section.set("spawn", entry.spawn)
      entry.writeProperties(section)
    }
    file.parentFile.mkdirs()
    val temporary = File(file.parentFile, "${file.name}.tmp")
    config.save(temporary)
    try {
      Files.move(
          temporary.toPath(),
          file.toPath(),
          StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING,
      )
    } finally {
      temporary.delete()
    }
    yaml = config
  }

  fun store(entry: NormalWorld) {
    save(worlds + (entry.name to entry))
    worlds[entry.name] = entry
  }

  fun remove(name: String) {
    save(worlds - name, removed = name)
    worlds.remove(name)
  }

  fun validateAlias(entry: NormalWorld) {
    require(
        entry.alias.isEmpty() ||
            (worlds.values.none {
              it.name != entry.name &&
                  (it.name.equals(entry.alias, true) || it.alias.equals(entry.alias, true))
            } && heightConfig().configuredWorldNames.none { it.equals(entry.alias, true) })
    ) {
      "その別名は別のワールドで使われています: ${entry.alias}"
    }
  }

  fun loadStartup() {
    if (folder(NamespacedKey.minecraft("overworld")) == null) {
      plugin.logger.severe("[OWG][normal] Primary world unavailable")
      return
    }
    for (entry in worlds.values) {
      if (entry.name in heightConfig().configuredWorldNames) {
        plugin.logger.warning("[OWG][normal] Height world skipped: ${entry.name}")
        continue
      }
      val loaded = Bukkit.getWorld(entry.name)
      if (loaded != null) {
        load(entry)
        continue
      }
      if (!entry.autoLoad) {
        plugin.logger.info("[OWG][normal] auto-load=false, skipped: ${entry.name}")
        continue
      }
      if (folder(entry.key)?.isDirectory != true) {
        plugin.logger.warning(
            "[OWG][normal] Missing folder, skipped: ${entry.name} key=${entry.key}"
        )
        continue
      }
      val generator =
          entry.generator
              .takeIf(String::isNotBlank)
              ?.substringBefore(':')
              ?.let(Bukkit.getPluginManager()::getPlugin)
      if (generator?.isEnabled == false) deferredGeneratorWorlds += entry.name else load(entry)
    }
  }

  fun loadDeferredGenerators() {
    deferredGeneratorWorlds.mapNotNull(worlds::get).forEach { load(it) }
    deferredGeneratorWorlds.clear()
  }

  fun load(
      entry: NormalWorld,
      create: Boolean = false,
      registering: Boolean = false,
  ): Boolean {
    if (entry.name in heightConfig().configuredWorldNames) return false
    Bukkit.getWorld(entry.key)?.let {
      if (it.name != entry.name) {
        plugin.logger.severe("[OWG][normal] World key already belongs to ${it.name}: ${entry.key}")
        return false
      }
    }
    Bukkit.getWorld(entry.name)?.let {
      if (it.key != entry.key || it.environment != entry.environment) {
        plugin.logger.severe("[OWG][normal] Loaded world conflicts with registry: ${entry.name}")
        return false
      }
      apply(entry, it)
      return true
    }
    if (!create && folder(entry.key)?.isDirectory != true) return false
    return try {
      val creator = WorldCreator.ofNameAndKey(entry.name, entry.key).environment(entry.environment)
      entry.generation.configure(creator, entry, create)
      val generator =
          entry.generator.takeIf(String::isNotBlank)?.let {
            WorldCreator.getGeneratorForName(entry.name, it, Bukkit.getConsoleSender())
          }
      if (registering && entry.generator.isNotBlank()) {
        requireNotNull(generator) { "生成器が使えません: ${entry.generator}" }
      }
      if (generator != null) creator.generator(generator)
      else if (entry.kind == "void") creator.generator(VoidGenerator(64))
      val world = Bukkit.createWorld(creator) ?: return false
      if (registering && !create) entry.pvp = world.getGameRuleValue(GameRules.PVP)
      apply(entry, world)
      plugin.logger.info("[OWG][normal] Loaded ${entry.name} key=${entry.key}")
      true
    } catch (e: Exception) {
      plugin.logger.log(Level.WARNING, "[OWG][normal] Failed to load ${entry.name}", e)
      if (registering && e is IllegalArgumentException) throw e
      false
    }
  }

  private fun adjustedSpawn(entry: NormalWorld, world: World): Location? {
    if (!entry.adjustSpawn || entry.spawn != null || entry.kind == "void") return null
    val spawn = world.spawnLocation
    if (isSafeSpawn(spawn)) return null
    val range = world.minHeight + 1 until world.maxHeight - 1
    // Prefer the closest safe height to the spawn chosen by the server.
    return range
        .sortedBy { kotlin.math.abs(it - spawn.blockY) }
        .asSequence()
        .map { y -> spawn.clone().apply { this.y = y.toDouble() } }
        .firstOrNull(::isSafeSpawn)
  }

  private fun isSafeSpawn(location: Location): Boolean {
    val feet = location.block
    val head = feet.getRelative(0, 1, 0)
    val floor = feet.getRelative(0, -1, 0)
    return feet.isPassable &&
        !feet.isLiquid &&
        feet.type != Material.FIRE &&
        head.isPassable &&
        !head.isLiquid &&
        head.type != Material.FIRE &&
        floor.type.isSolid
  }

  fun apply(entry: NormalWorld, world: World) {
    world.difficulty = entry.difficulty
    world.pvp = entry.pvp
    world.setSpawnFlags(entry.monsterSpawn, true)
    (entry.spawn?.location(world) ?: adjustedSpawn(entry, world))?.let(world::setSpawnLocation)
    applySpawnTicket(entry, world)
    entry.gameRules.forEach { (key, value) ->
      val rule = gameRule(key)
      val applied = rule != null && runCatching { setRule(world, rule, value) }.getOrDefault(false)
      if (!applied)
          plugin.logger.warning("[OWG][normal] Could not apply $key=$value to ${entry.name}")
    }
    if (!entry.allowWeather) {
      world.setStorm(false)
      world.isThundering = false
    }
    world.players.forEach { enforceWorldEntry(it, heightConfig().worlds[it.world.name], entry) }
  }

  fun applySpawnTicket(entry: NormalWorld, world: World) {
    // Recent Paper versions no longer implement World#setKeepSpawnInMemory.
    val spawn = world.spawnLocation
    val x = spawn.blockX shr 4
    val z = spawn.blockZ shr 4
    val tickets = world.pluginChunkTickets[plugin].orEmpty()
    tickets
        .filter { !entry.keepSpawnInMemory || it.x != x || it.z != z }
        .forEach { world.removePluginChunkTicket(it.x, it.z, plugin) }
    if (entry.keepSpawnInMemory && tickets.none { it.x == x && it.z == z }) {
      world.addPluginChunkTicket(x, z, plugin)
    }
  }

  fun spawn(world: World): Location =
      heightConfig().worlds[world.name]?.let { Location(world, 0.5, it.spawnY.toDouble(), 0.5) }
          ?: entry(world)?.spawn?.location(world)
          ?: world.spawnLocation
}
