package me.ankokunsan.entityPose

import java.util.UUID
import me.ankokunsan.entityPose.EntityPose.Companion.GUI_KEY
import me.ankokunsan.entityPose.EntityPose.Companion.HORSE_COLOR_KEY
import me.ankokunsan.entityPose.EntityPose.Companion.HORSE_STYLE_KEY
import me.ankokunsan.entityPose.EntityPose.Companion.KAKUDO_KEY
import me.ankokunsan.entityPose.EntityPose.Companion.SIZE_KEY
import me.ankokunsan.entityPose.EntityPose.Companion.ZAHYO_KEY
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Tameable
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.persistence.PersistentDataType

enum class EntityPoseGuiType {
  SPAWN,
  SETTING,
  ALL_SETTING,
  WOLF,
  CAT,
  RABBIT,
  PARROT,
  HORSE_COLOR,
  HORSE_STYLE,
  KAKUDO,
  ZAHYO,
}

class EntityPoseGuiHolder(
    val type: EntityPoseGuiType,
    val targetEntityId: UUID? = null,
) : InventoryHolder {
  private lateinit var inv: Inventory

  fun bind(inventory: Inventory): Inventory {
    this.inv = inventory
    return inventory
  }

  override fun getInventory(): Inventory = inv
}

object ChooseGUi {
  fun openSpawnGUI(player: Player) {
    val holder = EntityPoseGuiHolder(EntityPoseGuiType.SPAWN)
    val inv =
        holder.bind(
            Bukkit.createInventory(
                holder,
                18,
                legacyComponent("§3エンティティスポーン"),
            )
        )
    val sarmorStandItem = ItemStack(Material.ARMOR_STAND)
    sarmorStandItem.itemMeta =
        sarmorStandItem.itemMeta!!.apply {
          displayName(guiItemComponent("§aアーマースタンド(腕あり)"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "SARMOR_STAND")
        }
    val armorStandItem = ItemStack(Material.ARMOR_STAND)
    armorStandItem.itemMeta =
        armorStandItem.itemMeta!!.apply {
          displayName(guiItemComponent("§aアーマースタンド(腕なし)"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "ARMOR_STAND")
        }
    val sminiStandItem = ItemStack(Material.ARMOR_STAND)
    sminiStandItem.itemMeta =
        sminiStandItem.itemMeta!!.apply {
          displayName(guiItemComponent("§aミニアーマースタンド(腕あり)"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "MINI_SARMOR_STAND")
        }
    val miniStandItem = ItemStack(Material.ARMOR_STAND)
    miniStandItem.itemMeta =
        miniStandItem.itemMeta!!.apply {
          displayName(guiItemComponent("§aミニアーマースタンド(腕なし)"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "MINI_ARMOR_STAND")
        }
    val woItem = ItemStack(Material.WOLF_SPAWN_EGG)
    woItem.itemMeta =
        woItem.itemMeta!!.apply {
          displayName(guiItemComponent("§aオオカミ"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "WOLF")
        }
    val miniwoItem = ItemStack(Material.WOLF_SPAWN_EGG)
    miniwoItem.itemMeta =
        miniwoItem.itemMeta!!.apply {
          displayName(guiItemComponent("§a子オオカミ"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "WOLF")
          persistentDataContainer.set(SIZE_KEY, PersistentDataType.STRING, "MINI")
        }
    val caItem = ItemStack(Material.CAT_SPAWN_EGG)
    caItem.itemMeta =
        caItem.itemMeta!!.apply {
          displayName(guiItemComponent("§aネコ"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "CAT")
        }
    val minicaItem = ItemStack(Material.CAT_SPAWN_EGG)
    minicaItem.itemMeta =
        minicaItem.itemMeta!!.apply {
          displayName(guiItemComponent("§a子ネコ"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "CAT")
          persistentDataContainer.set(SIZE_KEY, PersistentDataType.STRING, "MINI")
        }
    val rabItem = ItemStack(Material.RABBIT_SPAWN_EGG)
    rabItem.itemMeta =
        rabItem.itemMeta!!.apply {
          displayName(guiItemComponent("§aウサギ"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "RABBIT")
        }
    val parItem = ItemStack(Material.PARROT_SPAWN_EGG)
    parItem.itemMeta =
        parItem.itemMeta!!.apply {
          displayName(guiItemComponent("§aオウム"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "PARROT")
        }
    val horItem = ItemStack(Material.HORSE_SPAWN_EGG)
    horItem.itemMeta =
        horItem.itemMeta!!.apply {
          displayName(guiItemComponent("§a馬"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "HORSE")
        }
    val allItem = ItemStack(Material.ALLAY_SPAWN_EGG)
    allItem.itemMeta =
        allItem.itemMeta!!.apply {
          displayName(guiItemComponent("§aアレイ"))
          persistentDataContainer.set(GUI_KEY, PersistentDataType.STRING, "ALLAY")
        }
    inv.setItem(0, sarmorStandItem)
    inv.setItem(1, armorStandItem)
    inv.setItem(2, sminiStandItem)
    inv.setItem(3, miniStandItem)
    inv.setItem(4, woItem)
    inv.setItem(5, miniwoItem)
    inv.setItem(6, caItem)
    inv.setItem(7, minicaItem)
    inv.setItem(8, rabItem)
    inv.setItem(9, parItem)
    inv.setItem(10, horItem)
    inv.setItem(11, allItem)

    val filler = getFiller()
    (0 until inv.size).forEach { i -> if (inv.getItem(i) == null) inv.setItem(i, filler) }
    player.openInventory(inv)
  }

  fun openKakudoGUI(player: Player) {
    val holder = EntityPoseGuiHolder(EntityPoseGuiType.KAKUDO)
    val inv = holder.bind(Bukkit.createInventory(holder, 9, legacyComponent("§3角度の刻みを選択")))
    val kakudos =
        listOf(
            "§b1度ずつ" to 1.0,
            "§b5度ずつ" to 5.0,
            "§b8度ずつ" to 8.0,
            "§b12度ずつ" to 12.0,
            "§b15度ずつ" to 15.0,
            "§b22.5度ずつ" to 22.5,
            "§b40度ずつ" to 40.0,
            "§b45度ずつ" to 45.0,
        )
    kakudos.forEachIndexed { index, (name, value) ->
      val item =
          ItemStack(Material.COMPASS).apply {
            val meta = itemMeta ?: return@apply
            meta.displayName(guiItemComponent(name))
            meta.persistentDataContainer.set(KAKUDO_KEY, PersistentDataType.DOUBLE, value)
            itemMeta = meta
          }
      inv.setItem(index, item)
    }
    val filler = getFiller()
    (0 until inv.size).forEach { i -> if (inv.getItem(i) == null) inv.setItem(i, filler) }

    player.openInventory(inv)
    player.playSound(player, Sound.BLOCK_CHEST_OPEN, 1.0f, 2.0f)
  }

  fun openZahyoGUI(player: Player) {
    val holder = EntityPoseGuiHolder(EntityPoseGuiType.ZAHYO)
    val inv = holder.bind(Bukkit.createInventory(holder, 9, legacyComponent("§3一回あたりに動く座標の大きさを選択")))
    val zahyos =
        listOf(
            "§b0.1マスずつ" to 0.1, // Double型にする
            "§b0.25マスずつ" to 0.25,
            "§b0.5マスずつ" to 0.5,
            "§b1.0マスずつ" to 1.0,
        )

    zahyos.forEachIndexed { index, (name, value) ->
      val item =
          ItemStack(Material.SPECTRAL_ARROW).apply {
            val meta = itemMeta ?: return@apply
            meta.displayName(guiItemComponent(name))
            // INTEGER を DOUBLE に変更（小数を保存できるようにする）
            meta.persistentDataContainer.set(ZAHYO_KEY, PersistentDataType.DOUBLE, value)
            itemMeta = meta
          }
      inv.setItem(index, item)
    }
    val filler = getFiller()
    (0 until inv.size).forEach { i -> if (inv.getItem(i) == null) inv.setItem(i, filler) }

    player.openInventory(inv)
    player.playSound(player, Sound.BLOCK_CHEST_OPEN, 1.0f, 2.0f)
  }

  fun openSettingGUI(player: Player, target: Entity) {
    val holder = EntityPoseGuiHolder(EntityPoseGuiType.SETTING, target.uniqueId)
    val invs = holder.bind(Bukkit.createInventory(holder, 9, legacyComponent("§3エンティティの設定変更")))
    val living = target as? LivingEntity

    val damageItem =
        ItemStack(Material.DIAMOND_SWORD).apply {
          val meta = itemMeta ?: return@apply
          val hasKey =
              target.persistentDataContainer.has(EntityPose.INVINCIBLE, PersistentDataType.BYTE)
          val status = if (hasKey) "§aON" else "§cOFF"
          meta.displayName(guiItemComponent("§fダメージ無効: $status"))
          itemMeta = meta
        }
    val scaleItem1 =
        ItemStack(Material.POTION).apply { // LEGACYを消す
          val meta = itemMeta as? PotionMeta ?: return@apply
          meta.color = Color.YELLOW
          val scale = living?.getAttribute(Attribute.SCALE)?.baseValue ?: 1.0
          meta.displayName(guiItemComponent("§fスケール設定(大きくするほう): $scale"))
          itemMeta = meta
        }
    val scaleItem2 =
        ItemStack(Material.POTION).apply {
          val meta = itemMeta as? PotionMeta ?: return@apply
          meta.color = Color.YELLOW
          val scale = living?.getAttribute(Attribute.SCALE)?.baseValue ?: 1.0
          meta.displayName(guiItemComponent("§fスケール設定(小さくするほう): $scale"))
          itemMeta = meta
        }
    val invisibleItem =
        ItemStack(Material.POTION).apply {
          val meta = itemMeta as? PotionMeta ?: return@apply
          meta.color = Color.fromRGB(127, 131, 146)
          val status = living?.let { if (it.isInvisible) "§aON" else "§cOFF" }
          meta.displayName(guiItemComponent("§f透明: $status"))
          itemMeta = meta
        }
    val lockitem =
        ItemStack(Material.TRIAL_KEY).apply {
          val meta = itemMeta ?: return@apply
          val hasKey =
              target.persistentDataContainer.has(EntityPose.ARRANGELOCK, PersistentDataType.BYTE)
          val lockarrange = if (hasKey) "§aON" else "§cOFF"
          meta.displayName(guiItemComponent("§fアレンジのロック: $lockarrange"))
          itemMeta = meta
        }
    if (target is Tameable) {
      val tameItem =
          ItemStack(Material.BONE).apply {
            val meta = itemMeta ?: return@apply
            val status = if (target.isTamed) "§aON" else "§cOFF"
            meta.displayName(guiItemComponent("§f懐き状態: $status"))
            itemMeta = meta
          }
      invs.setItem(1, tameItem)
    } else if (target is ArmorStand) {
      val baseItem =
          ItemStack(Material.SMOOTH_STONE_SLAB).apply {
            val meta = itemMeta ?: return@apply
            val status = if (target.hasBasePlate()) "§aON" else "§cOFF"
            meta.displayName(guiItemComponent("§f底のプレート表示: $status"))
            itemMeta = meta
          }
      val gravityItem =
          ItemStack(Material.ANVIL).apply {
            val meta = itemMeta ?: return@apply
            val status = if (target.hasGravity()) "§aON" else "§cOFF"
            meta.displayName(guiItemComponent("§f重力: $status"))
            itemMeta = meta
          }
      val itemlockItem =
          ItemStack(Material.OMINOUS_TRIAL_KEY).apply {
            val meta = itemMeta ?: return@apply
            val hasKey =
                target.persistentDataContainer.has(EntityPose.ITEMLOCK, PersistentDataType.BYTE)
            val status = if (hasKey) "§aON" else "§cOFF"
            meta.displayName(guiItemComponent("§fアイテムのロック: $status"))
            itemMeta = meta
          }
      invs.setItem(1, gravityItem)
      invs.setItem(2, baseItem)
      invs.setItem(3, itemlockItem)
    }
    invs.setItem(0, damageItem)
    invs.setItem(5, invisibleItem)
    invs.setItem(6, scaleItem1)
    invs.setItem(7, scaleItem2)
    invs.setItem(8, lockitem)

    val filler = getFiller()
    for (i in 0 until invs.size) {
      if (invs.getItem(i) == null) invs.setItem(i, filler)
    }
    player.openInventory(invs)
  }

  fun openAllSettingGUI(player: Player, targets: List<Entity>, targetEntityId: UUID? = null) {
    val holder = EntityPoseGuiHolder(EntityPoseGuiType.ALL_SETTING, targetEntityId)
    val invs =
        holder.bind(Bukkit.createInventory(holder, 9, legacyComponent("§3範囲選択済みエンティティの設定変更")))

    val damageItem =
        ItemStack(Material.DIAMOND_SWORD).apply {
          val meta = itemMeta ?: return@apply
          val count = targets.count {
            it.persistentDataContainer.has(EntityPose.INVINCIBLE, PersistentDataType.BYTE)
          }
          meta.displayName(guiItemComponent("§fダメージ無効 ${count}/${targets.size}体ON"))
          itemMeta = meta
        }
    val scaleItem1 =
        ItemStack(Material.POTION).apply { // LEGACYを消す
          val meta = itemMeta as? PotionMeta ?: return@apply
          meta.color = Color.YELLOW
          meta.displayName(guiItemComponent("§fスケール設定(大きくするほう)"))
          val lorelist = mutableListOf<String>()
          lorelist.add("§7----- 現在のスケール一覧 -----")
          targets.take(10).forEach { target ->
            val scale = (target as? LivingEntity)?.getAttribute(Attribute.SCALE)?.baseValue ?: 1.0
            val typeName = target.type.name
            lorelist.add("§8-$typeName: §b${String.format("%.1f", scale)}")
          }
          if (targets.size > 10) {
            lorelist.add("§8...ほか ${targets.size - 10}体")
          }
          meta.lore(lorelist.map(::guiItemComponent))
          itemMeta = meta
        }
    val scaleItem2 =
        ItemStack(Material.POTION).apply {
          val meta = itemMeta as? PotionMeta ?: return@apply
          meta.color = Color.YELLOW
          meta.displayName(guiItemComponent("§fスケール設定(小さくするほう)"))
          val lorelist = mutableListOf<String>()
          lorelist.add("§7----- 現在のスケール一覧 -----")
          targets.take(10).forEach { target ->
            val scale = (target as? LivingEntity)?.getAttribute(Attribute.SCALE)?.baseValue ?: 1.0
            val typeName = target.type.name
            lorelist.add("§8-$typeName: §b${String.format("%.1f", scale)}")
          }
          if (targets.size > 10) {
            lorelist.add("§8...ほか ${targets.size - 10}体")
          }
          meta.lore(lorelist.map(::guiItemComponent))
          itemMeta = meta
        }
    val invisibleItem =
        ItemStack(Material.POTION).apply {
          val meta = itemMeta as? PotionMeta ?: return@apply
          meta.color = Color.fromRGB(127, 131, 146)
          val count = targets.filterIsInstance<LivingEntity>().count { it.isInvisible }
          meta.displayName(guiItemComponent("§f透明: ${count}/${targets.size}体ON"))
          itemMeta = meta
        }
    val lockitem =
        ItemStack(Material.TRIAL_KEY).apply {
          val meta = itemMeta ?: return@apply
          val count = targets.count {
            it.persistentDataContainer.has(EntityPose.ARRANGELOCK, PersistentDataType.BYTE)
          }
          meta.displayName(guiItemComponent("§fアレンジのロック ${count}/${targets.size}体ON"))
          itemMeta = meta
        }

    if (targets.all { it is ArmorStand }) {
      val baseItem =
          ItemStack(Material.SMOOTH_STONE_SLAB).apply {
            val meta = itemMeta ?: return@apply
            val count = targets.filterIsInstance<ArmorStand>().count { it.hasBasePlate() }
            meta.displayName(guiItemComponent("§f底のプレート表示: ${count}/${targets.size}体ON"))
            itemMeta = meta
          }
      val gravityItem =
          ItemStack(Material.ANVIL).apply {
            val meta = itemMeta ?: return@apply
            val count = targets.count { it.hasGravity() }
            meta.displayName(guiItemComponent("§f重力: ${count}/${targets.size}体ON"))
            itemMeta = meta
          }
      val itemlockItem =
          ItemStack(Material.OMINOUS_TRIAL_KEY).apply {
            val meta = itemMeta ?: return@apply
            val count = targets.count {
              it.persistentDataContainer.has(EntityPose.ITEMLOCK, PersistentDataType.BYTE)
            }
            meta.displayName(guiItemComponent("§fアイテムのロック: ${count}/${targets.size}体ON"))
            itemMeta = meta
          }
      invs.setItem(1, gravityItem)
      invs.setItem(2, baseItem)
      invs.setItem(3, itemlockItem)
    }
    invs.setItem(0, damageItem)
    invs.setItem(5, invisibleItem)
    invs.setItem(6, scaleItem1)
    invs.setItem(7, scaleItem2)
    invs.setItem(8, lockitem)
    val filler = getFiller()
    for (i in 0 until invs.size) {
      if (invs.getItem(i) == null) invs.setItem(i, filler)
    }
    player.openInventory(invs)
  }

  fun openHorseStyleGUI(player: Player, selectedColor: String) {
    val holder = EntityPoseGuiHolder(EntityPoseGuiType.HORSE_STYLE)
    val invs = holder.bind(Bukkit.createInventory(holder, 9, legacyComponent("§3馬模様選択")))

    val styles =
        listOf(
            "NONE" to "模様なし",
            "WHITE" to "足元が白",
            "WHITEFIELD" to "背中白斑",
            "WHITE_DOTS" to "白斑点",
            "BLACK_DOTS" to "黒斑点",
        )

    styles.forEachIndexed { index, (styleKey, displayName) ->
      val item =
          ItemStack(Material.HORSE_SPAWN_EGG).apply {
            itemMeta = itemMeta?.apply {
              displayName(guiItemComponent("§a$displayName"))
              // 1段階目で選んだ「色」と、この枠の「模様」を両方埋め込む
              persistentDataContainer.set(
                  HORSE_COLOR_KEY,
                  PersistentDataType.STRING,
                  selectedColor,
              )
              persistentDataContainer.set(HORSE_STYLE_KEY, PersistentDataType.STRING, styleKey)
            }
          }
      invs.setItem(index, item)
    }
    player.openInventory(invs)
  }
}
