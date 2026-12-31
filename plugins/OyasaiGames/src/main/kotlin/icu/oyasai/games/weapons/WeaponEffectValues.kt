package icu.oyasai.games.weapons

import kotlin.math.abs

internal data class WeaponPotion(val name: String, val duration: Int, val amplifier: Int)

internal data class WeaponSound(
    val name: String,
    val volume: Float,
    val pitch: Float,
    val delay: Long,
)

/** Pure format conversion kept separate so legacy defaults and malformed values are testable. */
internal object WeaponEffectValues {
  fun sound(value: String): WeaponSound? {
    val parts = value.trim().split('-')
    if (parts.size !in 1..4 || parts[0].isBlank()) return null
    fun number(index: Int, default: Float): Float? =
        parts.getOrNull(index)?.takeIf { it.isNotEmpty() }?.toFloatOrNull()
            ?: if (parts.getOrNull(index).isNullOrEmpty()) default else null
    val volume = number(1, 1f) ?: return null
    val pitch = number(2, 1f) ?: return null
    val delay = parts.getOrNull(3)?.toLongOrNull() ?: if (parts.size < 4) 0L else return null
    if (!volume.isFinite() || !pitch.isFinite() || volume < 0 || pitch < 0 || delay < 0) return null
    return WeaponSound(parts[0].uppercase(), volume, pitch, delay)
  }

  fun chance(percent: Double, roll: Double): Boolean =
      percent.isFinite() && roll >= 0 && roll < 100 && roll < percent

  fun potion(value: String): WeaponPotion? {
    val parts = value.trim().uppercase().split('-')
    val duration = parts.getOrNull(1)?.toIntOrNull()
    val level = parts.getOrNull(2)?.toIntOrNull()
    if (
        parts.size != 3 ||
            parts[0].isBlank() ||
            duration == null ||
            duration < 0 ||
            level == null ||
            level < 1
    )
        return null
    val aliases =
        mapOf(
            "SLOW" to "SLOWNESS",
            "FAST_DIGGING" to "HASTE",
            "INCREASE_DAMAGE" to "STRENGTH",
            "JUMP" to "JUMP_BOOST",
            "CONFUSION" to "NAUSEA",
        )
    return WeaponPotion((aliases[parts[0]] ?: parts[0]).lowercase(), duration, level - 1)
  }

  fun flightBonus(ticks: Int, perTick: Double, maximum: Double): Double {
    if (ticks <= 0) return 0.0
    val bonus = ticks * perTick
    return if (perTick < 0) bonus.coerceAtLeast(-abs(maximum)) else bonus.coerceAtMost(abs(maximum))
  }

  fun multiplier(value: String, type: String): Double =
      value.split(',').firstNotNullOfOrNull {
        val parts = it.trim().split('-')
        if (parts.size == 2 && parts[0].equals(type, true)) parts[1].toDoubleOrNull() else null
      } ?: 1.0

  val soundAliases =
      mapOf(
          "ANVIL_LAND" to "BLOCK_ANVIL_LAND",
          "BAT_TAKEOFF" to "ENTITY_BAT_TAKEOFF",
          "BLAZE_HIT" to "ENTITY_BLAZE_HURT",
          "BURP" to "ENTITY_PLAYER_BURP",
          "CHICKEN_EGG_POP" to "ENTITY_CHICKEN_EGG",
          "CLICK" to "UI_BUTTON_CLICK",
          "DOOR_CLOSE" to "BLOCK_WOODEN_DOOR_CLOSE",
          "DOOR_OPEN" to "BLOCK_WOODEN_DOOR_OPEN",
          "EAT" to "ENTITY_GENERIC_EAT",
          "ENDERDRAGON_HIT" to "ENTITY_ENDER_DRAGON_HURT",
          "ENDERDRAGON_WINGS" to "ENTITY_ENDER_DRAGON_FLAP",
          "ENDERMAN_STARE" to "ENTITY_ENDERMAN_STARE",
          "EXPLODE" to "ENTITY_GENERIC_EXPLODE",
          "FIRE" to "BLOCK_FIRE_AMBIENT",
          "FIRE_IGNITE" to "ITEM_FLINTANDSTEEL_USE",
          "FIZZ" to "BLOCK_FIRE_EXTINGUISH",
          "GHAST_FIREBALL" to "ENTITY_GHAST_SHOOT",
          "GLASS" to "BLOCK_GLASS_BREAK",
          "HURT_FLESH" to "ENTITY_PLAYER_HURT",
          "IRONGOLEM_HIT" to "ENTITY_IRON_GOLEM_HURT",
          "IRONGOLEM_THROW" to "ENTITY_IRON_GOLEM_ATTACK",
          "ITEM_BREAK" to "ENTITY_ITEM_BREAK",
          "ITEM_PICKUP" to "ENTITY_ITEM_PICKUP",
          "LEVEL_UP" to "ENTITY_PLAYER_LEVELUP",
          "NOTE_PIANO" to "BLOCK_NOTE_BLOCK_HARP",
          "NOTE_PLING" to "BLOCK_NOTE_BLOCK_PLING",
          "NOTE_SNARE_DRUM" to "BLOCK_NOTE_BLOCK_SNARE",
          "NOTE_STICKS" to "BLOCK_NOTE_BLOCK_HAT",
          "NOTE_BLOCK_BASS" to "BLOCK_NOTE_BLOCK_BASS",
          "ORB_PICKUP" to "ENTITY_EXPERIENCE_ORB_PICKUP",
          "PISTON_EXTEND" to "BLOCK_PISTON_EXTEND",
          "PISTON_RETRACT" to "BLOCK_PISTON_CONTRACT",
          "SHEEP_IDLE" to "ENTITY_SHEEP_AMBIENT",
          "SHEEP_SHEAR" to "ENTITY_SHEEP_SHEAR",
          "SHOOT_ARROW" to "ENTITY_ARROW_SHOOT",
          "SKELETON_HURT" to "ENTITY_SKELETON_HURT",
          "SKELETON_IDLE" to "ENTITY_SKELETON_AMBIENT",
          "SKELETON_WALK" to "ENTITY_SKELETON_STEP",
          "SLIME_WALK" to "ENTITY_SLIME_SQUISH",
          "VILLAGER_DEATH" to "ENTITY_VILLAGER_DEATH",
          "WITHER_SHOOT" to "ENTITY_WITHER_SHOOT",
          "ZOMBIE_METAL" to "ENTITY_ZOMBIE_ATTACK_IRON_DOOR",
          "ZOMBIE_UNFECT" to "ENTITY_ZOMBIE_VILLAGER_CURE",
          "ZOMBIE_WOOD" to "ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR",
          "ZOMBIE_WOODBREAK" to "ENTITY_ZOMBIE_BREAK_WOODEN_DOOR",
          "ENTITY_EVOCATION_FANGS_ATTACK" to "ENTITY_EVOKER_FANGS_ATTACK",
          "ENTITY_EVOCATION_ILLAGER_PREPARE_SUMMON" to "ENTITY_EVOKER_PREPARE_SUMMON",
          "BLOCK_NOTE_FLUTE" to "BLOCK_NOTE_BLOCK_FLUTE",
          "BLOCK_NOTE_GUITAR" to "BLOCK_NOTE_BLOCK_GUITAR",
          "BLOCK_NOTE_HAT" to "BLOCK_NOTE_BLOCK_HAT",
          "LAVA_POP" to "BLOCK_LAVA_POP",
          "VILLAGER_NO" to "ENTITY_VILLAGER_NO",
      )
}
