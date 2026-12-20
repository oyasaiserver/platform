package com.github.srain3.sociallikes.gui

import com.github.srain3.sociallikes.CustomYaml
import com.github.srain3.sociallikes.Events
import com.github.srain3.sociallikes.Tools
import com.github.srain3.sociallikes.Tools.addText
import com.github.srain3.sociallikes.Tools.allFlag
import com.github.srain3.sociallikes.Tools.color
import com.github.srain3.sociallikes.Tools.economy
import com.github.srain3.sociallikes.Tools.plugin
import com.github.srain3.sociallikes.datas.Data
import com.github.srain3.sociallikes.datas.SLData
import com.github.srain3.sociallikes.discord.SLDiscord
import com.github.stefvanschie.inventoryframework.gui.GuiItem
import com.github.stefvanschie.inventoryframework.gui.type.ChestGui
import com.github.stefvanschie.inventoryframework.pane.StaticPane
import com.github.stefvanschie.inventoryframework.pane.util.Slot
import io.oyasai.economy.api.OyasaiEconomyApi
import java.util.UUID
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Sound
import org.bukkit.block.Sign
import org.bukkit.block.data.Directional
import org.bukkit.block.data.Rotatable
import org.bukkit.block.sign.Side
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

object SLSignSetting {

  // 吊り看板かどうか
  private val hangingRegex = Regex("""HANGING""")
  // 壁付きかどうか
  private val wallRegex = Regex("""WALL""")

  val sltpSignKey = NamespacedKey(plugin, "SocialLikes_TPsign")
  val sltpSignUUIDKey = NamespacedKey(plugin, "SocialLikes_TPsign_owner")

  private data class SignWoodSpec(
      val woodName: String,
      val displayName: String,
      val loreName: String,
      val x: Int,
      val y: Int,
  )

  private data class SignMaterialOption(
      val itemMaterial: Material,
      val woodName: String,
      val displayName: String,
      val loreName: String,
      val x: Int,
      val y: Int,
  )

  private val signMaterialOptions =
      listOf(
              SignWoodSpec("OAK", "オーク", "オーク", 0, 0),
              SignWoodSpec("SPRUCE", "トウヒ", "トウヒ", 1, 0),
              SignWoodSpec("BIRCH", "シラカバ", "シラカバ", 2, 0),
              SignWoodSpec("JUNGLE", "ジャングル", "ジャングル", 3, 0),
              SignWoodSpec("ACACIA", "アカシア", "アカシア", 4, 0),
              SignWoodSpec("DARK_OAK", "ダークオーク", "ダークオーク", 5, 0),
              SignWoodSpec("POPLAR", "ポプラ", "ポプラ", 6, 0),
              SignWoodSpec("MANGROVE", "マングローブ", "マングローブ", 0, 1),
              SignWoodSpec("CHERRY", "サクラ", "サクラ", 1, 1),
              SignWoodSpec("BAMBOO", "竹", "竹", 2, 1),
              SignWoodSpec("PALE_OAK", "ペールオーク", "ペールオーク", 3, 1),
              SignWoodSpec("CRIMSON", "真紅", "真紅", 4, 1),
              SignWoodSpec("WARPED", "歪んだ", "歪んだ木材", 5, 1),
          )
          .mapNotNull { spec ->
            val itemMaterial =
                Material.matchMaterial("${spec.woodName}_SIGN") ?: return@mapNotNull null
            SignMaterialOption(
                itemMaterial = itemMaterial,
                woodName = spec.woodName,
                displayName = spec.displayName,
                loreName = spec.loreName,
                x = spec.x,
                y = spec.y,
            )
          }

  private fun shapeSuffix(material: Material): String {
    val name = material.name
    val isHanging = hangingRegex.containsMatchIn(name)
    val isWall = wallRegex.containsMatchIn(name)
    return when {
      isHanging && isWall -> "_WALL_HANGING_SIGN"
      isHanging -> "_HANGING_SIGN"
      isWall -> "_WALL_SIGN"
      else -> "_SIGN"
    }
  }

  private fun materialForCurrentShape(currentMaterial: Material, woodName: String): Material? =
      Material.matchMaterial("$woodName${shapeSuffix(currentMaterial)}")

  private fun asItemSignMaterial(material: Material): Material {
    val name = material.name
    return when {
      name.endsWith("_WALL_HANGING_SIGN") ->
          Material.matchMaterial(name.replace("_WALL_HANGING_SIGN", "_HANGING_SIGN"))
              ?: Material.OAK_HANGING_SIGN
      name.endsWith("_HANGING_SIGN") -> material
      name.endsWith("_WALL_SIGN") ->
          Material.matchMaterial(name.replace("_WALL_SIGN", "_SIGN")) ?: Material.OAK_SIGN
      name.endsWith("_SIGN") -> material
      else -> Material.OAK_SIGN
    }
  }

