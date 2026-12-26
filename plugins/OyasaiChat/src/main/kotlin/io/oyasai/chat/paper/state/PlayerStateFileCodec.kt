package io.oyasai.chat.paper.state

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.bukkit.configuration.file.YamlConfiguration

// プレイヤー設定のYAML保存・読み込み。
object PlayerStateFileCodec {
  fun load(
      file: File,
      defaultPrivateMessagesEnabled: Boolean,
      defaultJapanizeEnabled: Boolean = true,
      onFailure: (Throwable) -> Unit = {},
  ): PlayerChatState {
    if (!file.exists())
        return PlayerChatState(
            "",
            mutableSetOf(),
            privateMessagesEnabled = defaultPrivateMessagesEnabled,
            japanizeEnabled = defaultJapanizeEnabled,
        )
    return runCatching {
          val yaml = YamlConfiguration().apply { load(file) }
          PlayerChatState(
              languageMode =
                  if (!yaml.getBoolean("japanize-enabled", defaultJapanizeEnabled)) "off"
                  else
                      io.oyasai.chat.common.japanize.LanguageMode.storedMode(
                          yaml.getString("language-mode") ?: "auto"
                      ) ?: "auto",
              activeChannel = yaml.getString("active-channel", "") ?: "",
              joinedChannels = yaml.getStringList("joined-channels").toMutableSet(),
              privateMessagesEnabled =
                  yaml.getBoolean("private-messages-enabled", defaultPrivateMessagesEnabled),
              leftChannels = yaml.getStringList("left-channels").toMutableSet(),
          )
        }
        .getOrElse {
          onFailure(it)
          PlayerChatState(
              "",
              mutableSetOf(),
              privateMessagesEnabled = defaultPrivateMessagesEnabled,
              japanizeEnabled = defaultJapanizeEnabled,
          )
        }
  }

  fun hasJapanizeSetting(file: File): Boolean =
      file.exists() && YamlConfiguration().apply { load(file) }.contains("japanize-enabled")

  fun saveAtomic(
      file: File,
      activeChannel: String,
      joinedChannels: List<String>,
      privateMessagesEnabled: Boolean,
      japanizeEnabled: Boolean = true,
      languageMode: String = if (japanizeEnabled) "auto" else "off",
      leftChannels: List<String> = emptyList(),
  ) {
    val directory = file.parentFile ?: error("Player state file has no parent directory")
    if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory)
        error("could not create ${directory.absolutePath}")
    val yaml =
        YamlConfiguration().apply {
          set("active-channel", activeChannel)
          set("joined-channels", joinedChannels)
          set("left-channels", leftChannels)
          set("private-messages-enabled", privateMessagesEnabled)
          set("japanize-enabled", japanizeEnabled)
          set("language-mode", if (japanizeEnabled) languageMode else "off")
        }
    val temporary = File.createTempFile("${file.nameWithoutExtension}-", ".tmp", directory)
    try {
      yaml.save(temporary)
      try {
        Files.move(
            temporary.toPath(),
            file.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
      } catch (_: AtomicMoveNotSupportedException) {
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
      } catch (_: FileAlreadyExistsException) {
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
      }
    } finally {
      if (temporary.exists()) temporary.delete()
    }
  }
}
