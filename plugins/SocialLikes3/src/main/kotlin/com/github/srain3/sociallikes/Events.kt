package com.github.srain3.sociallikes

import com.github.srain3.sociallikes.Tools.color
import com.github.srain3.sociallikes.Tools.isLegacySLSign
import com.github.srain3.sociallikes.Tools.isSLSign
import com.github.srain3.sociallikes.Tools.oldSlSignRegex
import com.github.srain3.sociallikes.Tools.plugin
import com.github.srain3.sociallikes.Tools.slSignRegex
import com.github.srain3.sociallikes.Tools.unColor
import com.github.srain3.sociallikes.Tools.updateLegacySLSign
import com.github.srain3.sociallikes.Tools.updateSLSign
import com.github.srain3.sociallikes.api.LikeEvent
import com.github.srain3.sociallikes.command.SLUpdate
import com.github.srain3.sociallikes.datas.BuildTimestamps
import com.github.srain3.sociallikes.datas.Data
import com.github.srain3.sociallikes.datas.SLData
import com.github.srain3.sociallikes.datas.SLDatabase
import com.github.srain3.sociallikes.discord.SLDiscord
import com.github.srain3.sociallikes.gui.AllBuild
import com.github.srain3.sociallikes.gui.SLSignLikes
import com.github.srain3.sociallikes.gui.SLSignSetting
import com.github.srain3.sociallikes.gui.UserBuild
import java.time.LocalDateTime
import java.util.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.HangingSign
import org.bukkit.block.Sign
import org.bukkit.block.data.type.WallHangingSign
import org.bukkit.block.data.type.WallSign
import org.bukkit.block.sign.Side
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockBurnEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.block.BlockFadeEvent
import org.bukkit.event.block.BlockPistonExtendEvent
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.block.LeavesDecayEvent
import org.bukkit.event.block.SignChangeEvent
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockStateMeta
import org.bukkit.persistence.PersistentDataType
import org.bukkit.scheduler.BukkitRunnable