  fun createCommandSignItem(
      material: Material = Material.OAK_SIGN,
      slData: SLData,
      owner: UUID,
  ): ItemStack {
    val itemMaterial = asItemSignMaterial(material)
    val item = ItemStack(itemMaterial)
    val meta = item.itemMeta as org.bukkit.inventory.meta.BlockStateMeta
    val signState = meta.blockState as Sign

    writeCommandSign(signState, slData, owner.toString())
    meta.blockState = signState

    meta.itemName(
        (Component.text("SLTP看板 ")
            .color(TextColor.color(85, 255, 85))
            .append(
                Component.text("(${slData.title}, ID: ${slData.id})")
                    .color(TextColor.color(255, 85, 255))
            ))
    )
    item.itemMeta = meta
    return item
  }

  fun writeCommandSign(sign: Sign, slData: SLData, owner: String?) {
    val front = sign.getSide(Side.FRONT)
    front.line(
        0,
        Component.text("(SocialTeleport)").color(TextColor.color(0, 170, 0)),
    )
    front.line(1, Component.text("[${slData.title}]").color(TextColor.color(85, 255, 85)))
    front.line(
        2,
        Component.text("${(Bukkit.getOfflinePlayer(slData.owner).name)}")
            .color(TextColor.color(255, 255, 255)),
    )
    front.line(
        3,
        Component.text("SLID: ")
            .color(TextColor.color(170, 170, 170))
            .append(Component.text(slData.id).color(TextColor.color(255, 170, 0))),
    )

    sign.isWaxed = true

    sign.persistentDataContainer.set(sltpSignKey, PersistentDataType.INTEGER, slData.id)
    sign.persistentDataContainer.set(
        Events.idGenerationKey,
        PersistentDataType.INTEGER,
        Events.CURRENT_ID_GENERATION,
    )
    if (owner != null) {
      sign.persistentDataContainer.set(sltpSignUUIDKey, PersistentDataType.STRING, owner)
    }
  }

  fun createGUI(sign: Sign, slData: SLData): ChestGui {
    val gui =
        ChestGui(
            3,
            Tools.socialLikesLOGOShort + "&0ID:${slData.id}「&a${slData.title}&0」Setting".color(),
        )
    gui.cancelClickWithSound()

    val config = CustomYaml("sltpsign.yml")
    val sltpSignCostCreative = config.getLong("priceSltpSignCreative", 100L)
    val sltpSignCost = config.getLong("priceSltpSign", 50L)

    val pane = StaticPane(9, 3)
    pane.apply {
      addItem(
          GuiItem(
              ItemStack(Material.ENDER_EYE)
                  .allFlag()
                  .addText(
                      "&aSLTP看板を入手する",
                      mutableListOf(
                          "※SL看板ではありません。",
                          "※クリエ権限あり: ${sltpSignCostCreative}pt / それ以外: ${sltpSignCost}pt",
                      ),
                  )
          ) {
            val player = it.whoClicked as Player
            val token: OyasaiEconomyApi? = economy()
            if (token != null) {
              val cost = if (Tools.canUseCreative(player)) sltpSignCostCreative else sltpSignCost
              if ((token.balance("token", player.uniqueId) ?: 0L) < cost) {
                player.sendMessage("${Tools.socialLikesLOGO} &cSLTP看板の取得には投票ポイントが${cost}pt必要です。")
              } else {
                val sltpSignItem = createCommandSignItem(sign.type, slData, player.uniqueId)
                if (!token.withdraw("token", player.uniqueId, cost).accepted) {
                  player.sendMessage("ポイントを消費できませんでした。")
                  return@GuiItem
                }
                player.inventory.addItem(sltpSignItem).values.forEach {
                  player.world.dropItemNaturally(player.location, it)
                }
                player.sendMessage("${Tools.socialLikesLOGO} &aSLTP看板を付与しました。".color())
                player.playSound(player, Sound.ENTITY_ITEM_PICKUP, 1f, 1f)
              }
            }
          },
          0,
          2,
      )
      signMaterialOptions.forEach { option ->
        addItem(
            GuiItem(
                ItemStack(option.itemMaterial)
                    .allFlag()
                    .addText(
                        "&a${option.displayName}の看板へ変更する",
                        mutableListOf("&7材質を${option.loreName}へ変えます"),
                    )
            ) {
              val player = it.whoClicked as Player
              if (player.uniqueId != slData.owner && !player.isOp) {
                player.closeInventory()
                return@GuiItem
              }
              val targetMaterial =
                  materialForCurrentShape(sign.type, option.woodName)
                      ?: run {
                        player.closeInventory()
                        return@GuiItem
                      }
              changeSignType(
                  sign,
                  targetMaterial,
                  slData,
                  player,
              )
              it.whoClicked.closeInventory()
            },
            option.x,
            option.y,
        )
      }
    }
    pane.apply {
      addItem(
          GuiItem(
              ItemStack(Material.NAME_TAG)
                  .allFlag()
                  .addText("&aタイトルを変更する", mutableListOf("&7看板のタイトルを変えれます"))
          ) {
            val player = it.whoClicked as Player
            if (player.uniqueId != slData.owner && !player.isOp) {
              player.closeInventory()
              return@GuiItem
            }
            it.whoClicked.closeInventory()
            titleChangeAnvilInput(sign, slData, player)
          },
          7,
          0,
      )
      addItem(
          GuiItem(
              ItemStack(Material.STRUCTURE_VOID)
                  .allFlag()
                  .addText(
                      "&a看板を再入手する",
                      mutableListOf("&7位置を変更するためのSL看板を入手します", "&7Shift押しながらクリックすると吊り看板になります"),
                  )
          ) {
            val player = it.whoClicked as Player
            if (player.uniqueId != slData.owner && !player.isOp) {
              player.closeInventory()
              return@GuiItem
            }
            it.whoClicked.closeInventory()
            player.performCommand(
                "slsignget ${slData.id} ${if (it.isShiftClick){"hanging"}else{""}}"
            )
          },
          7,
          1,
      )
      addItem(
          GuiItem(
              ItemStack(Material.TNT)
                  .allFlag()
                  .addText("&c看板を消去する", mutableListOf("&7Like看板を消去できます"))
          ) {
            val player = it.whoClicked as Player
            if (player.uniqueId != slData.owner && !player.isOp) {
              player.closeInventory()
              return@GuiItem
            }
            it.whoClicked.closeInventory()
            SLSignDel.createGUI(sign, slData).show(it.whoClicked)
          },
          7,
          2,
      )
    }
    gui.addPane(Slot.fromXY(0, 0), pane)

    gui.update()

    return gui
  }

