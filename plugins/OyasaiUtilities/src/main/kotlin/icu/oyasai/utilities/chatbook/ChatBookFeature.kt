package icu.oyasai.utilities.chatbook

import icu.oyasai.utilities.Main
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerEditBookEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BookMeta
import org.bukkit.persistence.PersistentDataType

/** 複数ページの内容を連結し、送信可能な文字列を取り出す。空なら null。 */
internal fun extractMessage(pages: List<String>): String? {
  val text =
      pages.asSequence().map(::sanitizePage).filter { it.isNotEmpty() }.joinToString(" ").trim()
  return text.takeIf { it.isNotEmpty() }
}

/** 1ページ分だけテキストをもってくる。改行は空白　禁止文字除去 */
internal fun sanitizePage(raw: String): String {
  val out = StringBuilder(raw.length)
  var pendingSpace = false
  for (ch in raw) {
    when {
      ch == '\r' || ch == '\n' || ch == '\t' -> pendingSpace = out.isNotEmpty()
      ch == '§' || ch.code < 32 || ch.code == 127 -> Unit
      else -> {
        if (pendingSpace) {
          if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
          pendingSpace = false
        }
        out.append(ch)
      }
    }
  }
  return out.toString().trim()
}

/** 本の色々データ削除 */
internal fun clearBookMeta(meta: BookMeta): BookMeta {
  meta.pages(emptyList())
  meta.title(null)
  meta.author(null)
  meta.generation = null
  return meta
}

/** 付与コマンド　プレイヤー名補完用 */
internal fun completePlayerArgs(args: Array<out String>, players: List<String>): List<String> {
  if (args.size != 1) return emptyList()
  return players.filter { it.startsWith(args[0], ignoreCase = true) }
}

/** chatbook本体 */
class ChatBookFeature(private val plugin: Main) : Listener, CommandExecutor, TabCompleter {
  private val bookKey = NamespacedKey(plugin, "chatbook")
  private val plainText = PlainTextComponentSerializer.plainText()

  /** chatbook機能を有効化 */
  fun enable() {
    val command =
        requireNotNull(plugin.getCommand("chatbook")) { "chatbook is missing from plugin.yml" }
    command.setExecutor(this)
    command.tabCompleter = this
    plugin.server.pluginManager.registerEvents(this, plugin)
  }

  /** 登録済みのイベントリスナーを解除して機能を無効化する。 */
  fun disable() {
    HandlerList.unregisterAll(this)
  }

  /** 識別用タグ付きのチャット本アイテムを生成 */
  fun createBook(): ItemStack {
    val item = ItemStack(Material.WRITABLE_BOOK)
    item.editMeta(BookMeta::class.java) { meta ->
      meta.displayName(Component.text("チャット本").decoration(TextDecoration.ITALIC, false))
      meta.lore(
          listOf(
              Component.text("文字を入力して「完了」または「署名」で送信", NamedTextColor.GRAY)
                  .decoration(TextDecoration.ITALIC, false),
              Component.text("送信後に内容はクリアされます", NamedTextColor.GRAY)
                  .decoration(TextDecoration.ITALIC, false),
          )
      )
      meta.persistentDataContainer.set(bookKey, PersistentDataType.BYTE, 1)
    }
    return item
  }

  /** 指定された BookMeta がチャット本のものか判定 */
  fun isChatBook(meta: BookMeta?): Boolean =
      meta?.persistentDataContainer?.has(bookKey, PersistentDataType.BYTE) == true

  /** 完了　署名時＝＞内容をチャット/コマンドとして送信&本を空に戻す */
  @EventHandler(ignoreCancelled = true)
  fun onEditBook(event: PlayerEditBookEvent) {
    if (!isChatBook(event.previousBookMeta) && !isChatBook(event.newBookMeta)) return

    val message = extractMessage(event.newBookMeta.pages().map(plainText::serialize))
    event.isSigning = false
    event.newBookMeta = clearBookMeta(event.newBookMeta)

    val player = event.player
    plugin.server.scheduler.runTask(
        plugin,
        Runnable {
          if (!player.isOnline) return@Runnable
          player.updateInventory()
          if (message != null) {
            player.chat(message)
          }
        },
    )
  }

  /** 指定プレイヤーまたは実行者にチャット本を付与するコマンドを処理する。 */
  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (args.size > 1 || args.any { it.isBlank() }) return false
    val target =
        if (args.size == 1) {
          Bukkit.getPlayerExact(args[0])
              ?: run {
                sender.sendMessage("プレイヤーがいない: ${args[0]}")
                return true
              }
        } else {
          sender as? Player
              ?: run {
                sender.sendMessage("使用法: /$label <プレイヤー名>")
                return true
              }
        }

    val leftovers = target.inventory.addItem(createBook())
    leftovers.values.forEach { target.world.dropItemNaturally(target.location, it) }

    if (target == sender) {
      sender.sendMessage("チャット本をあげます")
    } else {
      sender.sendMessage("${target.name} にチャット本をあげました")
      target.sendMessage("チャット本をあげます")
    }
    return true
  }

  /** コマンド引数のプレイヤー名タブ補完を返す。 */
  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> = completePlayerArgs(args, Bukkit.getOnlinePlayers().map { it.name })
}