object Events : Listener {
  /** 看板の内容変更をした時 */
  @EventHandler
  fun signEditEvent(e: SignChangeEvent) {
    // 1行目がlikesであれば進む
    // if (e.getLine(0)?.trim()?.lowercase() != "likes") return

    // 1行目がlikesであれば進み、likeであればメッセージを出す
    val line0 = e.line(0)?.let { Tools.plainText(it) }?.trim()?.lowercase()
    if (line0 != "likes") {
      if (line0 == "like") {
        e.player.sendMessage(Tools.socialLikesLOGO + " &e現在は\"likes\"と書いたらLike看板を作れます。".color())
      }
      return
    }

    // 表面だけ反応するように、裏面に書いたらメッセージを出す
    if (e.side != Side.FRONT) {
      e.player.sendMessage(Tools.socialLikesLOGO + " &e看板の表面以外には書き込めません!".color())
      return
    }

    // 2行目が書かれているかチェック
    val title = e.line(1)?.let { Tools.plainText(it) } ?: return
    if (title.isBlank()) {
      e.player.sendMessage(Tools.socialLikesLOGO + " &c2行目にタイトルを書いてください！".color())
      return
    }

    if (!Data.loading) {
      // ファイルのロードが終わっていない場合の処理
      e.player.sendMessage(Tools.socialLikesLOGO + " &e現在ロード作業中です、しばらくお待ち下さい。".color())
      return
    }

    // 新規IDを取得 (ID再利用なし、常に最大ID+1)
    val id = Data.getNextID()

    val signMaterial = e.block.type.name

    // SLDataを作成&保存
    val data =
        SLData(
            id = id,
            loc = e.block.location,
            time = LocalDateTime.now(BuildTimestamps.ZONE_JST),
            owner = e.player.uniqueId,
            title = title,
            likes = mutableListOf(),
            likesWithTimestamp = mutableMapOf(),
            check = false,
            comment = "No comment",
            worldName = e.block.world.name,
            discordTextID = 0,
            signMaterial = signMaterial,
        )

    Data.save(data, e.player.uniqueId)

    // 看板の装飾
    e.line(0, Tools.legacyComponent(Tools.socialLikesLOGO))
    e.line(1, Tools.legacyComponent("&a".color() + title))
    e.line(2, Tools.legacyComponent("&f${e.player.name}".color()))
    e.line(3, Tools.legacyComponent("&7Likes&8: &60".color()))

    // 看板ブロックへハニカム(編集ロック)とID埋め込みして更新
    val block = e.block.state
    if (block is Sign) {
      block.isWaxed = true
      markSignIdGeneration2(block, id)
    }

    SLDatabase.upsertPlayer(e.player.uniqueId, e.player.name)

    // イベントログを記録
    val afterJson =
        com.google.gson
            .Gson()
            .toJson(
                mapOf(
                    "id" to id,
                    "title" to title,
                    "world" to e.block.world.name,
                    "x" to e.block.location.x,
                    "y" to e.block.location.y,
                    "z" to e.block.location.z,
                    "sign_material" to signMaterial,
                )
            )
    SLDatabase.recordEvent(id, "created", e.player.uniqueId, null, afterJson)
    Bukkit.getPluginManager()
        .callEvent(
            com.github.srain3.sociallikes.api.event.SocialLikesTelemetryEvent(
                domain = "sociallikes",
                action = "build_create",
                actorUuid = e.player.uniqueId,
                actorName = e.player.name,
                location = e.block.location,
                entityKey = id.toString(),
                payload = mapOf("title" to title),
            )
        )

    // GUIへ反映
    AllBuild.updateSLSignData(data)
    UserBuild.updateSLSignData(data)

    // 通知
    val tpClick = ClickEvent.runCommand("/sociallikes3:sltp $id")
    val tpHover = HoverEvent.showText(Tools.legacyComponent("&nクリックでテレポート&rします".color()))
    Bukkit.broadcast(Component.text(" "))
    Bukkit.broadcast(
        Tools.legacyComponent(
                Tools.socialLikesLOGO + "&f${e.player.name}さん&rが「&a${title}&r」を建てました！".color()
            )
            .clickEvent(tpClick)
            .hoverEvent(tpHover)
    )
    Bukkit.broadcast(
        Tools.legacyComponent("&l&n/sltp ${id}&rで見に行きましょう！".color())
            .clickEvent(tpClick)
            .hoverEvent(tpHover)
    )
    Bukkit.broadcast(Component.text(" "))

    // 通知音
    Bukkit.getOnlinePlayers().forEach {
      it.playSound(it, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 2F, 1.15F)
    }

    Thread {
          // Discordへ通知
          val textID = SLDiscord.sendSLEmbedMsg(data)
          data.discordTextID = textID
          Data.save(data)
        }
        .start()
  }

  /** このPluginの看板内部データKey */
  val idKey = NamespacedKey(plugin, "SocialLikes_ID")

  /** 再取得したSL看板アイテムの復元用データKey */
  val slSignItemIdKey = NamespacedKey(plugin, "sociallikes_id")

  /** ID移行後に新IDを持つことを明示する世代マーカー。 */
  val idGenerationKey = NamespacedKey(plugin, "id_generation")
  const val CURRENT_ID_GENERATION = 2

  /** 世代2ならIDをそのまま返し、旧世代だけを移行表で一度だけ解決する。 */
  fun readSignId(sign: Sign): Int? {
    val rawId = sign.persistentDataContainer.get(idKey, PersistentDataType.INTEGER) ?: return null
    val generation = sign.persistentDataContainer.get(idGenerationKey, PersistentDataType.INTEGER)
    return if (generation == CURRENT_ID_GENERATION) rawId else SLDatabase.resolveMigratedId(rawId)
  }

  fun readTeleportSignId(sign: Sign): Int? {
    val container = sign.persistentDataContainer
    val rawId = container.get(SLSignSetting.sltpSignKey, PersistentDataType.INTEGER) ?: return null
    val front = sign.getSide(Side.FRONT)
    val click = front.line(0).clickEvent()
    val placedCommand =
        if (
            sign.isPlaced &&
                click?.action() == net.kyori.adventure.text.event.ClickEvent.Action.RUN_COMMAND
        )
            (click.payload() as? net.kyori.adventure.text.event.ClickEvent.Payload.Text)?.value()
        else null
    return resolveTeleportSignId(
        rawId,
        container.get(idGenerationKey, PersistentDataType.INTEGER),
        placedCommand,
        SLDatabase::resolveMigratedId,
        PlainTextComponentSerializer.plainText().serialize(front.line(1)).unColor(),
        PlainTextComponentSerializer.plainText().serialize(front.line(2)).unColor(),
    ) { id ->
      Data.getSLData(id)?.let { it.title.unColor() to Bukkit.getOfflinePlayer(it.owner).name }
    }
  }

