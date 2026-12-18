package io.oyasai.directstate.fastbuild

import org.bukkit.configuration.ConfigurationSection

/** FastPlace・FastBreakのグローバル設定。 */
internal data class FastBuildConfig(
    val fastPlaceEnabled: Boolean = true,
    val fastPlaceCreativeOnly: Boolean = false,
    val fastPlaceInterpolationSteps: Int = 64,
    val fastPlacePlacedCooldownTicks: Int = 3,
    val fastPlaceRampUpTicks: Int = 10,
    val fastPlaceMovementExtrusion: Boolean = true,
    val fastPlaceMaxBlocksPerTick: Int = 24,
    val fastPlacePlaySound: Boolean = true,
    val fastBreakEnabled: Boolean = true,
    val fastBreakCreativeOnly: Boolean = true,
    val fastBreakRampUpTicks: Int = 10,
    val fastBreakInterpolationSteps: Int = 64,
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
            fastPlaceCreativeOnly = place?.getBoolean("creative-only", false) ?: false,
            fastPlaceInterpolationSteps =
                (place?.getInt("interpolation-steps", 64) ?: 64).coerceIn(8, 128),
            fastPlacePlacedCooldownTicks =
                (place?.getInt("placed-block-cooldown-ticks", 3) ?: 3).coerceAtLeast(1),
            fastPlaceMovementExtrusion = place?.getBoolean("movement-extrusion", true) ?: true,
            fastPlaceMaxBlocksPerTick =
                (place?.getInt("max-blocks-per-tick", 24) ?: 24).coerceAtLeast(1),
            fastPlacePlaySound = place?.getBoolean("play-sound", true) ?: true,
            fastBreakEnabled = `break`?.getBoolean("enabled", true) ?: true,
            fastBreakCreativeOnly = `break`?.getBoolean("creative-only", true) ?: true,
            fastBreakRampUpTicks = (`break`?.getInt("ramp-up-ticks", 10) ?: 10).coerceAtLeast(0),
            fastBreakInterpolationSteps =
                (`break`?.getInt("interpolation-steps", 64) ?: 64).coerceIn(8, 128),
            fastBreakMaxBlocksPerTick =
                (`break`?.getInt("max-blocks-per-tick", 24) ?: 24).coerceAtLeast(1),
            fastBreakPlaySound = `break`?.getBoolean("play-sound", true) ?: true,
            fastBreakPlayParticles = `break`?.getBoolean("play-particles", true) ?: true,
        )
  }
}
