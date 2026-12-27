package io.oyasai.anybuilder.schematic

import com.sk89q.worldedit.WorldEdit
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.extent.clipboard.Clipboard
import com.sk89q.worldedit.extent.clipboard.io.BuiltInClipboardFormat
import com.sk89q.worldedit.session.SessionOwner
import com.sk89q.worldedit.util.formatting.text.TextComponent
import io.oyasai.toolbox.Tools
import java.io.File
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.bukkit.entity.Player

object BuilderSchematic {
  /** クリップボードを保存する。保存しなかったときは理由を本人へ伝えて false を返す。 */
  fun saveFile(
      sender: Player,
      dataName: String,
      builderPath: String,
      fileName: String,
      onSaved: ((Clipboard) -> Unit)? = null,
  ): Boolean {
    val we = WorldEdit.getInstance()
    if (we == null) {
      sender.sendMessage("WorldEdit読み込み失敗")
      return false
    }

    val actor = BukkitAdapter.adapt(sender)
    val localSession = we.sessionManager.get(actor as SessionOwner)

    val clipboardHolder =
        localSession.getExistingClipboard()
            ?: run {
              actor.printError(TextComponent.of("Your clipboard is empty."))
              return false
            }

    val clipboard =
        clipboardHolder.getClipboards().firstOrNull()
            ?: run {
              actor.printError(TextComponent.of("Your clipboard is empty."))
              return false
            }
    val region = clipboard.region
    sender.sendMessage("${region.width}x${region.height}x${region.length}")

    val plugin = requireNotNull(Tools.pl) { "Plugin is not initialized" }
    val dir = File(plugin.dataFolder, "$builderPath/$dataName")
    if (!dir.exists()) {
      dir.mkdirs()
    }

    val file = File(dir, fileName)

    replaceFile(file) { output ->
      BuiltInClipboardFormat.SPONGE_V3_SCHEMATIC.getWriter(output).use { writer ->
        writer.write(clipboard)
      }
    }

    onSaved?.invoke(clipboard)
    return true
  }

  /** 書き終えてから置き換える。途中で失敗しても、前の内容を残す。 */
  internal fun replaceFile(file: File, write: (OutputStream) -> Unit) {
    val temporary = File(file.parentFile, "${file.name}.tmp")
    try {
      temporary.outputStream().use(write)
      Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    } finally {
      temporary.delete()
    }
  }
}