  /** 看板のIDと世代マーカーを同時に更新する。 */
  fun markSignIdGeneration2(sign: Sign, id: Int) {
    sign.persistentDataContainer.set(idKey, PersistentDataType.INTEGER, id)
    sign.persistentDataContainer.set(
        idGenerationKey,
        PersistentDataType.INTEGER,
        CURRENT_ID_GENERATION,
    )
    sign.update(true)
  }

  /** 運営チェックマーク */
  val checkMarkRegex = Regex("""✓""")

  /** プレイヤーの右クリックイベント(看板以外が対象の場合何もせずreturn) */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
  fun clickSignEvent(e: PlayerInteractEvent) {
    // 右クリックかつブロックが対象で、そのブロックが看板のときのみ進む
    if (e.action != Action.RIGHT_CLICK_BLOCK) return
    val block = e.clickedBlock?.state
    if (block !is Sign) return
    if (block.persistentDataContainer.has(SLSignSetting.sltpSignKey, PersistentDataType.INTEGER)) {
      e.isCancelled = true
      if (e.hand != EquipmentSlot.HAND) return
      if (!Data.loading) {
        e.player.sendMessage(Tools.socialLikesLOGO + " &e現在ロード作業中です、しばらくお待ち下さい。".color())
        return
      }
      val id = readTeleportSignId(block) ?: return
      Bukkit.dispatchCommand(e.player, "sociallikes3:sltp $id")
      return
    }
    if (GuidebookListener.handleSignRightClick(e, block)) return

    // 表面の1行目をカラーコードを外して取得、SL3の看板のみ中へ進む
    if (isSLSign(block)) {
      // クリックイベントをキャンセルし、埋め込まれたIDからSLDataを取得する。取得できない場合何もしない
      e.isCancelled = true
      if (e.hand != EquipmentSlot.HAND) return
      if (!Data.loading) {
        // ファイルのロードが終わっていない場合の処理
        e.player.sendMessage(Tools.socialLikesLOGO + " &e現在ロード作業中です、しばらくお待ち下さい。".color())
        return
      }
      val rawId = block.persistentDataContainer.get(idKey, PersistentDataType.INTEGER) ?: return
      val id = readSignId(block) ?: return
      if (
          id != rawId ||
              block.persistentDataContainer.get(idGenerationKey, PersistentDataType.INTEGER) !=
                  CURRENT_ID_GENERATION
      )
          markSignIdGeneration2(block, id)
      val data = Data.getSLData(id) ?: return

      // クリックされた看板の持っているIDのlocデータと一致しない場合
      // SLUpdateモードなら処理を行う、それ以外はreturn
      data.resolveWorld()
      if (data.loc != block.location) {
        if (SLUpdate.switch[e.player.uniqueId] == true) {
          if (data.owner != e.player.uniqueId && !e.player.isOp) {
            e.player.sendMessage(Tools.socialLikesLOGO + "&c他人のLike看板はアップデートできません。".color())
            SLUpdate.switch[e.player.uniqueId] = false
            return
          }
          updateSLSign(data, block, e.player.uniqueId, e.player.isOp)
          e.player.sendMessage(Tools.socialLikesLOGO + "&fアップデートしました！".color())
          SLUpdate.switch[e.player.uniqueId] = false
        }
        return
      }

      if (e.player.isSneaking) {
        SLSignLikes.createGUI(block, data, (e.player.uniqueId == data.owner), e.player.isOp)
            .show(e.player)
        return
      }

      var newlyLiked = false
      // いいねを行っているか判断
      if (data.likes.none { it == e.player.uniqueId }) {
        // いいねを行う
        // データに記録・保存する
        data.likes.add(e.player.uniqueId)
        newlyLiked = true
        data.likesWithTimestamp[e.player.uniqueId] = System.currentTimeMillis()
        Data.saveWithCompletion(data, e.player.uniqueId) {
          val likeEvent = LikeEvent(e.player.uniqueId, data.owner)
          Bukkit.getPluginManager().callEvent(likeEvent)
          Bukkit.getPluginManager()
              .callEvent(
                  com.github.srain3.sociallikes.api.event.SocialLikesTelemetryEvent(
                      domain = "sociallikes",
                      action = "like_give",
                      actorUuid = e.player.uniqueId,
                      actorName = e.player.name,
                      targetUuid = data.owner,
                      location = data.loc,
                      entityKey = data.id.toString(),
                      payload = mapOf("title" to data.title),
                  )
              )

          if (e.player.uniqueId != data.owner) {
            Bukkit.dispatchCommand(
                Bukkit.getConsoleSender(),
                "oyasaieconomy:eco give ${e.player.name} 1000",
            )
          }

          // 制作者がオンラインの場合通知
          val ownerPlayer = Bukkit.getPlayer(data.owner)
          if (ownerPlayer?.isOnline == true) {
            Tools.displaySocialLikeToast(
                ownerPlayer,
                ItemStack(Material.OAK_SIGN),
                Tools.socialLikesLOGOShort +
                    "&a${data.title} &7ID:${id}&r\n${e.player.name}&7 > &rイイね!".color(),
            )
            ownerPlayer.playSound(ownerPlayer, Sound.ENTITY_PLAYER_LEVELUP, 1F, 1F)
            if (e.player.uniqueId != data.owner) {
              if (Tools.addTokens(ownerPlayer, 2)) {
                sendLikeRewardMessage(ownerPlayer, 2)
              }
            }
          } else {
            addOfflineLikePoints(data.owner, 2)
          }
        }
        SLDatabase.upsertPlayer(e.player.uniqueId, e.player.name)
        Data.changeUserLikesInt(data.owner, 1)

        // イベントログを記録
        SLDatabase.recordEvent(
            data.id,
            "liked",
            e.player.uniqueId,
            null,
            com.google.gson.Gson().toJson(mapOf("player" to e.player.uniqueId.toString())),
        )

        AllBuild.updateSLSignData(data)
        UserBuild.updateSLSignData(data)

        block.location.world?.playSound(block.location, Sound.BLOCK_NOTE_BLOCK_CHIME, 2F, 1.225F)
        e.player.sendActionBar(Tools.legacyComponent("&aこの建築にいいねしました！".color()))
      } else {
        // すでにいいねをしている
        e.player.sendActionBar(Component.text("既にイイねしています！"))
      }
      // 看板ブロックへlike数を反映させる
      val front = block.getSide(Side.FRONT)
      if (checkMarkRegex.containsMatchIn(Tools.plainText(front.line(3))) || e.player.isOp) {
        front.line(3, Tools.legacyComponent("&7Likes&8: &6${data.likes.count()} &e✓".color()))
      } else {
        front.line(3, Tools.legacyComponent("&7Likes&8: &6${data.likes.count()}".color()))
      }
      if (e.player.isOp && !data.check) {
        val beforeCheck = data.check
        data.check = true
        Data.save(data, e.player.uniqueId)
        SLDatabase.recordEvent(
            data.id,
            "checked_changed",
            e.player.uniqueId,
            com.google.gson.Gson().toJson(mapOf("checked" to beforeCheck)),
            com.google.gson.Gson().toJson(mapOf("checked" to true)),
        )
      }
      block.update()
      if (newlyLiked) GuidebookService.handleLike(e.player, data.id)
    } else if (isLegacySLSign(block)) {
      // 旧Like看板の場合
      // クリックイベントをキャンセルし、埋め込まれたIDからSLDataを取得する。取得できない場合何もしない
      e.isCancelled = true
      if (e.hand != EquipmentSlot.HAND) return

      if (!Data.loading) {
        // ファイルのロードが終わっていない場合の処理
        e.player.sendMessage(Tools.socialLikesLOGO + " &e現在ロード作業中です、しばらくお待ち下さい。".color())
        return
      }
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
      val data = Data.getSLData(resolvedId) ?: return

      // クリックされた看板の持っているIDのlocデータと一致しない場合
      // SLUpdateモードなら処理を行う、それ以外はreturn
      if (data.loc != block.location) {
        if (SLUpdate.switch[e.player.uniqueId] == true) {
          if (data.owner != e.player.uniqueId && !e.player.isOp) {
            e.player.sendMessage(Tools.socialLikesLOGO + "&c他人のLike看板はアップデートできません。".color())
            SLUpdate.switch[e.player.uniqueId] = false
            return
          }
          updateLegacySLSign(data, block, e.player.uniqueId, e.player.isOp)
          e.player.sendMessage(Tools.socialLikesLOGO + "&fアップデートしました！".color())
          SLUpdate.switch[e.player.uniqueId] = false
        } else {
          e.player.sendMessage(
              Tools.socialLikesLOGO + "&f旧Like看板です。登録データの座標と違います。 運営に報告お願いします".color()
          )
          Bukkit.getLogger().warning("[SocialLikes3] 旧Like看板の座標違いがクリックされました")
          Bukkit.getLogger()
              .warning(
                  "[SocialLikes3] world:${block.location.world.name},x${block.location.x},y${block.location.y},z${block.location.z}"
              )
        }
        return
      }
      // 看板の装飾
      Tools.writeFrontSignLines(
          block,
          listOf(
              Tools.socialLikesLOGO,
              "&a".color() + data.title,
              "&f${Bukkit.getOfflinePlayer(data.owner).name}".color(),
              "&7Likes&8: &6${data.likes.count()}${if(data.check){" &e✓"}else{""}}".color(),
          ),
      )

      block.isWaxed = true
      markSignIdGeneration2(block, resolvedId)

      e.player.sendMessage(Tools.socialLikesLOGO + "&fアップデートしました！".color())
    }
  }

