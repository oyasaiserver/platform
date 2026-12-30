package io.oyasai.directstate.whisk

import org.bukkit.configuration.ConfigurationSection

// config.yml の whisk: 設定
internal data class WhiskConfig(
    val previewMaxEntities: Int = 1700,
    val previewFullCaptureLimit: Long = 262_144L,
    val previewMaxRawBoxes: Int = 65_536,
    val previewViewRange: Float = 4.0f,
    val magicDefaultRadius: Int = 3,
    val magicMaxRadius: Int = 100,
    val magicMaxBlocks: Int = 262_144,
    val maxRaycastRange: Double = 64.0,
    val defaultBigStep: Int = 5,
    val maxBigStep: Int = 64,
    val extrudeDefaultRadius: Int = 16,
    val extrudeMaxRadius: Int = 64,
    val scaleMaxVolume: Long = 1_000_000L,
) {
  companion object {
    fun fromSection(section: ConfigurationSection?): WhiskConfig {
      if (section == null) return WhiskConfig()

      val maxEntities = maxOf(16, section.getInt("preview.max-entities", 1700))
      val fullCapture = maxOf(4096L, section.getLong("preview.full-capture-limit", 262_144L))
      val maxRaw = maxOf(maxEntities, section.getInt("preview.max-raw-boxes", 65_536))
      val viewRange = maxOf(0.5, section.getDouble("preview.view-range", 4.0)).toFloat()

      val magicMaxRad = maxOf(1, section.getInt("magic-select.max-radius", 100))
      val magicDefRad = section.getInt("magic-select.default-radius", 3).coerceIn(1, magicMaxRad)
      val magicMaxBlk = maxOf(1, section.getInt("magic-select.max-blocks", 262_144))

      val rayRange = maxOf(5.0, section.getDouble("controls.max-raycast-range", 64.0))
      val maxStep = maxOf(1, section.getInt("controls.max-big-step", 64))
      val defStep = minOf(maxStep, section.getInt("controls.default-big-step", 5))

      val extrudeMaxRad = maxOf(1, section.getInt("extrude.max-radius", 64))
      val extrudeDefRad = section.getInt("extrude.default-radius", 16).coerceIn(1, extrudeMaxRad)
      val scaleMaxVol = maxOf(4096L, section.getLong("scale.max-volume", 1_000_000L))

      return WhiskConfig(
          previewMaxEntities = maxEntities,
          previewFullCaptureLimit = fullCapture,
          previewMaxRawBoxes = maxRaw,
          previewViewRange = viewRange,
          magicDefaultRadius = magicDefRad,
          magicMaxRadius = magicMaxRad,
          magicMaxBlocks = magicMaxBlk,
          maxRaycastRange = rayRange,
          defaultBigStep = defStep,
          maxBigStep = maxStep,
          extrudeDefaultRadius = extrudeDefRad,
          extrudeMaxRadius = extrudeMaxRad,
          scaleMaxVolume = scaleMaxVol,
      )
    }
  }
}
