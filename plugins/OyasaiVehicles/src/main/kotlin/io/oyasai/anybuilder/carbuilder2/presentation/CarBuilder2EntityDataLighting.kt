package io.oyasai.anybuilder.carbuilder2.presentation

import io.oyasai.VehicleMenuCommand
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2DisplayType
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityType
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import io.oyasai.anybuilder.runtime.EntityRuntime
import io.oyasai.toolbox.ControlKey
import io.oyasai.toolbox.Tools
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.block.data.type.Light
import org.bukkit.boss.BarColor
import org.bukkit.entity.Display.Brightness
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.Quaternionf

fun CarBuilder2EntityData.updateBarImpl(slipstream: Boolean) {
  val speedKmH = (this.vehicle.speed.z * 100.0).roundToInt()
  val leftWinker = if (this.winkerSwitch.first) "§e◀" else ""
  val rightWinker = if (this.winkerSwitch.second) "§e▶" else ""

  if (this.vehicle.nowGear == 0) {
    this.bossBar.progress = max(this.bossBar.progress * 0.975, 0.1)
    val barColorVal =
        if (this.vehicle.speed.z > 0.0) (if (slipstream) BarColor.YELLOW else BarColor.GREEN)
        else BarColor.RED
    this.bossBar.color = barColorVal
    val title = "$leftWinker| §r§lN速 $speedKmH§r§akm/h §r|$rightWinker"
    this.bossBar.setTitle(Tools.color(title))
  } else {
    var progress =
        this.vehicle.speed.z /
            (if (this.vehicle.nowGear > 0) this.vehicle.gearSpeedList[this.vehicle.nowGear]
            else this.vehicle.speedLimit0 * 0.33)
    progress = progress.coerceIn(-1.0, 1.0)

    val gearStr = if (this.vehicle.nowGear == -1) "R" else this.vehicle.nowGear.toString()
    var cruiseStr = ""

    if (abs(progress) <= 0.1) {
      progress = abs(progress)
      this.bossBar.color = BarColor.WHITE
      val title = "$leftWinker| &r&l${gearStr}速 $speedKmH km/h &r|$rightWinker"
      this.bossBar.setTitle(Tools.color(title))
    } else {
      val isReverse = progress < 0
      progress = abs(progress)

      if (isReverse) {
        this.bossBar.color = BarColor.RED
        val title = "$leftWinker| &r&lR速 &c$speedKmH&r&ckm/h &r|$rightWinker"
        this.bossBar.setTitle(Tools.color(title))
      } else {
        val barColorVal =
            when {
              slipstream -> BarColor.YELLOW
              this.vehicle.cruiseMode -> {
                cruiseStr = " &9[CL ${(this.vehicle.cruiseSpeed * 100.0).roundToInt()}km/h]&r"
                BarColor.BLUE
              }
              progress >= 0.925 -> BarColor.RED
              else -> BarColor.GREEN
            }
        this.bossBar.color = barColorVal
        val title = "$leftWinker| &r&l${gearStr}速 &a$speedKmH&r&akm/h$cruiseStr &r|$rightWinker"
        this.bossBar.setTitle(Tools.color(title))
      }
    }
    this.bossBar.progress = progress
  }
}

private fun CarBuilder2EntityData.setBrightness(type: CarBuilder2DisplayType, value: Brightness) {
  if (EntityRuntime.optimized && renderState.brightness[type] == value) return
  displayTypeList[type]?.forEach { it.brightness = value }
  renderState.brightness[type] = value
}

fun CarBuilder2EntityData.bodyLightTaskImpl(slot: Int, wasd: ControlKey?) {
  val block = this.bodyArmorStands[0].eyeLocation.block
  val skyLight = block.lightFromSky.toInt()
  val blockLight = min(8, block.lightFromBlocks.toInt())
  val brightness = Brightness(blockLight, skyLight)

  if (!VehicleMenuCommand.eventMode) {
    for ((type, map) in display) {
      val firstDisplay = map.values.firstOrNull()?.firstOrNull() ?: continue
      if (firstDisplay.brightness == brightness) continue
      val parts = renderState.ambient[type] ?: continue
      if (EntityRuntime.optimized && parts.firstOrNull()?.brightness == brightness) continue
      for (part in parts) part.brightness = brightness
    }
  }

  if (slot == 3) {
    this.lightSwitch = !this.lightSwitch
  }

  val lightBrightness = if (this.lightSwitch) Brightness(15, 15) else brightness
  setBrightness(CarBuilder2DisplayType.LightBlock, lightBrightness)

  this.retractableTask(this.lightSwitch)

  val time = this.bodyArmorStands[0].world.time
  val isNight = time in 12500..23500
  val brakeBaseLight = if (skyLight > 8 && !isNight && !this.lightSwitch) 3 else 6
  val brakeSkyLight = min(6, skyLight)

  val isBraking = wasd == ControlKey.S || wasd == ControlKey.SA || wasd == ControlKey.SD
  val brakeBrightness =
      if (isBraking) Brightness(15, 15)
      else {
        if (this.lightSwitch) Brightness(brakeBaseLight, 6)
        else Brightness(brakeBaseLight, brakeSkyLight)
      }
  setBrightness(CarBuilder2DisplayType.BrakeBlock, brakeBrightness)

  when (slot) {
    -4 -> this.winkerSwitch = !this.winkerSwitch.first to false
    -3 ->
        this.winkerSwitch =
            if (this.winkerSwitch.first && this.winkerSwitch.second) false to false
            else true to true
    -2 -> this.winkerSwitch = false to !this.winkerSwitch.second
  }

  this.winkerCount = (this.winkerCount + 1) % 16
  val winkerOffBrightness = Brightness(brakeBaseLight, brakeSkyLight)
  val winkerOnBrightness = Brightness(15, 15)

  val leftOn = this.winkerSwitch.first && this.winkerCount >= 8
  val rightOn = this.winkerSwitch.second && this.winkerCount >= 8

  setBrightness(
      CarBuilder2DisplayType.WinkerLeft,
      if (leftOn) winkerOnBrightness else winkerOffBrightness,
  )
  setBrightness(
      CarBuilder2DisplayType.WinkerRight,
      if (rightOn) winkerOnBrightness else winkerOffBrightness,
  )

  if ((this.winkerSwitch.first || this.winkerSwitch.second)) {
    val world = this.bodyArmorStands[0].world
    val loc = this.bodyArmorStands[0].location
    if (this.winkerCount == 0) world.playSound(loc, Sound.BLOCK_TRIPWIRE_CLICK_OFF, 1.0f, 0.75f)
    if (this.winkerCount == 8) world.playSound(loc, Sound.BLOCK_TRIPWIRE_CLICK_ON, 1.0f, 1.25f)
  }
}

