package io.oyasai.anybuilder.carbuilder2.presentation

import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityType
import io.oyasai.anybuilder.common.playVehicleStepSounds
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import io.oyasai.anybuilder.runtime.EntityRuntime
import io.oyasai.toolbox.ControlKey
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.bukkit.Sound
import org.bukkit.SoundCategory
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Quaternionf
import org.joml.Vector3f

fun CarBuilder2EntityData.wheelTaskImpl(speed: Double, handleAngle: Float?) {
  val bodyOffset = baseData.config.renderSettings.bodyOffset
  lastSteering = handleAngle
  this.wheelRPM += speed * 62.8
  this.wheelRPM %= 360.0
  val rpmRad = Math.toRadians(this.wheelRPM)
  val haRad = Math.toRadians(-(handleAngle?.toDouble() ?: 0.0) * (if (this.realMode) 1.0 else 6.3))

  val update = renderState.updateWheels(setYaw, rpmRad, haRad, bodyOffset)
  if (update == WheelUpdate.NONE) return
  val yawRad = Math.toRadians(setYaw.toDouble()).toFloat()
  val local = WheelRotation(rpmRad, haRad)
  val world = PartRotation(0f, yawRad)
  val wheelRotation =
      Quaternionf(AxisAngle4f(haRad.toFloat(), 0f, 1f, 0f))
          .rotateY(yawRad)
          .rotateX(rpmRad.toFloat())
  val wheelRotationSimple = Quaternionf().rotateY(yawRad).rotateX(rpmRad.toFloat())

  fun updateWheelGroup(
      type: CarBuilder2EntityType,
      rotation: Quaternionf,
      rotationWithHa: Quaternionf,
  ) {
    val typeMap = this.display[type] ?: return
    val defMap = this.displayDef[type] ?: return

    for ((offset, displays) in typeMap) {
      val isFront = offset.second.z >= 0.0
      if (!isFront && update == WheelUpdate.FRONT) continue
      val currentRotation = if (isFront) rotationWithHa else rotation

      for (display in displays) {
        val defTrans = defMap[display] ?: continue
        val translation =
            local
                .rotate(defTrans.translation, isFront)
                .add(offset.second)
                .add(bodyOffset)
                .toVector3f()

        EntityRuntime.applyTransformation(
            display,
            Transformation(
                world.rotateY(translation).add(0f, BuilderSpawnSupport.DISPLAY_PIVOT_Y_OFFSET, 0f),
                if (defTrans.leftRotation.w == 1f) currentRotation
                else Quaternionf(currentRotation).mul(defTrans.leftRotation),
                if (EntityRuntime.optimized) defTrans.scale else display.transformation.scale,
                defTrans.rightRotation,
            ),
        )
      }
    }
  }

  updateWheelGroup(CarBuilder2EntityType.Wheel, wheelRotationSimple, wheelRotation)
  updateWheelGroup(CarBuilder2EntityType.Wheel2, wheelRotationSimple, wheelRotation)
}

fun CarBuilder2EntityData.setBodyRotateImpl(oldSpeed: Double) {
  val spring = baseData.config.renderSettings.spring
  val maxPitch = 0.04f * max(spring / 1.5f, 1.0f)
  this.bodyPitch += (this.vehicle.speed.z.toFloat() - oldSpeed.toFloat()) * spring
  this.bodyPitch *= 0.75f
  this.bodyPitch = this.bodyPitch.coerceIn(-maxPitch, maxPitch)
  if (abs(this.bodyPitch) < 5.0E-4f) this.bodyPitch = 0.0f

  this.pitch = -this.bodyPitch * 50.0f

  applyBodyPose()
}

