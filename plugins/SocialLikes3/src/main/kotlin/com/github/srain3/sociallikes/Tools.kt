package com.github.srain3.sociallikes

import com.github.srain3.sociallikes.datas.Data
import com.github.srain3.sociallikes.datas.SLData
import com.github.srain3.sociallikes.datas.SLDatabase
import com.github.srain3.sociallikes.discord.SLDiscord
import io.oyasai.economy.api.OyasaiEconomyApi
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.TooltipDisplay
import java.io.File
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.collections.set
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.luckperms.api.LuckPermsProvider
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.block.BlockState
import org.bukkit.block.Sign
import org.bukkit.block.sign.Side
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin.getPlugin

object Tools {
  /** JavaPluginクラス(Main) */
  val plugin by lazy { getPlugin(SocialLikes::class.java) }
  /** (SocialLikes)←これの判定用 */
  val slSignRegex = Regex("""\(SocialLikes\)""")
  /** \[SocialLikes]←これの判定用(エルちゃん(カイザー)製SL看板用) */
  val oldSlSignRegex = Regex("""\[SocialLikes]""")
  /** LuckPermsクラス(API) */
  val lp by lazy { LuckPermsProvider.get() }

  fun economy(): OyasaiEconomyApi? = Bukkit.getServicesManager().load(OyasaiEconomyApi::class.java)

  fun addTokens(player: Player, amount: Long): Boolean =
      economy()?.deposit("token", player.uniqueId, amount)?.accepted == true

  internal fun tokenCommit(
      provider: OyasaiEconomyApi,
      uuid: UUID,
      amount: Long,
  ): CompletableFuture<Boolean> =
      provider.deposit("token", uuid, amount).completion.thenApply {
        it is io.oyasai.economy.api.EconomyResult.Success
      }

  fun canUseCreative(player: Player): Boolean {
    val nodes =
        listOf(
            "minecraft.command.gamemode",
            "bukkit.command.gamemode",
            "essentials.gamemode",
            "essentials.gamemode.creative",
        )
    if (player.isOp) return true
    return nodes.any { node -> player.hasPermission(node) }
  }

  private val ampersandColorRegex = Regex("&([0-9A-FK-ORXa-fk-orx])")
  private val stripSectionColorRegex = Regex("§[0-9A-FK-ORXa-fk-orx]")

  internal fun legacyComponent(text: String): Component =
      LegacyComponentSerializer.legacySection().deserialize(text)

  internal fun guiItemComponent(text: String): Component =
      legacyComponent(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)

  internal fun plainText(component: Component): String =
      PlainTextComponentSerializer.plainText().serialize(component)

  internal fun hidePlayerHeadTooltip(item: ItemStack) {
    item.setData(
        DataComponentTypes.TOOLTIP_DISPLAY,
        TooltipDisplay.tooltipDisplay()
            .addHiddenComponents(DataComponentTypes.PROFILE, DataComponentTypes.NOTE_BLOCK_SOUND)
            .build(),
    )
  }

  internal fun writeFrontSignLines(sign: Sign, lines: List<String>) {
    val front = sign.getSide(Side.FRONT)
    lines.forEachIndexed { index, line -> front.line(index, legacyComponent(line)) }
  }

  /** &を§へ変換 */
  fun String.color(): String {
    return ampersandColorRegex.replace(this) { "§${it.groupValues[1]}" }
  }

  /** §(カラーコード)を除去 */
  fun String.unColor(): String {
    return stripSectionColorRegex.replace(this, "")
  }

  /** SocialLikeロゴ？ */
  val socialLikesLOGO = "&8(&5Social&7Likes&8)".color()

  /** SocialLikeロゴ？ */
  val socialLikesLOGOShort = "&8(&5S&7L&8)".color()

  private val legacyAmpersandColorRegex = Regex("(?i)&[0-9A-FK-OR]")
  private var advancementToastDisabled = false

  /** ItemStackに表示名と説明を追加する(自動カラー化付き) */
  fun ItemStack.addText(title: String?, lore: MutableList<String>): ItemStack {
    val meta = this.itemMeta ?: return this
    meta.displayName(title?.let { guiItemComponent(it.color()) })
    meta.lore(lore.map { guiItemComponent(it.color()) })
    this.itemMeta = meta
    return this
  }

  /** ItemStackのフラグを全て設定する */
  fun ItemStack.allFlag(): ItemStack {
    val meta = this.itemMeta ?: return this
    ItemFlag.values().forEach { meta.addItemFlags(it) }
    this.itemMeta = meta
    return this
  }

  /** 指定されたディレクトリ内にあるファイルを返す */
  fun getFolderToFile(file: File): List<File>? {
    return if (file.isDirectory) {
      file.listFiles()?.filter { it.isFile }
    } else {
      null
    }
  }

  /** プラグイン用フォルダからnameのディレクトリ内にあるディレクトリを返す */
  fun getFolderToFolder(name: String): List<File>? {
    val file = File(plugin.dataFolder, name)
    return if (file.isDirectory) {
      file.listFiles()?.filter { it.isDirectory }
    } else {
      null
    }
  }

  fun isSLSign(block: BlockState): Boolean {
    if (block !is Sign) return false
    val unColorFrontL0 = plainText(block.getSide(Side.FRONT).line(0))
    return slSignRegex.containsMatchIn(unColorFrontL0)
  }

