package icu.oyasai.games.dice

import icu.oyasai.games.dice.DiceInstance.Companion.HOLO_Y_OFFSET
import net.kyori.adventure.text.Component
import org.bukkit.entity.Display
import org.bukkit.entity.Interaction
import org.bukkit.entity.TextDisplay
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Vector3f

internal fun DiceInstance.spawnInteraction() {
  val world = currentLocation.world ?: return
  // サイコロの周囲1ブロック四方のゆったりしたクリック判定
  val interLoc = currentLocation.clone().subtract(0.0, 0.2, 0.0)
  val inter =
      world.spawn(interLoc, Interaction::class.java) { entity ->
        entity.interactionWidth = 1.4f
        entity.interactionHeight = 1.3f
        entity.isResponsive = true
        entity.isPersistent = false
        entity.persistentDataContainer.set(
            ownerKey,
            PersistentDataType.STRING,
            ownerUuid.toString(),
        )
      }
  this.interactionEntity = inter
}

internal fun DiceInstance.spawnHologram() {
  val world = currentLocation.world ?: return
  val holoLoc = currentLocation.clone().add(0.0, HOLO_Y_OFFSET, 0.0)

  val textJava = DiceDisplayFormatter.formatSingleDiceJava(mode, resultEye)
  val textBedrock = DiceDisplayFormatter.formatSingleDiceBedrock(mode, resultEye)

  val displayJava =
      world.spawn(holoLoc, TextDisplay::class.java) { entity ->
        configureTextDisplay(entity, textJava)
      }
  val displayBedrock =
      world.spawn(holoLoc, TextDisplay::class.java) { entity ->
        configureTextDisplay(entity, textBedrock)
      }

  this.textDisplayJava = displayJava
  this.textDisplayBedrock = displayBedrock

  BedrockSupport.separateHologramVisibility(plugin, displayJava, displayBedrock)

  // 1tick後に元の位置へふわっと上昇させる
  plugin.server.scheduler.runTaskLater(
      plugin,
      Runnable {
        applyHologramFloatingAnimation(displayJava)
        applyHologramFloatingAnimation(displayBedrock)
      },
      1L,
  )
}

internal fun DiceInstance.configureTextDisplay(entity: TextDisplay, text: Component) {
  entity.text(text)
  entity.billboard = Display.Billboard.CENTER
  entity.isSeeThrough = false
  entity.isShadowed = true
  entity.backgroundColor = org.bukkit.Color.fromARGB(160, 0, 0, 0)
  entity.isPersistent = false
  entity.persistentDataContainer.set(
      ownerKey,
      PersistentDataType.STRING,
      ownerUuid.toString(),
  )
  entity.transformation =
      Transformation(
          Vector3f(0f, -0.1f, 0f),
          AxisAngle4f(0f, 0f, 1f, 0f),
          Vector3f(0.85f, 0.85f, 0.85f),
          AxisAngle4f(0f, 0f, 1f, 0f),
      )
  entity.interpolationDuration = 10
  entity.interpolationDelay = 0
}

internal fun DiceInstance.applyHologramFloatingAnimation(display: TextDisplay?) {
  if (display != null && display.isValid) {
    display.transformation =
        Transformation(
            Vector3f(0f, 0f, 0f),
            AxisAngle4f(0f, 0f, 1f, 0f),
            Vector3f(1.0f, 1.0f, 1.0f),
            AxisAngle4f(0f, 0f, 1f, 0f),
        )
  }
}