internal fun CarBuilder2EntityData.applyBodyPose() {
  val bodyChanged = renderState.updateBody(setYaw, pitch)
  val bodyDef = displayDef[CarBuilder2EntityType.Body] ?: return
  val pivotY = BuilderSpawnSupport.DISPLAY_PIVOT_Y_OFFSET
  if (EntityRuntime.optimized) {
    // FIXED Display rotates around its origin via entity yaw/pitch (MoveEntity.Rot) and
    // interpolates smoothly via LinearInterpolationHandler. Large pack-less BlockDisplay bodies
    // (> 32 parts) throttle to 4-tick cadence with teleportDuration=4 (~4x less bandwidth & CPU),
    // while compact ItemDisplay bodies update every tick.
    val entityYaw = -setYaw
    val nonPackCount = bodyDef.size - (packItemDisplays.count { it in bodyDef })
    val throttleFallback = nonPackCount > CarRenderState.LARGE_BODY_THRESHOLD
    val flushFallback =
        if (throttleFallback) {
          renderState.shouldFlushFallbackBody(entityYaw, pitch, bodyChanged)
        } else {
          bodyChanged
        }
    if (!bodyChanged && !flushFallback && renderState.bodyUsesEntityRotation) return

    if (!renderState.bodyUsesEntityRotation) {
      val offset = bodyReOffset.toVector3f()
      for ((display, def) in bodyDef) {
        val isLargeFallback = throttleFallback && display !in packItemDisplays
        display.teleportDuration =
            if (isLargeFallback) CarRenderState.FALLBACK_ROTATION_CADENCE else 2
        display.transformation =
            Transformation(
                Vector3f(def.translation).add(offset).add(0f, pivotY, 0f),
                def.leftRotation,
                def.scale,
                def.rightRotation,
            )
        display.setRotation(entityYaw, pitch)
      }
      renderState.bodyUsesEntityRotation = true
    } else {
      for (display in bodyDef.keys) {
        val isLargeFallback = throttleFallback && display !in packItemDisplays
        if (isLargeFallback) {
          if (flushFallback) {
            if (display.teleportDuration != CarRenderState.FALLBACK_ROTATION_CADENCE) {
              display.teleportDuration = CarRenderState.FALLBACK_ROTATION_CADENCE
            }
            display.setRotation(entityYaw, pitch)
          }
        } else if (bodyChanged) {
          display.setRotation(entityYaw, pitch)
        }
      }
    }
    return
  }
  if (!bodyChanged) return
  renderState.bodyUsesEntityRotation = false
  val yawRad = Math.toRadians(setYaw.toDouble()).toFloat()
  val pitchRad = Math.toRadians(pitch.toDouble()).toFloat()
  val offset = bodyReOffset.toVector3f()
  val position = PartRotation(pitchRad, yawRad)
  val rotation = Quaternionf().rotationY(yawRad).rotateX(pitchRad)
  for ((display, def) in bodyDef) {
    display.setRotation(0.0f, 0.0f)
    EntityRuntime.applyTransformation(
        display,
        Transformation(
            position.rotate(Vector3f(def.translation).add(offset)).add(0f, pivotY, 0f),
            rotation,
            def.scale,
            def.rightRotation,
        ),
    )
  }
}

