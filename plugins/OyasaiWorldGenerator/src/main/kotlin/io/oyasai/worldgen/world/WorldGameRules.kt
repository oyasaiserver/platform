package io.oyasai.worldgen.world

import org.bukkit.GameRule
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.World

internal fun gameRule(name: String): GameRule<*>? =
    NamespacedKey.fromString(name.lowercase())?.let(Registry.GAME_RULE::get)

internal fun <T : Any> setRule(world: World, rule: GameRule<T>, value: String?): Boolean {
  val parsed =
      when {
        value == null -> rule.defaultValue
        rule.type == Boolean::class.javaObjectType -> value.lowercase().toBooleanStrictOrNull()
        rule.type == Int::class.javaObjectType -> value.toIntOrNull()
        else -> null
      } ?: return false
  return world.setGameRule(rule, rule.type.cast(parsed))
}
