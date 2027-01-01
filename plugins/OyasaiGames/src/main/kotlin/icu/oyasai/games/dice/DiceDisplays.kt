package icu.oyasai.games.dice

import icu.oyasai.games.dice.DiceInstance.Companion.DICE_SCALE
import icu.oyasai.games.dice.DiceInstance.Companion.DICE_Y_OFFSET
import icu.oyasai.games.dice.DiceInstance.Companion.HOLO_Y_OFFSET
import net.kyori.adventure.text.Component
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.TextDisplay
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.AxisAngle4f
import org.joml.Quaternionf
import org.joml.Vector3f

/** 持ち主の UUID を表示用エンティティに記録する。 */
internal fun DiceInstance.tagOwner(entity: Entity) {
  entity.persistentDataContainer.set(ownerKey, PersistentDataType.STRING, ownerUuid.toString())
}

/** 本体ブロックを [rotation] の向きで表示する変形。 */
internal fun cubeTransformation(rotation: Quaternionf) =
    Transformation(
        Vector3f(0f, DICE_Y_OFFSET, 0f),
        rotation,
        Vector3f(DICE_SCALE, DICE_SCALE, DICE_SCALE),
        Quaternionf(),
    )

/** 統合版用アイテムを現在位置に合わせ、慣性を消す。 */
internal fun DiceInstance.holdBedrockItem() {
  val item = bedrockItem ?: return
  if (!item.isValid) return
  item.teleport(currentLocation)
  item.velocity = Vector(0.0, 0.0, 0.0)
}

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
        tagOwner(entity)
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

private fun DiceInstance.configureTextDisplay(entity: TextDisplay, text: Component) {
  entity.text(text)
  entity.billboard = Display.Billboard.CENTER
  entity.isSeeThrough = false
  entity.isShadowed = true
  entity.backgroundColor = org.bukkit.Color.fromARGB(160, 0, 0, 0)
  entity.isPersistent = false
  tagOwner(entity)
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

private fun applyHologramFloatingAnimation(display: TextDisplay?) {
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
