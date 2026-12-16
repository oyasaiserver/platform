package icu.oyasai.games

import java.lang.reflect.Modifier
import java.util.Locale
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.Sound

private val legacySoundsByFieldName: Map<String, Sound> by lazy {
  Sound::class
      .java
      .fields
      .asSequence()
      .filter { Modifier.isStatic(it.modifiers) && Sound::class.java.isAssignableFrom(it.type) }
      .mapNotNull { field -> (field.get(null) as? Sound)?.let { field.name to it } }
      .toMap()
}

internal fun resolveSound(raw: String): Sound? {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return null
  legacySoundsByFieldName[trimmed]?.let {
    return it
  }
  legacySoundsByFieldName[trimmed.uppercase(Locale.ROOT)]?.let {
    return it
  }
  val key = NamespacedKey.fromString(trimmed.lowercase(Locale.ROOT)) ?: return null
  return runCatching { Registry.SOUNDS.get(key) }.getOrNull()
}
