package me.ankokunsan.entityPose.commands

import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import me.ankokunsan.entityPose.EntityCopyClick.Companion.clipboard
import me.ankokunsan.entityPose.EntityCopyData
import me.ankokunsan.entityPose.EntityPose
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.attribute.Attribute
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.entity.Ageable
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Cat
import org.bukkit.entity.Horse
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Parrot
import org.bukkit.entity.Player
import org.bukkit.entity.Rabbit
import org.bukkit.entity.Sittable
import org.bukkit.entity.Tameable
import org.bukkit.entity.Wolf
import org.bukkit.persistence.PersistentDataType

class EntityPaste : CommandExecutor {

  private fun applyVariant(entity: LivingEntity, variantStr: String?, styleStr: String?) {
    if (variantStr == null) return
    when (entity) {
      is Wolf -> {
        val key = NamespacedKey.fromString(variantStr)
        if (key != null) {
          entity.variant =
              RegistryAccess.registryAccess().getRegistry(RegistryKey.WOLF_VARIANT).get(key)
                  ?: entity.variant
        }
      }
      is Cat -> {
        val key = NamespacedKey.fromString(variantStr)
        if (key != null) {
          entity.catType =
              RegistryAccess.registryAccess().getRegistry(RegistryKey.CAT_VARIANT).get(key)
                  ?: entity.catType
        }
      }
      is Rabbit -> {
        try {
          entity.rabbitType = Rabbit.Type.valueOf(variantStr)
        } catch (_: Exception) {}
      }
      is Parrot -> {
        try {
          entity.variant = Parrot.Variant.valueOf(variantStr)
        } catch (_: Exception) {}
      }
      is Horse -> {
        try {
          entity.color = Horse.Color.valueOf(variantStr)

          if (styleStr != null) {
            entity.style = Horse.Style.valueOf(styleStr)
          }
        } catch (_: Exception) {}
      }
    }
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    val player = sender as? Player ?: return true
    if (!player.hasPermission("entitypose_arrange")) return true
    val uuid = player.uniqueId
    val snapshot1 = clipboard[uuid]
    if (snapshot1 == null) {
      player.sendMessage("§6[EntityPose] §cクリップボードが空です。先にコピーしてください")
      return true
    }
    val pasteMode = player.gameMode
    var skippedEquipment = false
    player.sendMessage("§6[EntityPose] §a${snapshot1.size}体のエンティティを貼り付けます")
    val loc = player.location.block.location
    val world = player.world
    snapshot1.forEach { data ->
      val spawnLoc = data.spawnLocation(loc)

      world.spawnEntity(spawnLoc, data.type).apply {
        setGravity(data.hasGravity)
        val container = this.persistentDataContainer

        if (this is LivingEntity) {
          setAI(false)
          container.set(EntityPose.DEATH_KEY, PersistentDataType.BYTE, 1.toByte())
          isSilent = true
          isInvisible = data.isInvisible
          this.getAttribute(Attribute.SCALE)?.baseValue = data.scale
          if (data.hanten) {
            customName(Component.text("Dinnerbone"))
            isCustomNameVisible = false
            val board = Bukkit.getScoreboardManager().mainScoreboard
            val team = board.getTeam("animal_things_hide_name")
            team?.addEntry(this.uniqueId.toString())
          }
          if (data.isInvincible) {
            container.set(EntityPose.INVINCIBLE, PersistentDataType.BYTE, 1.toByte())
          }
          if (data.isArrangeLocked) {
            container.set(EntityPose.ARRANGELOCK, PersistentDataType.BYTE, 1.toByte())
          }
          if (data.isItemLocked) {
            container.set(EntityPose.ITEMLOCK, PersistentDataType.BYTE, 1.toByte())
          }

          if (!pasteEquipment(data, pasteMode)) skippedEquipment = true
          applyVariant(this, data.variant, data.style)
          if (this is Ageable) {
            if (data.isMini) {
              setBaby()
              ageLock = true
            } else {
              setAdult()
            }
          }
          if (this is Sittable) {
            this.isSitting = data.isSitting
          }

          if (this is ArmorStand) restoreStand(data)
          if (this is Tameable) {
            isTamed = data.isTamed
          }
        }
      }
    }
    if (skippedEquipment) {
      player.sendMessage("§6[EntityPose] §eクリエイティブ以外では装備アイテムの複製はスキップされました")
    }
    player.sendMessage("§6[EntityPose] §a貼り付けが完了しました！")
    return true
  }
}

internal fun EntityCopyData.spawnLocation(origin: Location): Location {
  val spawnLoc = origin.clone().add(offset)
  spawnLoc.yaw = yaw
  spawnLoc.pitch = pitch
  return spawnLoc
}

/** False only when the game mode prevents copying non-empty equipment. */
internal fun LivingEntity.pasteEquipment(data: EntityCopyData, mode: GameMode): Boolean {
  if (data.equipment.isEmpty()) return true
  if (mode != GameMode.CREATIVE) return false
  data.equipment.forEach { (slot, item) -> equipment?.setItem(slot, item?.clone()) }
  return true
}

internal fun ArmorStand.restoreStand(data: EntityCopyData) {
  setBasePlate(data.hasBasePlate)
  isSmall = data.isSmall
  setArms(data.hasArms)

  data.headPose?.let { headPose = it }
  data.bodyPose?.let { bodyPose = it }
  data.leftArmPose?.let { leftArmPose = it }
  data.rightArmPose?.let { rightArmPose = it }
  data.leftLegPose?.let { leftLegPose = it }
  data.rightLegPose?.let { rightLegPose = it }
}
