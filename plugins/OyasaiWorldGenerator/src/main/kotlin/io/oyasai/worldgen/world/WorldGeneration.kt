package io.oyasai.worldgen.world

import com.google.gson.JsonParser
import io.papermc.paper.math.Position
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.World
import org.bukkit.WorldCreator
import org.bukkit.WorldType
import org.bukkit.block.Biome
import org.bukkit.generator.BiomeProvider
import org.bukkit.generator.WorldInfo

internal fun parseSpawn(values: List<String>): List<Double> {
  require(values.size == 3 || values.size in 4..5) { "座標は x y z [yaw] [pitch] で指定してください" }
  val numbers =
      values.map {
        it.toDoubleOrNull()?.takeIf { number -> number.isFinite() }
            ?: throw IllegalArgumentException("座標または向きが不正です: $it")
      }
  require(
      numbers.take(3).all { it in -30_000_000.0..30_000_000.0 } &&
          numbers.drop(3).all { it.toFloat().isFinite() }
  ) {
    "座標または向きが範囲外です"
  }
  return List(5) { numbers.getOrElse(it) { 0.0 } }
}

internal fun List<Double>.location(world: World): Location =
    Location(world, this[0], this[1], this[2], this[3].toFloat(), this[4].toFloat())

internal fun Location.spawnValues(): List<Double> =
    listOf(x, y, z, yaw.toDouble(), pitch.toDouble())

internal data class WorldGeneration(
    val type: WorldType? = null,
    val seed: Long? = null,
    val structures: Boolean = true,
    val settings: String = "",
    val biome: String = "",
    val bonusChest: Boolean = false,
) {
  fun configure(creator: WorldCreator, entry: NormalWorld, create: Boolean) {
    (type ?: WorldType.FLAT.takeIf { entry.kind == "flat" })?.let(creator::type)
    seed?.let(creator::seed)
    creator
        .generateStructures(structures)
        .generatorSettings(settings)
        .bonusChest(create && bonusChest)
    if (biome.isNotEmpty()) {
      val selected = NamespacedKey.fromString(biome)?.let(Registry.BIOME::get)
      requireNotNull(selected) { "不明なバイオームです: $biome" }
      creator.biomeProvider(SingleBiome(selected))
    }
    if (create)
        entry.spawn?.let {
          creator.forcedSpawnPosition(
              Position.fine(it[0], it[1], it[2]),
              it[3].toFloat(),
              it[4].toFloat(),
          )
        }
  }
}

internal class SingleBiome(private val biome: Biome) : BiomeProvider() {
  override fun getBiome(worldInfo: WorldInfo, x: Int, y: Int, z: Int): Biome = biome

  override fun getBiomes(worldInfo: WorldInfo): List<Biome> = listOf(biome)
}

internal val importOptions =
    setOf("--generator", "--generator-settings", "--biome", "--no-adjust-spawn")
internal val createOptions =
    importOptions +
        setOf(
            "--no-structures",
            "--world-type",
            "--seed",
            "--generate-bonus-chest",
            "--force-spawn-position",
            "--properties",
        )
internal val valuelessOptions =
    setOf("--no-structures", "--no-adjust-spawn", "--generate-bonus-chest")

internal fun parseWorldOptions(entry: NormalWorld, args: List<String>, create: Boolean) {
  val allowed = if (create) createOptions else importOptions
  val seen = mutableSetOf<String>()
  var generation = entry.generation
  var index = 0
  var properties: String? = null
  while (index < args.size) {
    val option = args[index++]
    require(option in allowed) { "不明なオプションです: $option" }
    require(seen.add(option)) { "オプションが重複しています: $option" }
    val value =
        if (option in valuelessOptions) ""
        else {
          val start = index
          while (index < args.size && !args[index].startsWith("--")) index++
          require(index > start) { "$option に値を指定してください" }
          args.subList(start, index).joinToString(" ")
        }
    when (option) {
      "--no-structures" -> generation = generation.copy(structures = false)
      "--no-adjust-spawn" -> entry.adjustSpawn = false
      "--generate-bonus-chest" -> generation = generation.copy(bonusChest = true)
      "--world-type" ->
          generation =
              generation.copy(
                  type =
                      WorldType.entries.firstOrNull {
                        it.name.equals(value, true) || it.name.replace("_", "").equals(value, true)
                      } ?: throw IllegalArgumentException("不明なワールドタイプです: $value")
              )
      "--seed" ->
          generation = generation.copy(seed = value.toLongOrNull() ?: value.hashCode().toLong())
      "--generator" -> entry.generator = value
      "--generator-settings" -> {
        require(runCatching { JsonParser.parseString(value).isJsonObject }.getOrDefault(false)) {
          "--generator-settings に JSON オブジェクトを指定してください"
        }
        generation = generation.copy(settings = value)
      }
      "--biome" -> {
        val key = NamespacedKey.fromString(value.lowercase())
        require(key != null && Registry.BIOME.get(key) != null) { "不明なバイオームです: $value" }
        generation = generation.copy(biome = key.toString())
      }
      "--force-spawn-position" -> {
        val parts = value.split(':')
        val coordinates = parts[0].split(',')
        require(coordinates.size == 3 && parts.size in listOf(1, 3)) {
          "--force-spawn-position は x,y,z[:pitch:yaw] で指定してください"
        }
        entry.spawn = parseSpawn(coordinates + parts.drop(1).reversed())
      }
      "--properties" -> properties = value
    }
  }
  entry.generation = generation
  properties?.split(',')?.forEach {
    val pair = it.split('=', limit = 2)
    require(pair.size == 2) { "--properties は 項目=値 をカンマ区切りで指定してください" }
    entry.setProperty(pair[0].trim().lowercase(), pair[1].trim())
  }
}
