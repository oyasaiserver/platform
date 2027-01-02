package com.github.srain3.sociallikes.gui

import com.github.srain3.sociallikes.Tools
import com.github.srain3.sociallikes.Tools.addText
import com.github.srain3.sociallikes.Tools.allFlag
import com.github.srain3.sociallikes.Tools.color
import com.github.srain3.sociallikes.datas.Data
import com.github.srain3.sociallikes.datas.PublicityHistory
import com.github.srain3.sociallikes.datas.SLData
import com.github.stefvanschie.inventoryframework.gui.GuiItem
import com.github.stefvanschie.inventoryframework.gui.type.ChestGui
import com.github.stefvanschie.inventoryframework.pane.PaginatedPane
import com.github.stefvanschie.inventoryframework.pane.StaticPane
import com.github.stefvanschie.inventoryframework.pane.util.Slot
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.block.Sign
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.scheduler.BukkitTask

object SLSignLikes {

  internal fun snapshotLikes(likes: List<UUID>): List<UUID> = likes.toList()

  private val profileCache = ConcurrentHashMap<UUID, SLPlayerHeads.ProfileData>()

  private fun createLoadingItem(): ItemStack {
    return ItemStack(Material.PLAYER_HEAD).apply {
      itemMeta = itemMeta?.apply {
        displayName(Tools.guiItemComponent("§7読み込み中..."))
        lore(listOf(Tools.guiItemComponent("§7プレイヤーデータを取得中...")))
      }
      Tools.hidePlayerHeadTooltip(this)
    }
  }

  // 保留中のGUI更新タスク (スレッド安全のためConcurrentHashMapを使用)
  private val pendingUpdates = ConcurrentHashMap<ChestGui, BukkitTask>()

  private fun scheduleUpdate(pagePane: PaginatedPane, headStacks: List<ItemStack>, gui: ChestGui) {
    pendingUpdates[gui]?.cancel()
    val task =
        Bukkit.getScheduler()
            .runTaskLater(
                Tools.plugin,
                Runnable {
                  pendingUpdates.remove(gui)
                  val currentPage = pagePane.page
                  pagePane.populateWithItemStacks(headStacks)
                  if (currentPage < pagePane.pages) {
                    pagePane.setPage(currentPage)
                  } else if (pagePane.pages > 0) {
                    pagePane.setPage(pagePane.pages - 1)
                  }
                  gui.update()
                },
                2L,
            )
    pendingUpdates[gui] = task
  }

  private fun loadHeadsAsync(
      uuids: List<UUID>,
      headStacks: MutableList<ItemStack>,
      pagePane: PaginatedPane,
      gui: ChestGui,
  ) {
    val snapshot = snapshotLikes(uuids)
    if (snapshot.isEmpty()) return

    Bukkit.getScheduler()
        .runTaskAsynchronously(
            Tools.plugin,
            Runnable {
              snapshot.forEachIndexed { index, uuid ->
                // 1. キャッシュヒット
                val cached = profileCache[uuid]
                if (cached != null) {
                  Bukkit.getScheduler()
                      .runTask(
                          Tools.plugin,
                          Runnable {
                            headStacks[index] = SLPlayerHeads.createHead(uuid, cached)
                            scheduleUpdate(pagePane, headStacks, gui)
                          },
                      )
                  return@forEachIndexed
                }

                val resolvedName = SLPlayerHeads.resolveName(uuid)

                val playerDBResult =
                    if (SLPlayerHeads.isFloodgatePseudoUUID(uuid)) {
                      null
                    } else {
                      SLPlayerHeads.fetchFromPlayerDB(uuid)
                    }
                if (playerDBResult != null) {
                  profileCache[uuid] = playerDBResult
                  Bukkit.getScheduler()
                      .runTask(
                          Tools.plugin,
                          Runnable {
                            headStacks[index] = SLPlayerHeads.createHead(uuid, playerDBResult)
                            scheduleUpdate(pagePane, headStacks, gui)
                          },
                      )
                  Thread.sleep(50)
                  return@forEachIndexed
                }

                if (resolvedName != null) {
                  val fallback = SLPlayerHeads.ProfileData(resolvedName, null)
                  profileCache[uuid] = fallback
                  Bukkit.getScheduler()
                      .runTask(
                          Tools.plugin,
                          Runnable {
                            headStacks[index] = SLPlayerHeads.createHead(uuid, fallback)
                            scheduleUpdate(pagePane, headStacks, gui)
                          },
                      )
                  return@forEachIndexed
                }

                Bukkit.getScheduler()
                    .runTask(
                        Tools.plugin,
                        Runnable {
                          headStacks[index] =
                              if (SLPlayerHeads.isFloodgatePseudoUUID(uuid)) {
                                SLPlayerHeads.createBedrockFallbackItem()
                              } else {
                                SLPlayerHeads.createUnknownItem()
                              }
                          scheduleUpdate(pagePane, headStacks, gui)
                        },
                    )

                Thread.sleep(50)
              }
            },
        )
  }

