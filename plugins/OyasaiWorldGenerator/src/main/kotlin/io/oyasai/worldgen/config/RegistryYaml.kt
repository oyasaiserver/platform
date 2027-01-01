package io.oyasai.worldgen.config

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.bukkit.configuration.file.YamlConfiguration

internal fun loadRegistry(file: File): YamlConfiguration =
    YamlConfiguration().apply {
      options().pathSeparator('\u0000')
      // MV's serialized locations name classes unavailable without Multiverse-Core.
      loadFromString(file.readLines().filterNot { it.trim().startsWith("==:") }.joinToString("\n"))
    }

internal fun YamlConfiguration.saveRegistry(file: File) {
  file.parentFile.mkdirs()
  val temporary = File(file.parentFile, "${file.name}.tmp")
  save(temporary)
  try {
    Files.move(
        temporary.toPath(),
        file.toPath(),
        StandardCopyOption.ATOMIC_MOVE,
        StandardCopyOption.REPLACE_EXISTING,
    )
  } finally {
    temporary.delete()
  }
}