  /** オフラインの時イイねされたPointを貯めておく */
  private val offlineLikesPoint = mutableMapOf<UUID, Int>()
  private val offlineLikesPointLock = Any()
  private val offlineLikePointStore by lazy { OfflineLikePointStore(plugin.dataFolder.toPath()) }
  private val offlineLikeCommits = mutableSetOf<UUID>()

  private fun sendLikeRewardMessage(player: Player, amount: Long, offline: Boolean = false) {
    val message =
        if (offline) {
          "&aオフライン中のいいね報酬として投票ポイントを${amount}pt獲得しました！"
        } else {
          "&aいいね報酬として投票ポイントを2pt獲得しました！"
        }
    player.sendMessage(Tools.socialLikesLOGO + " " + message.color())
  }

  private fun addOfflineLikePoints(uuid: UUID, points: Int) {
    synchronized(offlineLikesPointLock) {
      offlineLikesPoint[uuid] = (offlineLikesPoint[uuid] ?: 0) + points
      persistOfflineLikePointsLocked()
    }
  }

  /**
   * Removes precisely the reward that was committed. If persistence fails, restores the in-memory
   * pending amount so a later save cannot silently discard recovery state.
   */
  private fun removeOfflineLikePoints(uuid: UUID, expectedPoints: Int): Boolean {
    synchronized(offlineLikesPointLock) {
      val currentPoints = offlineLikesPoint[uuid] ?: return false
      if (currentPoints < expectedPoints) return false

      if (currentPoints == expectedPoints) offlineLikesPoint.remove(uuid)
      else offlineLikesPoint[uuid] = currentPoints - expectedPoints
      if (persistOfflineLikePointsLocked()) return true

      offlineLikesPoint[uuid] = currentPoints
      return false
    }
  }