  fun createGUI(sign: Sign, slData: SLData, owner: Boolean, isOP: Boolean): ChestGui {
    val gui =
        ChestGui(6, Tools.socialLikesLOGOShort + "&0ID:${slData.id}「&2${slData.title}&0」p1".color())
    gui.cancelClickWithSound()

    val likesSnapshot = snapshotLikes(slData.likes)
    val pagePane = PaginatedPane(9, 5)
    val headStacks =
        java.util.Collections.synchronizedList(
            MutableList(likesSnapshot.size) { createLoadingItem() }
        )
    pagePane.populateWithItemStacks(headStacks)
    gui.addPane(Slot.fromXY(0, 0), pagePane)

    loadHeadsAsync(likesSnapshot, headStacks, pagePane, gui)
    val ownerName = SLPlayerHeads.resolveName(slData.owner) ?: "Unknown"

    val navigation = StaticPane(9, 1)
    navigation.addItem(
        GuiItem(
            ItemStack(Material.RED_WOOL).apply {
              allFlag()
              addText("&f前のページへ", mutableListOf())
            }
        ) { _: InventoryClickEvent? ->
          if (pagePane.page > 0) {
            pagePane.setPage(pagePane.page - 1)
            gui.title =
                Tools.socialLikesLOGOShort +
                    "&0ID:${slData.id}「&2${slData.title}&0」p${pagePane.page+1}".color()
            pagePane.populateWithItemStacks(headStacks)
            gui.update()
          }
        },
        0,
        0,
    )
    navigation.addItem(
        GuiItem(
            ItemStack(Material.GREEN_WOOL).apply {
              allFlag()
              addText("&f次のページへ", mutableListOf())
            }
        ) { _: InventoryClickEvent? ->
          if (pagePane.page < pagePane.pages - 1) {
            pagePane.setPage(pagePane.page + 1)
            gui.title =
                Tools.socialLikesLOGOShort +
                    "&0ID:${slData.id}「&2${slData.title}&0」p${pagePane.page+1}".color()
            pagePane.populateWithItemStacks(headStacks)
            gui.update()
          }
        },
        8,
        0,
    )
    navigation.addItem(
        GuiItem(
            ItemStack(Material.BARRIER).apply {
              allFlag()
              addText("&c閉じる", mutableListOf())
            }
        ) { event: InventoryClickEvent ->
          event.whoClicked.closeInventory()
        },
        4,
        0,
    )
    if (owner || isOP) {
      navigation.addItem(
          GuiItem(
              ItemStack(Material.ENDER_CHEST)
                  .allFlag()
                  .addText("&a詳細設定", mutableListOf("&7Like看板の設定を開きます"))
          ) {
            it.whoClicked.closeInventory()
            SLSignSetting.createGUI(sign, slData).show(it.whoClicked)
          },
          6,
          0,
      )
    }
    navigation.addItem(
        GuiItem(
            ItemStack(Material.PAPER)
                .allFlag()
                .addText(
                    "&f>>&a${slData.title} &rID:${slData.id}",
                    mutableListOf(
                        "&3制作者:&f $ownerName",
                        "&3イイね:&f ${slData.likes.count()}",
                        "&3作成日:&f " +
                            slData.time.format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")),
                    ),
                )
        ) {},
        7,
        0,
    )
    if (owner) {
      val lore = slData.comment.split(',')
      navigation.addItem(
          GuiItem(
              ItemStack(Material.WRITABLE_BOOK)
                  .allFlag()
                  .addText("&fコメントを編集する", mutableListOf("&7現在の状態:").apply { addAll(lore) })
          ) {
            it.whoClicked.closeInventory()
            commentEdit((it.whoClicked as Player), slData)
          },
          1,
          0,
      )
    } else {
      val lore = slData.comment.split(',')
      navigation.addItem(
          GuiItem(
              ItemStack(Material.WRITTEN_BOOK).allFlag().addText("&7コメント", lore.toMutableList())
          ),
          1,
          0,
      )
    }

    // --- 所有者ヘッド: createPlayerHead で統一 ---
    val ownerHeadItem = SLPlayerHeads.createHead(slData.owner, ownerName)

    navigation.addItem(
        GuiItem(
            ownerHeadItem
                .allFlag()
                .addText(
                    "&f${ownerName}さんの建築一覧を見る",
                    mutableListOf("&7この方が建てた他の建築を見れます"),
                )
        ) {
          it.whoClicked.closeInventory()
          UserBuild.createGUI(Bukkit.getOfflinePlayer(slData.owner), (it.whoClicked as Player))
              .show(it.whoClicked)
        },
        5,
        0,
    )
    navigation.addItem(
        GuiItem(
            ItemStack(Material.ACACIA_SIGN).apply {
              allFlag()
              addText("&fリポスト(宣伝)", mutableListOf("&310&fP&7を消費してオンラインプレイヤーへ宣伝します"))
            }
        ) { event: InventoryClickEvent ->
          event.whoClicked.closeInventory()
          val tm =
              Tools.economy()
                  ?: run {
                    Tools.plugin.logger.warning("OyasaiEconomy が利用できません")
                    event.whoClicked.sendMessage(
                        Tools.socialLikesLOGO + "&c内部エラーが発生しました、申し訳ございません。".color()
                    )
                    event.whoClicked.sendMessage(
                        Tools.socialLikesLOGO + "&cError: TM null.".color()
                    )
                    return@GuiItem
                  }
          val player = event.whoClicked as Player
          val bal = tm.balance("token", player.uniqueId)
          if (bal == null) {
            return@GuiItem
          } else {
            if (bal < 10) {
              player.sendMessage(Tools.socialLikesLOGO + "&eポイント不足です!".color())
              return@GuiItem
            } else {
              if (!tm.withdraw("token", player.uniqueId, 10).accepted) {
                player.sendMessage("ポイントを消費できませんでした。")
                return@GuiItem
              }
              player.sendMessage(Tools.socialLikesLOGO + "&e10p消費しました!".color())
            }
          }

          // 通知
          val tpClick = ClickEvent.runCommand("/sociallikes3:sltp ${slData.id}")
          val tpHover = HoverEvent.showText(Tools.legacyComponent("&nクリックでテレポート&rします".color()))
          Bukkit.broadcast(Tools.legacyComponent("&d[${event.whoClicked.name}さんからの宣伝]".color()))
          Bukkit.broadcast(
              Tools.legacyComponent(
                      Tools.socialLikesLOGO +
                          "&f${ownerName}さん&rの「&a${slData.title}&r」を見に行きましょう！".color()
                  )
                  .clickEvent(tpClick)
                  .hoverEvent(tpHover)
          )
          Bukkit.broadcast(
              Tools.legacyComponent("&l&n/sltp ${slData.id}&r".color())
                  .clickEvent(tpClick)
                  .hoverEvent(tpHover)
          )
          Bukkit.broadcast(Component.text(" "))

          PublicityHistory.addData(event.whoClicked.uniqueId, slData.id)

          // イベントログを記録
          val afterJson =
              com.google.gson
                  .Gson()
                  .toJson(mapOf("promoter" to event.whoClicked.uniqueId.toString()))
          com.github.srain3.sociallikes.datas.SLDatabase.recordEvent(
              slData.id,
              "publicized",
              event.whoClicked.uniqueId,
              null,
              afterJson,
          )
          Bukkit.getPluginManager()
              .callEvent(
                  com.github.srain3.sociallikes.api.event.SocialLikesTelemetryEvent(
                      domain = "sociallikes",
                      action = "publicity",
                      actorUuid = event.whoClicked.uniqueId,
                      actorName = event.whoClicked.name,
                      targetUuid = slData.owner,
                      location = slData.loc,
                      entityKey = slData.id.toString(),
                      numVal = 10.0,
                      payload = mapOf("title" to slData.title),
                  )
              )

          // 通知音
          Bukkit.getOnlinePlayers().forEach {
            it.playSound(it, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 2F, 1.15F)
          }
        },
        2,
        0,
    )
    gui.addPane(Slot.fromXY(0, 5), navigation)

    gui.update()
    return gui
  }

  internal fun commentEdit(player: Player, slData: SLData, onSaved: () -> Unit = {}) {
    val item =
        ItemStack(Material.WRITABLE_BOOK)
            .allFlag()
            .addText(
                slData.comment,
                mutableListOf(
                    "&7出力先(右側)にあるこの本をクリックで確定します",
                    "&7普通に閉じた場合はキャンセルです",
                    "&7カンマ(,)で改行扱いします",
                ),
            )
    SocialLikesAnvilInput.open(player, Tools.socialLikesLOGOShort + "&0コメント編集".color(), item) {
        p,
        text ->
      val beforeComment = slData.comment
      slData.comment = text
      Data.save(slData, p.uniqueId)

      val beforeJson = com.google.gson.Gson().toJson(mapOf("comment" to beforeComment))
      val afterJson = com.google.gson.Gson().toJson(mapOf("comment" to text))
      com.github.srain3.sociallikes.datas.SLDatabase.recordEvent(
          slData.id,
          "comment_changed",
          p.uniqueId,
          beforeJson,
          afterJson,
      )

      p.playSound(player, Sound.UI_BUTTON_CLICK, 1F, 1F)
      onSaved()
    }
  }
}
