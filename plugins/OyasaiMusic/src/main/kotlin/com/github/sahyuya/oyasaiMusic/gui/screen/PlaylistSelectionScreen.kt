package com.github.sahyuya.oyasaiMusic.gui

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.github.sahyuya.oyasaiMusic.db.PlaylistRepository.AddSongResult
import com.github.sahyuya.oyasaiMusic.db.PlaylistRepository.Companion.MAX_PLAYLISTS
import com.github.sahyuya.oyasaiMusic.db.SocialRepository.FavoriteResult
import com.github.sahyuya.oyasaiMusic.model.Playlist
import com.github.sahyuya.oyasaiMusic.model.Song
import com.github.sahyuya.oyasaiMusic.util.MusicText
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent

/**
 * お気に入り♪プレイリスト選択画面（UI/UX設計書、参照画像6枚目）。 楽曲一覧・楽曲詳細から「お気に入り/プレイリストへ追加」しようとした際に開く選択画面
 * （左列緑タブから直接開く[FavoritesPlaylistsScreen]とは別物）。
 *
 * 背景装飾は使わず、5×8の40枠をすべて使用する。1ページ目の戻る操作は 下段の「前のページ」欄を矢印に置き換えて提供する。
 */
class PlaylistSelectionScreen(
    private val plugin: OyasaiMusic,
    private val menuManager: MenuManager,
    viewer: Player,
    private val targetSong: Song,
) : BaseGridMenu(viewer, Component.text("お気に入り♪プレイリスト選択")) {

  companion object {
    private const val PAGE_SIZE = 40
    val SLOTS: List<Int> = ContentGrid.SLOTS
  }

  private var playlists: List<Playlist> = emptyList()
  private var page = 0
  private val canCreate
    get() = playlists.size < MAX_PLAYLISTS

  private val lastPage
    get() = (playlists.size + if (canCreate) 1 else 0) / PAGE_SIZE

  init {
    if (!targetSong.released) {
      GuiFeedback.invalid(viewer, "非公開の楽曲はお気に入り・プレイリストへ追加できません")
      menuManager.openPrevious(viewer)
    } else reload()
  }

  override fun refresh() = reload()

  private fun reload() {
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val list = plugin.playlistRepository.listByOwner(viewer.uniqueId)
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        playlists = list
                        page = page.coerceAtMost(lastPage)
                        render()
                      },
                  )
            },
        )
  }

  private fun render() {
    val state = plugin.controllerStateService.stateFor(viewer.uniqueId)
    GuiChrome.render(
        inventory,
        null,
        state,
        sortLabel = "-",
        viewer = viewer,
        plugin = plugin,
        actionModeCategory = null,
    )
    SLOTS.forEachIndexed { index, slot ->
      val globalIndex = page * PAGE_SIZE + index
      inventory.setItem(slot, selectionItem(globalIndex))
    }
    if (page == 0) inventory.setItem(ControllerSlots.PAGE_PREV, GuiChrome.backControllerButton())
    if (page == lastPage) inventory.setItem(ControllerSlots.PAGE_NEXT, null)
  }

  private fun selectionItem(globalIndex: Int): org.bukkit.inventory.ItemStack? =
      when {
        globalIndex == 0 ->
            GuiItemBuilder(Material.NETHER_STAR)
                .name(Component.text("お気に入りに追加", NamedTextColor.LIGHT_PURPLE))
                .lore(
                    Component.text("「", NamedTextColor.GRAY)
                        .append(MusicText.display(targetSong.title, NamedTextColor.GRAY))
                        .append(Component.text("」を追加"))
                )
                .build()
        globalIndex in 1..playlists.size ->
            playlists[globalIndex - 1].let { playlist ->
              GuiItemBuilder(Material.CHISELED_BOOKSHELF)
                  .name(MusicText.display(playlist.name, NamedTextColor.YELLOW))
                  .lore(Component.text("${playlist.songCount} 曲", NamedTextColor.GRAY))
                  .build()
            }
        globalIndex == playlists.size + 1 && canCreate ->
            GuiItemBuilder(Material.WRITABLE_BOOK)
                .name(Component.text("+ 新規プレイリストを作成して追加", NamedTextColor.GREEN))
                .build()
        else -> null
      }

  override fun onClick(event: InventoryClickEvent) {
    if (!SongAccess.canSocial(plugin, viewer, targetSong)) {
      viewer.sendMessage("§cこの曲へのアクセス権がありません。")
      return
    }
    val slot = event.rawSlot
    if (slot == ControllerSlots.PAGE_PREV) {
      if (page > 0) {
        page--
        render()
      } else menuManager.openPrevious(viewer)
      return
    }
    if (slot == ControllerSlots.PAGE_NEXT) {
      if (page < lastPage) {
        page++
        render()
      }
      return
    }
    if (NavTabRouter.handle(slot, null, null, plugin, menuManager, viewer)) return
    if (plugin.playbackController.handleControllerClick(slot, viewer)) return

    val slotIndex = SLOTS.indexOf(slot)
    if (slotIndex == -1) return
    val index = page * PAGE_SIZE + slotIndex

    if (index == 0) {
      addToFavorites()
      return
    }
    val playlistIndex = index - 1
    val playlist = playlists.getOrNull(playlistIndex)
    if (playlist != null) {
      addToPlaylist(playlist)
    } else if (index == playlists.size + 1 && canCreate) {
      createPlaylistAndAdd()
    }
  }

  private fun addToFavorites() {
    val songId = targetSong.id ?: return
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val result =
                  plugin.socialRepository.addFavorite(
                      viewer.uniqueId,
                      songId,
                      targetSong.recordIdentity,
                  )
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        viewer.sendMessage(
                            when (result) {
                              FavoriteResult.ADDED ->
                                  "§aお気に入りに追加しました: ${MusicText.legacy(targetSong.title)}"
                              FavoriteResult.ALREADY_ADDED -> "§7既にお気に入り済みです。"
                              FavoriteResult.STALE_SONG -> "§c楽曲が変更または削除されました。画面を開き直してください。"
                            }
                        )
                        menuManager.openPrevious(viewer)
                      },
                  )
            },
        )
  }

  private fun addToPlaylist(playlist: Playlist) {
    val songId = targetSong.id ?: return
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val result =
                  plugin.playlistRepository.addSong(
                      requireNotNull(playlist.id),
                      viewer.uniqueId,
                      songId,
                      targetSong.recordIdentity,
                  )
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        viewer.sendMessage(
                            when (result) {
                              AddSongResult.ADDED ->
                                  "§a「${MusicText.legacy(playlist.name)}」に追加しました: ${MusicText.legacy(targetSong.title)}"
                              AddSongResult.ALREADY_ADDED -> "§7既に追加済みです。"
                              AddSongResult.STALE_TARGET -> "§c楽曲またはプレイリストが変更・削除されました。"
                            }
                        )
                        menuManager.openPrevious(viewer)
                      },
                  )
            },
        )
  }

  private fun createPlaylistAndAdd() {
    AnvilTextInputSession.open(
        plugin,
        viewer,
        Component.text("新しいプレイリスト名"),
        formattedName = true,
    ) { name ->
      Bukkit.getScheduler()
          .runTaskAsynchronously(
              plugin,
              Runnable {
                val playlistId = plugin.playlistRepository.create(viewer.uniqueId, name)
                val songId = targetSong.id
                val result =
                    if (playlistId != null && songId != null)
                        plugin.playlistRepository.addSong(
                            playlistId,
                            viewer.uniqueId,
                            songId,
                            targetSong.recordIdentity,
                        )
                    else null
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        Runnable {
                          viewer.sendMessage(
                              when {
                                playlistId == null -> "§cプレイリストは最大${MAX_PLAYLISTS}個まで作成できます。"
                                result == AddSongResult.ADDED ->
                                    "§aプレイリスト「${MusicText.legacy(name)}」を作成し、「${MusicText.legacy(targetSong.title)}」を追加しました。"
                                else ->
                                    "§eプレイリスト「${MusicText.legacy(name, 'e')}」を作成しました。楽曲が変更・削除されたため追加できませんでした。"
                              }
                          )
                          menuManager.openPrevious(viewer)
                        },
                    )
              },
          )
    }
  }
}