fun CarBuilder2EntityData.soundTaskImpl(wasd: ControlKey?) {
  val world = this.bodyArmorStands[0].world
  val loc = this.bodyArmorStands[0].location
  val roadNoise = min(this.vehicle.speed.z * 0.66, 2.0).toFloat()
  world.playSound(
      loc,
      Sound.ENTITY_WARDEN_AMBIENT,
      SoundCategory.PLAYERS,
      roadNoise * 0.25f,
      0.5f + roadNoise * 0.18f,
  )

  val egSound = baseData.config.renderSettings.sound
  when (egSound) {
    "EV" -> {
      world.playSound(
          loc,
          Sound.BLOCK_AMETHYST_BLOCK_CHIME,
          SoundCategory.PLAYERS,
          this.bossBar.progress.toFloat() * 1.5f,
          0.5f + this.bossBar.progress.toFloat() * 1.5f,
      )
      return
    }
    "Turbo" -> {
      world.playSound(
          loc,
          Sound.ENTITY_BLAZE_SHOOT,
          SoundCategory.PLAYERS,
          this.bossBar.progress.toFloat() * 0.45f + 0.1f,
          0.5f + this.bossBar.progress.toFloat() * 0.7f,
      )
      world.playSound(
          loc,
          Sound.BLOCK_BARREL_CLOSE,
          SoundCategory.PLAYERS,
          this.bossBar.progress.toFloat() * 0.75f + 0.2f,
          0.5f + this.bossBar.progress.toFloat() * 0.4f,
      )

      if (wasd == ControlKey.W || wasd == ControlKey.WA || wasd == ControlKey.WD) {
        this.turboSwitch = true
        this.turboDouble = min(this.turboDouble + 0.03, 2.0)
        world.playSound(
            loc,
            Sound.BLOCK_FIRE_EXTINGUISH,
            SoundCategory.PLAYERS,
            this.turboDouble.toFloat() * 0.125f,
            0.5f + this.turboDouble.toFloat() * 0.35f,
        )

        if (this.vehicle.nowGear != this.turboSlotChange) {
          world.playSound(
              loc,
              Sound.ENTITY_ALLAY_DEATH,
              SoundCategory.PLAYERS,
              this.turboDouble.toFloat(),
              1.75f,
          )
          this.turboDouble *= 0.35
          this.turboSlotChange = this.vehicle.nowGear
        }
        return
      } else {
        if (this.turboSwitch) {
          world.playSound(
              loc,
              Sound.ENTITY_ALLAY_DEATH,
              SoundCategory.PLAYERS,
              this.turboDouble.toFloat(),
              1.75f,
          )
        }
        this.turboSwitch = false
        world.playSound(
            loc,
            Sound.BLOCK_FIRE_EXTINGUISH,
            SoundCategory.PLAYERS,
            this.turboDouble.toFloat() * 0.125f,
            0.5f + this.turboDouble.toFloat() * 0.35f,
        )
        this.turboDouble = if (this.turboDouble <= 0.1) 0.0 else this.turboDouble * 0.75
        return
      }
    }
    "Default2" -> {
      world.playSound(
          loc,
          Sound.ENTITY_BLAZE_SHOOT,
          SoundCategory.PLAYERS,
          this.bossBar.progress.toFloat() * 0.45f + 0.1f,
          0.5f + this.bossBar.progress.toFloat() * 0.7f,
      )
      world.playSound(
          loc,
          Sound.BLOCK_BARREL_CLOSE,
          SoundCategory.PLAYERS,
          this.bossBar.progress.toFloat() * 0.75f + 0.2f,
          0.5f + this.bossBar.progress.toFloat() * 0.4f,
      )
      return
    }
    "Default3" -> {
      world.playSound(
          loc,
          Sound.ENTITY_HORSE_ANGRY,
          SoundCategory.PLAYERS,
          this.bossBar.progress.toFloat() * 0.75f + 0.2f,
          0.8f + this.bossBar.progress.toFloat() * 1.2f,
      )
      world.playSound(
          loc,
          Sound.BLOCK_BARREL_CLOSE,
          SoundCategory.PLAYERS,
          this.bossBar.progress.toFloat() * 0.45f + 0.2f,
          0.5f + this.bossBar.progress.toFloat() * 0.4f,
      )
      return
    }
  }

  world.playSound(
      loc,
      Sound.ENTITY_COW_STEP,
      SoundCategory.PLAYERS,
      this.bossBar.progress.toFloat() * 1.3f + 0.2f,
      0.5f + this.bossBar.progress.toFloat() * 1.5f,
  )
  val speedPitchBase = min(this.vehicle.speed.z * 0.4, 0.5).toFloat()
  val speedVolumeBase = speedPitchBase * 0.4f
  val speedPitchRpm = min(this.vehicle.speed.z * 0.4, 1.0).toFloat()
  playVehicleStepSounds(world, loc, speedVolumeBase, speedPitchBase, speedPitchRpm)
}
