package io.oyasai.worldgen.config

import io.oyasai.worldgen.height.HeightSpec
import java.util.Locale
import java.util.logging.Logger
import org.bukkit.GameMode
import org.bukkit.World
import org.bukkit.configuration.file.FileConfiguration

data class OwgWorldConfig(
    val name: String,
    val kind: OwgWorldKind,
    val heightSpec: HeightSpec,
    val spawnY: Int,
    /** null: do not change the entering player's mode. */
    val gameMode: GameMode?,
    val allowFlight: Boolean,
)

/** Value that clears a world's game mode so entering players keep their own mode. */
internal const val NO_GAME_MODE = "none"

internal val worldGameModeValues =
    GameMode.entries.map { it.name.lowercase(Locale.ROOT) } + NO_GAME_MODE

/**
 * Parses a world game mode setting. [NO_GAME_MODE] returns null (keep the player's mode).
 *
 * @throws IllegalArgumentException when the value is not a game mode.
 */
internal fun parseWorldGameMode(value: String): GameMode? =
    if (value.equals(NO_GAME_MODE, true)) null
    else
        GameMode.entries.firstOrNull { it.name.equals(value, true) }
            ?: throw IllegalArgumentException("不明なゲームモードです: $value")

internal val editableHeightProperties = listOf("gamemode", "allow-flight", "spawn-y")

internal fun OwgWorldConfig.withProperty(property: String, value: String): OwgWorldConfig =
    when (property) {
      "gamemode" -> copy(gameMode = parseWorldGameMode(value))
      "allow-flight" ->
          copy(
              allowFlight =
                  value.lowercase().toBooleanStrictOrNull()
                      ?: throw IllegalArgumentException("allow-flight は true または false を指定してください")
          )
      "spawn-y" -> {
        val range = heightSpec.minY until heightSpec.maxHeight
        val y = value.toIntOrNull()
        require(y != null && y in range) { "spawn-y は ${range.first}〜${range.last} の整数を指定してください" }
        copy(spawnY = y)
      }
      "min-y",
      "height",
      "logical-height",
      "generator" -> throw IllegalArgumentException("SSH で config.yml を編集して完全再起動してください")
      else -> throw IllegalArgumentException("不明な項目です: $property")
    }

enum class OwgWorldKind(
    val id: String,
    val environment: World.Environment,
) {
  VOID_END("void-end", World.Environment.THE_END),
  FLAT("flat", World.Environment.NORMAL);

  companion object {
    fun parse(value: String): OwgWorldKind? =
        when (value.trim().lowercase(Locale.ROOT)) {
          "void",
          "void-end" -> VOID_END
          "flat" -> FLAT
          else -> null
        }
  }
}

data class OwgConfig(
    val worlds: Map<String, OwgWorldConfig>,
    val selfTest: Boolean,
    val clearForceLoadedChunks: Boolean,
    val configuredWorldNames: Set<String>,
    val validationErrors: List<String>,
) {
  companion object {
    private val SAFE_WORLD_NAME = Regex("[A-Za-z0-9_.-]+")

    fun empty(): OwgConfig = OwgConfig(emptyMap(), true, false, emptySet(), emptyList())

    fun isSafeWorldName(worldName: String): Boolean = SAFE_WORLD_NAME.matches(worldName)

    fun defaultWorld(worldName: String, kind: OwgWorldKind): OwgWorldConfig =
        OwgWorldConfig(
            name = worldName,
            kind = kind,
            heightSpec = HeightSpec(0, 2032, 256),
            spawnY = 64,
            gameMode = null,
            allowFlight = true,
        )

    fun load(config: FileConfiguration, logger: Logger): OwgConfig {
      val worldsSection = config.getConfigurationSection("worlds")
      if (worldsSection == null) {
        val error = "'worlds' section is missing"
        logger.warning("[OWG][config] $error; no worlds will be loaded")
        return OwgConfig(
            emptyMap(),
            config.getBoolean("self-test", true),
            config.getBoolean("clear-force-loaded-chunks", false),
            emptySet(),
            listOf(error),
        )
      }

      val parsed = linkedMapOf<String, OwgWorldConfig>()
      val configuredNames = linkedSetOf<String>()
      val errors = mutableListOf<String>()
      for (worldName in worldsSection.getKeys(false).sorted()) {
        configuredNames += worldName
        val path = "worlds.$worldName"
        val section = config.getConfigurationSection(path)
        if (section == null) {
          val error = "$worldName: expected a configuration section"
          errors += error
          logger.warning("[OWG][config] Ignoring $error")
          continue
        }
        if (!isSafeWorldName(worldName)) {
          val error = "$worldName: unsafe world name"
          errors += error
          logger.warning("[OWG][config] Ignoring $error")
          continue
        }

        val generator = section.getString("generator", "void")!!.trim().lowercase(Locale.ROOT)
        val kind = OwgWorldKind.parse(generator)
        if (kind == null) {
          val reason = "unsupported generator '$generator'"
          errors += "$worldName: $reason"
          logger.warning("[OWG][config] Ignoring $worldName: $reason")
          continue
        }

        val minY = section.getInt("min-y", 0)
        val height = section.getInt("height", 0)
        val logicalHeight = section.getInt("logical-height", height)
        val maxHeight = minY.toLong() + height.toLong()
        val invalidReason =
            when {
              height <= 0 -> "height must be positive"
              minY % 16 != 0 -> "min-y must be a multiple of 16"
              height % 16 != 0 -> "height must be a multiple of 16"
              maxHeight > 2032L -> "min-y + height must be <= 2032 (was $maxHeight)"
              maxHeight < -2032L -> "max height is below Minecraft's supported range"
              minY < -2032 -> "min-y must be >= -2032"
              logicalHeight <= 0 -> "logical-height must be positive"
              logicalHeight > height -> "logical-height must be <= height"
              else -> null
            }
        if (invalidReason != null) {
          errors += "$worldName: $invalidReason"
          logger.warning("[OWG][config] Ignoring $worldName: $invalidReason")
          continue
        }

        val spawnY = section.getInt("spawn-y", minY)
        if (spawnY !in minY until maxHeight.toInt()) {
          errors += "$worldName: spawn-y $spawnY is outside [$minY, $maxHeight)"
          logger.warning(
              "[OWG][config] Ignoring $worldName: spawn-y $spawnY is outside [$minY, $maxHeight)"
          )
          continue
        }

        val gameModeName = section.getString("gamemode")
        val gameMode =
            try {
              gameModeName?.let(::parseWorldGameMode)
            } catch (_: IllegalArgumentException) {
              errors += "$worldName: unknown gamemode '$gameModeName'"
              logger.warning("[OWG][config] Ignoring $worldName: unknown gamemode '$gameModeName'")
              continue
            }

        parsed[worldName] =
            OwgWorldConfig(
                name = worldName,
                kind = kind,
                heightSpec = HeightSpec(minY, height, logicalHeight),
                spawnY = spawnY,
                gameMode = gameMode,
                allowFlight = section.getBoolean("allow-flight", false),
            )
      }

      logger.info(
          "[OWG][config] Loaded ${parsed.size} valid world(s); errors=${errors.size}; " +
              "self-test=${config.getBoolean("self-test", true)}; " +
              "clear-force-loaded-chunks=${config.getBoolean("clear-force-loaded-chunks", false)}"
      )
      return OwgConfig(
          parsed,
          config.getBoolean("self-test", true),
          config.getBoolean("clear-force-loaded-chunks", false),
          configuredNames,
          errors,
      )
    }
  }
}