fun CarBuilder2EntityData.retractableTaskImpl(switch: Boolean) {
  val config = baseData.config.renderSettings
  val maxAngle = config.lightAngle

  if (switch) {
    this.headlightAngle = max(this.headlightAngle - 2.25f, 0f)
  } else {
    this.headlightAngle = min(this.headlightAngle + 2.25f, maxAngle)
  }

  applyLampPose()
}

internal fun CarBuilder2EntityData.applyLampPose() {
  val config = baseData.config.renderSettings
  val headlightMap = display[CarBuilder2EntityType.HeadLight] ?: return
  if (headlightMap.isEmpty()) return
  val bodyOffset = config.bodyOffset
  val rotateOffset = config.pivot
  if (!renderState.updateLamps(setYaw, pitch, headlightAngle, bodyOffset, rotateOffset)) return
  val angleRad = Math.toRadians(this.headlightAngle.toDouble())
  val rotation =
      Quaternionf()
          .rotateY(Math.toRadians(this.setYaw.toDouble()).toFloat())
          .rotateX(angleRad.toFloat())

  val headlightDef = this.displayDef[CarBuilder2EntityType.HeadLight] ?: return

  for ((offset, displays) in headlightMap) {
    for (display in displays) {
      val defTrans = headlightDef[display] ?: continue
      val translation =
          Vector(
              defTrans.translation.x.toDouble(),
              defTrans.translation.y.toDouble(),
              defTrans.translation.z.toDouble(),
          )

      EntityRuntime.applyTransformation(
          display,
          Transformation(
              translation
                  .add(rotateOffset)
                  .rotateAroundX(angleRad)
                  .subtract(rotateOffset)
                  .add(offset.second)
                  .add(bodyOffset)
                  .toVector3f()
                  .rotateX(Math.toRadians(this.pitch.toDouble()).toFloat())
                  .rotateY(Math.toRadians(this.setYaw.toDouble()).toFloat())
                  .add(0f, BuilderSpawnSupport.DISPLAY_PIVOT_Y_OFFSET, 0f),
              rotation,
              if (EntityRuntime.optimized) defTrans.scale else display.transformation.scale,
              defTrans.rightRotation,
          ),
      )
    }
  }
}

fun CarBuilder2EntityData.headLightTaskImpl(yaw: Float) {
  if (!lightSwitch && lightBlockList.isEmpty()) return
  val previous = lightBlockList.mapTo(mutableSetOf()) { it.block }
  if (!EntityRuntime.optimized) {
    for (block in previous) if (block.type == Material.LIGHT) block.setType(Material.AIR, false)
    previous.clear()
  }
  lightBlockList.clear()

  // 光源は通過できるので、障害物は毎回調べ、配置が変わった所だけ書く。
  fun illuminate(block: Block, level: Int) {
    if (previous.remove(block) && block.type == Material.LIGHT) {
      if ((block.blockData as Light).level == level) {
        lightBlockList.add(block.location)
        return
      }
    } else if (block.type != Material.AIR) return
    block.setBlockData(Material.LIGHT.createBlockData { (it as Light).level = level }, false)
    lightBlockList.add(block.location)
  }

  if (lightSwitch) {
    val origin = bodyArmorStands[0].location
    val skyLight = origin.clone().add(0.0, 0.5, 0.0).block.lightFromSky.toInt()
    if (skyLight <= 8 || bodyArmorStands[0].world.time in 12500..23500) {
      val yawRad = Math.toRadians(-yaw.toDouble())
      for (x in -1..1) {
        val current = origin.clone().add(Vector(x.toDouble(), 1.03, 0.0).rotateAroundY(yawRad))
        val forward = Vector(x * 0.25, 0.0, 1.0).rotateAroundY(yawRad)
        var count = 0
        while (current.add(forward).block.isPassable) {
          count++
          if (count == 15) illuminate(current.block, 15)
          if (count > 25) break
        }
        if (count > 1) illuminate(current.subtract(forward).block, count.coerceIn(8, 15))
      }
    }
  }
  for (block in previous) if (block.type == Material.LIGHT) block.setType(Material.AIR, false)
}