  private fun changeSignType(sign: Sign, newMaterial: Material, slData: SLData, player: Player) {
    if (!newMaterial.isBlock) return
    val fL = sign.getSide(Side.FRONT).lines().toList()
    val bL = sign.getSide(Side.BACK).lines().toList()

    val signData = sign.blockData
    val rotation =
        if (signData is Rotatable) {
          signData.rotation
        } else {
          null
        }
    val face =
        if (signData is Directional) {
          signData.facing
        } else {
          null
        }

    val beforeMaterial = slData.signMaterial ?: sign.type.name
    sign.type = newMaterial
    sign.update(true)

    val data = sign.blockData
    if (data is Rotatable && rotation != null) {
      data.rotation = rotation
    }
    if (data is Directional && face != null) {
      data.facing = face
    }
    sign.blockData = data
    sign.update(true)

    fL.forEachIndexed { i, line -> sign.getSide(Side.FRONT).line(i, line) }
    bL.forEachIndexed { i, line -> sign.getSide(Side.BACK).line(i, line) }
    sign.update(true)

    sign.isWaxed = true
    sign.persistentDataContainer.set(Events.idKey, PersistentDataType.INTEGER, slData.id)
    sign.update(true)

    slData.signMaterial = newMaterial.name
    Data.save(slData, player.uniqueId)

    val beforeJson = com.google.gson.Gson().toJson(mapOf("sign_material" to beforeMaterial))
    val afterJson = com.google.gson.Gson().toJson(mapOf("sign_material" to newMaterial.name))
    com.github.srain3.sociallikes.datas.SLDatabase.recordEvent(
        slData.id,
        "sign_material_changed",
        player.uniqueId,
        beforeJson,
        afterJson,
    )
  }

  private fun titleChangeAnvilInput(sign: Sign, slData: SLData, player: Player) {
    val item =
        ItemStack(Material.OAK_SIGN)
            .allFlag()
            .addText(
                slData.title,
                mutableListOf("&7出力先(右側)にあるこの看板をクリックで確定します", "&7普通に閉じた場合はキャンセルです"),
            )
    SocialLikesAnvilInput.open(
        player,
        Tools.socialLikesLOGOShort + "&0title change".color(),
        item,
    ) { p, text ->
      val beforeTitle = slData.title
      sign.getSide(Side.FRONT).line(1, Tools.legacyComponent("&a${text}".color()))
      sign.update()
      slData.title = text
      Data.save(slData, p.uniqueId)

      val beforeJson = com.google.gson.Gson().toJson(mapOf("title" to beforeTitle))
      val afterJson = com.google.gson.Gson().toJson(mapOf("title" to text))
      com.github.srain3.sociallikes.datas.SLDatabase.recordEvent(
          slData.id,
          "title_changed",
          p.uniqueId,
          beforeJson,
          afterJson,
      )

      // GUIへ反映
      AllBuild.updateSLSignData(slData)
      UserBuild.updateSLSignData(slData)
      p.sendMessage(Tools.socialLikesLOGO + "&r タイトルを変更しました!".color())
      p.playSound(player, Sound.UI_BUTTON_CLICK, 1F, 1F)
      // Discordへ反映
      SLDiscord.changeSLDataToMsg(slData)
    }
  }
}
