package io.oyasai.worldgen.world

import io.oyasai.worldgen.config.parseWorldGameMode
import org.bukkit.Difficulty
import org.bukkit.WorldType
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.entity.SpawnCategory

internal val booleanProperties =
    setOf(
        "pvp",
        "allow-flight",
        "keep-spawn-in-memory",
        "auto-load",
        "hunger",
        "auto-heal",
        "bed-respawn",
        "anchor-respawn",
        "adjust-spawn",
        "allow-weather",
        "allow-advancement-grant",
        "hidden",
    )
internal val portalForms = listOf("all", "none", "nether", "end")
internal val worldProperties =
    booleanProperties +
        listOf("difficulty", "alias", "gamemode", "player-limit", "portal-form", "scale")

internal fun NormalWorld.setProperty(property: String, value: String) {
  fun invalid(): Nothing = throw IllegalArgumentException("$property の値が不正です: $value")
  fun boolean(): Boolean = value.lowercase().toBooleanStrictOrNull() ?: invalid()
  when (property) {
    "difficulty" ->
        difficulty = Difficulty.entries.firstOrNull { it.name.equals(value, true) } ?: invalid()
    "alias" -> alias = value.takeUnless { it.equals(name, true) }.orEmpty()
    "pvp" -> pvp = boolean()
    "allow-flight" -> allowFlight = boolean()
    "keep-spawn-in-memory" -> keepSpawnInMemory = boolean()
    "auto-load" -> autoLoad = boolean()
    "gamemode" ->
        gameMode =
            try {
              parseWorldGameMode(value)
            } catch (_: IllegalArgumentException) {
              invalid()
            }
    "hunger" -> hunger = boolean()
    "auto-heal" -> autoHeal = boolean()
    "bed-respawn" -> bedRespawn = boolean()
    "anchor-respawn" -> anchorRespawn = boolean()
    "adjust-spawn" -> adjustSpawn = boolean()
    "allow-weather" -> allowWeather = boolean()
    "allow-advancement-grant" -> allowAdvancementGrant = boolean()
    "hidden" -> hidden = boolean()
    "player-limit" -> playerLimit = value.toIntOrNull()?.takeIf { it >= -1 } ?: invalid()
    "portal-form" -> portalForm = value.lowercase().takeIf { it in portalForms } ?: invalid()
    "scale" -> scale = value.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: invalid()
    else -> throw IllegalArgumentException("不明な項目です: $property")
  }
}

internal fun NormalWorld.readProperties(section: ConfigurationSection) {
  for (property in worldProperties) {
    section.getString(property)?.let { setProperty(property, it) }
  }
  generation =
      WorldGeneration(
          type = section.getString("world-type")?.let { WorldType.valueOf(it.uppercase()) },
          seed = section.get("seed")?.toString()?.toLong(),
          structures = section.getBoolean("generate-structures", true),
          settings = section.getString("generator-settings").orEmpty(),
          biome = section.getString("biome").orEmpty(),
          bonusChest = section.getBoolean("generate-bonus-chest"),
      )
  spawnCategories =
      SpawnCategory.entries
          .filter { section.isBoolean("spawn-${it.name.lowercase()}") }
          .associateWith { section.getBoolean("spawn-${it.name.lowercase()}") }
  gameRules =
      section
          .getConfigurationSection("game-rules")
          ?.getValues(false)
          ?.mapValues { it.value.toString() }
          .orEmpty()
}

internal fun NormalWorld.writeProperties(section: ConfigurationSection) {
  mapOf(
          "difficulty" to difficulty.name.lowercase(),
          "pvp" to pvp,
          "allow-flight" to allowFlight,
          "alias" to alias.ifEmpty { null },
          "keep-spawn-in-memory" to keepSpawnInMemory,
          "auto-load" to autoLoad,
          "gamemode" to gameMode?.name?.lowercase(),
          "hunger" to hunger,
          "auto-heal" to autoHeal,
          "bed-respawn" to bedRespawn,
          "anchor-respawn" to anchorRespawn,
          "adjust-spawn" to adjustSpawn,
          "allow-weather" to allowWeather,
          "allow-advancement-grant" to allowAdvancementGrant,
          "hidden" to hidden,
          "player-limit" to playerLimit,
          "portal-form" to portalForm,
          "scale" to scale,
          "world-type" to generation.type?.name?.lowercase(),
          "seed" to generation.seed,
          "generate-structures" to generation.structures,
          "generator-settings" to generation.settings.ifEmpty { null },
          "biome" to generation.biome.ifEmpty { null },
          "generate-bonus-chest" to generation.bonusChest,
      )
      .forEach(section::set)
  SpawnCategory.entries.forEach { section.set("spawn-${it.name.lowercase()}", spawnCategories[it]) }
  section.set("game-rules", null)
  if (gameRules.isNotEmpty()) section.createSection("game-rules", gameRules)
}