  fun isLegacySLSign(block: BlockState): Boolean {
    if (block !is Sign) return false
    val unColorFrontL0 = plainText(block.getSide(Side.FRONT).line(0))
    return oldSlSignRegex.containsMatchIn(unColorFrontL0)
  }

  internal fun canModifySLSign(
      currentSLData: SLData,
      actorUuid: UUID?,
      isOp: Boolean = false,
  ): Boolean {
    if (isOp) return true
    if (actorUuid == null) return false
    if (currentSLData.owner == actorUuid) return true
    return runCatching {
          Bukkit.getPlayer(actorUuid)?.isOp == true || Bukkit.getOfflinePlayer(actorUuid).isOp
        }
        .getOrDefault(false)
  }

  @JvmOverloads
  fun updateSLSign(
      currentSLData: SLData,
      block: BlockState,
      actorUuid: UUID? = null,
      isOp: Boolean = false,
  ) {
    if (!canModifySLSign(currentSLData, actorUuid, isOp)) return
    moveAndSaveSign(currentSLData, block, actorUuid)
    // Discordへ反映
    SLDiscord.changeSLDataToMsg(currentSLData)
  }

  private fun moveAndSaveSign(currentSLData: SLData, block: BlockState, actorUuid: UUID?) {
    val beforeJson =
        com.google.gson
            .Gson()
            .toJson(
                mapOf(
                    "world" to currentSLData.worldName,
                    "x" to currentSLData.loc.x,
                    "y" to currentSLData.loc.y,
                    "z" to currentSLData.loc.z,
                    "sign_material" to currentSLData.signMaterial,
                )
            )

    val oldLoc = currentSLData.loc
    currentSLData.loc = block.location
    currentSLData.worldName = block.world.name
    currentSLData.signMaterial = block.type.name

    Data.save(currentSLData, actorUuid)

    val afterJson =
        com.google.gson
            .Gson()
            .toJson(
                mapOf(
                    "world" to block.world.name,
                    "x" to block.location.x,
                    "y" to block.location.y,
                    "z" to block.location.z,
                    "sign_material" to block.type.name,
                )
            )
    SLDatabase.recordEvent(currentSLData.id, "moved", actorUuid, beforeJson, afterJson)

    if (oldLoc.world != null) {
      val state = oldLoc.block.state
      if (state is Sign && state.location != block.location) {
        state.block.blockData = Material.AIR.createBlockData()
        state.update()
      }
    }
  }

  @JvmOverloads
  fun updateLegacySLSign(
      currentSLData: SLData,
      block: BlockState,
      actorUuid: UUID? = null,
      isOp: Boolean = false,
  ) {
    if (block !is Sign) return
    if (!canModifySLSign(currentSLData, actorUuid, isOp)) return
    var id =
        block
            .getSide(Side.FRONT)
            .line(0)
            .style()
            .color()
            ?.asHexString()
            ?.substring(1)
            ?.toIntOrNull(16) ?: return
    id = -id
    val resolvedId = SLDatabase.resolveMigratedId(id)

    moveAndSaveSign(currentSLData, block, actorUuid)

    // 看板の装飾
    writeFrontSignLines(
        block,
        listOf(
            Tools.socialLikesLOGO,
            "&a".color() + currentSLData.title,
            "&f${Bukkit.getOfflinePlayer(currentSLData.owner).name}".color(),
            "&7Likes&8: &6${currentSLData.likes.count()}${if(currentSLData.check){" &e✓"}else{""}}"
                .color(),
        ),
    )

    block.isWaxed = true
    Events.markSignIdGeneration2(block, resolvedId)
  }

  fun displaySocialLikeToast(player: Player, icon: ItemStack, text: String): Boolean {
    val fallbackText = text.withoutLegacyColorCodes()
    if (advancementToastDisabled) {
      sendSocialLikeActionBar(player, fallbackText)
      return false
    }
    return try {
      SocialLikeToastSender.display(player, icon, text)
      true
    } catch (throwable: LinkageError) {
      handleAdvancementToastFailure(player, fallbackText, throwable)
    } catch (throwable: RuntimeException) {
      handleAdvancementToastFailure(player, fallbackText, throwable)
    }
  }

  private fun String.withoutLegacyColorCodes(): String {
    return unColor().replace(legacyAmpersandColorRegex, "")
  }

  private fun handleAdvancementToastFailure(
      player: Player,
      text: String,
      throwable: Throwable,
  ): Boolean {
    disableAdvancementToast(throwable)
    sendSocialLikeActionBar(player, text)
    return false
  }

  private fun sendSocialLikeActionBar(player: Player, text: String) {
    player.sendActionBar(Component.text(text.lines().filter { it.isNotBlank() }.joinToString(" ")))
  }

  private fun disableAdvancementToast(throwable: Throwable) {
    advancementToastDisabled = true
    plugin.logger.warning(
        "[SocialLikes3] Advancement toast notification has been disabled: " +
            "${throwable.javaClass.name}: ${throwable.message}"
    )
    plugin.logger.warning("[SocialLikes3] Likes, rewards, and sign updates will continue.")
  }
}
