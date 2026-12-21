package io.oyasai.directstate.fastbuild

import org.bukkit.configuration.ConfigurationSection

/** FastPlace・FastBreakのグローバル設定。 */
internal data class FastBuildConfig(
    val fastPlaceEnabled: Boolean = true,
    val fastPlaceCreativeOnly: Boolean = true,
    val fastPlaceInterpolationSteps: Int = 128,
    val fastPlacePlacedCooldownTicks: Int = 4,
    val fastPlaceRampUpTicks: Int = 0,
    val fastPlaceMovementExtrusion: Boolean = true,
    val fastPlaceMaxBlocksPerTick: Int = 24,
    val fastPlacePlaySound: Boolean = true,
    val fastBreakEnabled: Boolean = true,
    val fastBreakCreativeOnly: Boolean = true,
    val fastBreakRampUpTicks: Int = 10,
    val fastBreakInterpolationSteps: Int = 128,
    val fastBreakMaxBlocksPerTick: Int = 24,
    val fastBreakPlaySound: Boolean = true,
    val fastBreakPlayParticles: Boolean = true,
) {
  companion object {
    fun fromSections(
        place: ConfigurationSection?,
        `break`: ConfigurationSection?,
    ): FastBuildConfig =
        FastBuildConfig(
            fastPlaceEnabled = place?.getBoolean("enabled", true) ?: true,
            fastPlaceCreativeOnly = place?.getBoolean("creative-only", true) ?: true,
            fastPlaceInterpolationSteps =
                (place?.getInt("interpolation-steps", 128) ?: 128).coerceIn(8, 128),
            fastPlacePlacedCooldownTicks =
                (place?.getInt("placed-block-cooldown-ticks", 4) ?: 4).coerceAtLeast(1),
            fastPlaceRampUpTicks = (place?.getInt("ramp-up-ticks", 0) ?: 0).coerceAtLeast(0),
            fastPlaceMovementExtrusion = place?.getBoolean("movement-extrusion", true) ?: true,
            fastPlaceMaxBlocksPerTick =
                (place?.getInt("max-blocks-per-tick", 24) ?: 24).coerceAtLeast(1),
            fastPlacePlaySound = place?.getBoolean("play-sound", true) ?: true,
            fastBreakEnabled = `break`?.getBoolean("enabled", true) ?: true,
            fastBreakCreativeOnly = `break`?.getBoolean("creative-only", true) ?: true,
            fastBreakRampUpTicks = (`break`?.getInt("ramp-up-ticks", 10) ?: 10).coerceAtLeast(0),
            fastBreakInterpolationSteps =
                (`break`?.getInt("interpolation-steps", 128) ?: 128).coerceIn(8, 128),
            fastBreakMaxBlocksPerTick =
                (`break`?.getInt("max-blocks-per-tick", 24) ?: 24).coerceAtLeast(1),
            fastBreakPlaySound = `break`?.getBoolean("play-sound", true) ?: true,
            fastBreakPlayParticles = `break`?.getBoolean("play-particles", true) ?: true,
        )
  }
}