  private fun persistOfflineLikePoints() {
    synchronized(offlineLikesPointLock) { persistOfflineLikePointsLocked() }
  }

  private fun persistOfflineLikePointsLocked(): Boolean {
    return runCatching { offlineLikePointStore.save(offlineLikesPoint) }
        .onFailure { exception ->
          plugin.logger.severe(
              "Failed to atomically save pending offline-like rewards: ${exception.message}"
          )
        }
        .getOrDefault(false)
  }

  /** オフライン時のいいねPointをプラグイン無効化時ファイルへ保存 */
  fun offlineLikePointSave() {
    persistOfflineLikePoints()
  }

  /** オフライン時のいいねPointをロード */
  fun offlineLikePointLoad() {
    synchronized(offlineLikesPointLock) {
      offlineLikesPoint.clear()
      offlineLikesPoint.putAll(offlineLikePointStore.load())
    }
  }

  @EventHandler
  fun joinEvent(e: PlayerJoinEvent) {
    SLDatabase.upsertPlayer(e.player.uniqueId, e.player.name)
    val player = e.player
    val playerUuid = player.uniqueId
    object : BukkitRunnable() {
          override fun run() {
            if (!player.isOnline) return
            val pointInt =
                synchronized(offlineLikesPointLock) {
                  if (playerUuid in offlineLikeCommits) return
                  offlineLikesPoint[playerUuid]
                } ?: return
            val economy = Tools.economy() ?: return

            synchronized(offlineLikesPointLock) { if (!offlineLikeCommits.add(playerUuid)) return }
            Tools.tokenCommit(economy, playerUuid, pointInt.toLong()).whenComplete {
                committed,
                failure ->
              try {
                if (failure != null) {
                  plugin.logger.warning(
                      "Failed to commit offline-like reward for $playerUuid: ${failure.message}"
                  )
                  return@whenComplete
                }
                if (committed != true) return@whenComplete
                if (!removeOfflineLikePoints(playerUuid, pointInt)) {
                  plugin.logger.warning(
                      "Committed offline-like reward $pointInt for $playerUuid, but could not atomically clear its pending entry; not notifying."
                  )
                  return@whenComplete
                }
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        Runnable {
                          Bukkit.getPlayer(playerUuid)?.takeIf(Player::isOnline)?.let {
                            sendLikeRewardMessage(it, pointInt.toLong(), offline = true)
                          }
                        },
                    )
              } finally {
                synchronized(offlineLikesPointLock) { offlineLikeCommits.remove(playerUuid) }
              }
            }
          }
        }
        .runTaskLater(plugin, 20L)
  }

  @EventHandler
  fun quitEvent(e: PlayerQuitEvent) {
    SLUpdate.switch.remove(e.player.uniqueId)
  }

  /** SocialLikesの看板が壊れないようにする */
  @EventHandler(ignoreCancelled = true)
  fun brakeSign(e: BlockBreakEvent) {
    protectSignAndSupport(e.block, e)
  }

  @EventHandler(ignoreCancelled = true)
  fun blockBurn(e: BlockBurnEvent) {
    protectSignAndSupport(e.block, e)
  }

  @EventHandler(ignoreCancelled = true)
  fun leavesDecay(e: LeavesDecayEvent) {
    protectSignAndSupport(e.block, e)
  }

  @EventHandler(ignoreCancelled = true)
  fun blockFade(e: BlockFadeEvent) {
    protectSignAndSupport(e.block, e)
  }

  @EventHandler(ignoreCancelled = true)
  fun entityChangeBlock(e: EntityChangeBlockEvent) {
    protectSignAndSupport(e.block, e)
  }

  @EventHandler(ignoreCancelled = true)
  fun entityExplode(e: EntityExplodeEvent) {
    e.blockList().forEach { protectSignAndSupport(it, e) }
  }

  @EventHandler(ignoreCancelled = true)
  fun blockExplode(e: BlockExplodeEvent) {
    e.blockList().forEach { protectSignAndSupport(it, e) }
  }

  @EventHandler(ignoreCancelled = true)
  fun pistonExtend(e: BlockPistonExtendEvent) {
    e.blocks.forEach {
      protectSignAndSupport(it, e)
      protectSignAndSupport(it.getRelative(e.direction), e)
    }
  }

  @EventHandler(ignoreCancelled = true)
  fun pistonRetract(e: BlockPistonRetractEvent) {
    e.blocks.forEach {
      protectSignAndSupport(it, e)
      protectSignAndSupport(it.getRelative(e.direction), e)
    }
  }

  private fun protectSignAndSupport(target: Block, e: Cancellable) {
    val block = target.state
    if (block is Sign) {
      // 直接看板を破壊した場合
      checkSLSign(block, e)
      if (e.isCancelled) return
    }
    // 看板を支えているブロックを破壊した場合
    val upBlock = target.getRelative(BlockFace.UP).state
    if (upBlock is Sign && upBlock.blockData !is WallSign && upBlock !is HangingSign) {
      checkSLSign(upBlock, e)
      if (e.isCancelled) return
    }
    val downBlock = target.getRelative(BlockFace.DOWN).state
    if (downBlock is HangingSign && downBlock.blockData !is WallHangingSign) {
      checkSLSign(downBlock as Sign, e)
      if (e.isCancelled) return
    }
    for (face in listOf(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST)) {
      val block2 = target.getRelative(face).state
      if (block2 !is Sign) continue
      val blockData = block2.blockData
      if (blockData is WallSign) {
        if (blockData.facing.name == face.name) {
          checkSLSign(block2, e)
          if (e.isCancelled) return
        }
      } else if (blockData is WallHangingSign) {
        val attached =
            when (blockData.facing) {
              BlockFace.NORTH,
              BlockFace.SOUTH -> face == BlockFace.EAST || face == BlockFace.WEST
              BlockFace.EAST,
              BlockFace.WEST -> face == BlockFace.NORTH || face == BlockFace.SOUTH
              else -> true
            }
        if (attached) {
          checkSLSign(block2, e)
          if (e.isCancelled) return
        }
      }
    }
  }

  /** SL看板の場合イベントキャンセルする */
  private fun checkSLSign(block: Sign, e: Cancellable) {
    // 表面の1行目をカラーコードを外して取得、SL3の看板のみ中へ進む
    val unColorFrontL0 = Tools.plainText(block.getSide(Side.FRONT).line(0))
    if (slSignRegex.containsMatchIn(unColorFrontL0)) {
      if (!Data.loading) {
        // ファイルのロードが終わっていない場合の処理
        e.isCancelled = true
        return
      }
      val id = readSignId(block) ?: return
      val data = Data.getSLData(id) ?: return

      // クリックされた看板の持っているIDのlocデータと一致しない場合return
      data.resolveWorld()
      if (data.loc != block.location) return
      e.isCancelled = true
    } else if (oldSlSignRegex.containsMatchIn(unColorFrontL0)) {
      // 旧Like看板の場合イベントキャンセルのみ行う
      e.isCancelled = true
    }
    if (block.persistentDataContainer.has(SLSignSetting.sltpSignKey)) e.isCancelled = true
  }

  private val sl3Regex = Regex(""""sociallikes3:sociallikes_id":[0-9]+""")
  private val signRegex = Regex("""SIGN""")

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun slSignPlaceEvent(e: BlockPlaceEvent) {
    // if (!e.player.server.pluginManager.isPluginEnabled("Geyser-Spigot")) return
    // if (!Geyser.api().isBedrockPlayer(e.player.uniqueId)) return
    if (!e.canBuild()) return
    if (!signRegex.containsMatchIn(e.itemInHand.type.name.uppercase())) return
    val meta = e.itemInHand.itemMeta ?: return
    val sourceSign = (meta as? BlockStateMeta)?.blockState as? Sign
    val sourceSignId =
        sourceSign?.persistentDataContainer?.get(slSignItemIdKey, PersistentDataType.INTEGER)
            ?: sourceSign?.persistentDataContainer?.get(idKey, PersistentDataType.INTEGER)
    val rawId =
        sourceSignId
            ?: meta.persistentDataContainer.get(slSignItemIdKey, PersistentDataType.INTEGER)
            ?: legacySLSignItemId(meta.asString)
            ?: return
    val itemGeneration =
        sourceSign?.persistentDataContainer?.get(idGenerationKey, PersistentDataType.INTEGER)
            ?: meta.persistentDataContainer.get(idGenerationKey, PersistentDataType.INTEGER)
    val id =
        if (itemGeneration == CURRENT_ID_GENERATION) rawId else SLDatabase.resolveMigratedId(rawId)
    val slData =
        Data.getSLData(id)
            ?: run {
              e.player.sendMessage(Tools.socialLikesLOGO + " &cID:${id}は存在しません".color())
              e.isCancelled = true
              return
            }
    if (slData.owner != e.player.uniqueId && !e.player.isOp) {
      e.player.sendMessage(Tools.socialLikesLOGO + " &c他人のLike看板は設置できません。".color())
      e.isCancelled = true
      return
    }
    val sourceSignForRestore = sourceSign.takeIf { sourceSignId != null }

    val placedBlock = e.blockPlaced
    val placedType = placedBlock.type
    if (placedBlock.state !is Sign) return
    object : BukkitRunnable() {
          override fun run() {
            if (e.isCancelled || !e.canBuild() || placedBlock.type != placedType) return
            val sign = placedBlock.state as? Sign ?: return
            beSignTask(sign, slData, sourceSignForRestore)
          }
        }
        .runTaskLater(plugin, 1)
    // e.isCancelled = true
  }

  private fun legacySLSignItemId(metaAsString: String): Int? {
    val slIDStr = sl3Regex.find(metaAsString)?.value ?: return null
    return slIDStr.replace("\"sociallikes3:sociallikes_id\":", "").toIntOrNull()
  }

  private fun beSignTask(sign: Sign, slData: SLData, sourceSign: Sign?) {
    if (sourceSign != null) {
      copySignSide(sourceSign, sign, Side.FRONT)
      copySignSide(sourceSign, sign, Side.BACK)
      sign.isWaxed = sourceSign.isWaxed
    } else {
      Tools.writeFrontSignLines(
          sign,
          listOf(
              Tools.socialLikesLOGO,
              "&a".color() + slData.title,
              "&f${Bukkit.getOfflinePlayer(slData.owner).name}".color(),
              "&7Likes&8: &6${slData.likes.count()}${if (slData.check){" &e✓"}else{""}}".color(),
          ),
      )
      sign.isWaxed = true
    }

    val id = slData.id
    sign.persistentDataContainer.set(slSignItemIdKey, PersistentDataType.INTEGER, id)
    markSignIdGeneration2(sign, id)
  }

  private fun copySignSide(sourceSign: Sign, targetSign: Sign, side: Side) {
    val sourceSide = sourceSign.getSide(side)
    val targetSide = targetSign.getSide(side)
    (0 until 4).forEach { index -> targetSide.line(index, sourceSide.line(index)) }
    targetSide.isGlowingText = sourceSide.isGlowingText
    targetSide.color = sourceSide.color
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun handleTeleportSignPlace(e: BlockPlaceEvent) {
    val itemMeta = e.itemInHand.itemMeta as? BlockStateMeta ?: return
    val sourceSign = itemMeta.blockState as? Sign ?: return
    val teleportId = readTeleportSignId(sourceSign) ?: return
    val slData =
        Data.getSLData(teleportId)
            ?: run {
              e.player.sendMessage(Tools.socialLikesLOGO + " &cID:${teleportId}は存在しません".color())
              e.isCancelled = true
              return
            }
    val ownerId =
        sourceSign.persistentDataContainer.get(
            SLSignSetting.sltpSignUUIDKey,
            PersistentDataType.STRING,
        )

    val placedBlock = e.blockPlaced
    val placedType = placedBlock.type
    if (placedBlock.state !is Sign) return
    // 設置イベント後に適用されるBlockEntityで復元結果が上書きされるため、1tick待つ。
    object : BukkitRunnable() {
          override fun run() {
            if (e.isCancelled || !e.canBuild() || placedBlock.type != placedType) return
            val sign = placedBlock.state as? Sign ?: return
            copySignSide(sourceSign, sign, Side.FRONT)
            copySignSide(sourceSign, sign, Side.BACK)
            SLSignSetting.writeCommandSign(sign, slData, ownerId)
            if (!sign.update()) return
            e.player.sendMessage(Tools.socialLikesLOGO + "&eSLTP看板を設置しました！".color())
            e.player.sendMessage(
                Tools.socialLikesLOGO + "&e看板を見ながら /slsignbreak で破壊＆再取得できます。".color()
            )
          }
        }
        .runTaskLater(plugin, 1)
  }
}
