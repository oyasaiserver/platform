package icu.oyasai.games.bedwars

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.*
import org.bukkit.entity.*
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.inventory.*
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Vector3f

internal class BedWarsGenerators(
    private val currentFiles: () -> BedWarsFiles,
    private val worldObjects: BedWarsWorld,
) {
  private val files
    get() = currentFiles()

  fun resourceInterval(match: BwMatch, index: Int): Double {
    val generator = match.config.generators[index]
    return generatorIntervalTicks(
        files.config.getDouble(
            "resources.${generator.type}.interval",
            when (generator.type) {
              "iron" -> 2.5
              "gold" -> 8.0
              "diamond" -> 30.0
              else -> 60.0
            },
        ),
        match.generatorLevel[index],
    ) / 20.0
  }

  fun configuredSchedule(): Map<String, Int> {
    val configured =
        files.sba
            .getConfigurationSection("upgrades.time")
            ?.getKeys(false)
            ?.associateWith { files.sba.getInt("upgrades.time.$it") }
            .orEmpty()
    return effectiveGeneratorSchedule(configured)
  }

  private fun generatorCap(generator: BwGenerator, tier: Int): Int {
    if (generator.maxSpawnedResources >= 0) return generator.maxSpawnedResources
    val roman = listOf("I", "II", "III", "IV")[tier.coerceIn(1, 4) - 1]
    val key =
        generator.type.replaceFirstChar { it.uppercaseChar() } +
            if (generator.type in setOf("diamond", "emerald")) "-$roman" else ""
    return files.sba.getInt("upgrades.limit.$key", defaultGeneratorCap(generator.type))
  }

  private fun nearbyResourceCount(match: BwMatch, generator: BwGenerator): Int {
    val location = generator.point.location()
    val material = BedWarsShop.resource(generator.type)
    return location.world!!
        .getNearbyEntities(location, 2.0, 2.0, 2.0)
        .filterIsInstance<Item>()
        .filter {
          it.itemStack.type == material &&
              it.persistentDataContainer.get(worldObjects.entityKey, PersistentDataType.STRING) ==
                  match.id
        }
        .sumOf { it.itemStack.amount }
  }

  fun afterPickup(p: BwMember, event: EntityPickupItemEvent) {
    if (files.config.getBoolean("reset-full-spawner-countdown-after-picking", true)) {
      p.match.config.generators.forEachIndexed { i, g ->
        if (
            p.match.generatorFull[i] &&
                g.point.location().distanceSquared(event.item.location) <= 4.0 &&
                event.item.itemStack.type == BedWarsShop.resource(g.type)
        ) {
          val cap = generatorCap(g, p.match.generatorTier[i])
          val remaining =
              nearbyResourceCount(p.match, g) - (event.item.itemStack.amount - event.remaining)
          if (cap >= 0 && remaining < cap) {
            p.match.generatorFull[i] = false
            p.match.generatorNext[i] = p.match.elapsed + resourceInterval(p.match, i)
          }
        }
      }
    }
  }

  fun generate(match: BwMatch) {
    val schedule = configuredSchedule()
    val teamNames = match.config.teams.map { it.name }
    val hologramEnabled = files.sba.getBoolean("floating-generator.enabled", true)
    val baseHeight = files.sba.getDouble("floating-generator.height", 2.5)
    for ((index, generator) in match.config.generators.withIndex()) {
      val tier =
          if (files.sba.getBoolean("upgrades.timer-upgrades-enabled", true))
              timedGeneratorLevel(generator.type, match.elapsed.toInt(), schedule)
          else 1
      val forgeTeam =
          generator.team?.let { resolveBwName(it, teamNames) }
              ?: match.config.teams
                  .minByOrNull { t ->
                    t.spawn.location().distanceSquared(generator.point.location())
                  }
                  ?.name
      val forgeLevel =
          if (generator.type in setOf("iron", "gold")) match.upgrades[forgeTeam]?.get("forge") ?: 0
          else 0
      val previousTier = match.generatorTier[index]
      val nextSpeed =
          generatorSpeedMultiplier(generator.type, tier, forgeLevel, generator.startLevel)
      if (tier != previousTier) {
        match.generatorTier[index] = tier
        match.generatorLevel[index] = nextSpeed
        match.generatorNext[index] =
            minOf(match.generatorNext[index], match.elapsed + resourceInterval(match, index))
        if (
            files.sba.getBoolean("upgrades.show-upgrade-message", true) &&
                match.announcedTiers.add(generator.type to tier)
        ) {
          val roman = listOf("I", "II", "III", "IV")[tier.coerceIn(1, 4) - 1]
          val label =
              when (generator.type) {
                "diamond" -> "§bダイヤモンドジェネレーター"
                "emerald" -> "§2エメラルドジェネレーター"
                else -> generator.type
              }
          broadcast(match, "$label §eが §cTier $roman §eにアップグレードされました！")
          match.members.values.forEach {
            it.player.playSound(it.player.location, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f)
          }
        }
      } else if (nextSpeed != match.generatorLevel[index]) {
        match.generatorLevel[index] = nextSpeed
        match.generatorNext[index] =
            minOf(match.generatorNext[index], match.elapsed + resourceInterval(match, index))
      }

      val location = generator.point.location()
      val material = BedWarsShop.resource(generator.type)
      val nearby = nearbyResourceCount(match, generator)
      val cap = generatorCap(generator, tier)
      val full = cap >= 0 && nearby >= cap
      if (full) {
        match.generatorFull[index] = true
      } else {
        if (match.generatorFull[index]) {
          match.generatorFull[index] = false
          match.generatorNext[index] = match.elapsed + resourceInterval(match, index)
        }
        var drops = 0
        var curNearby = nearby
        while (match.elapsed >= match.generatorNext[index] && drops < 4) {
          val spawn = if (cap >= 0) minOf(1, (cap - curNearby).coerceAtLeast(0)) else 1
          if (spawn > 0) {
            worldObjects.drop(match, location, ItemStack(material, spawn), true)
            curNearby += spawn
          }
          match.generatorNext[index] += resourceInterval(match, index)
          drops++
          if (cap >= 0 && curNearby >= cap) {
            match.generatorFull[index] = true
            break
          }
        }
        if (match.elapsed >= match.generatorNext[index]) {
          match.generatorNext[index] = match.elapsed + resourceInterval(match, index)
        }
      }

      if (hologramEnabled && generator.hologramEnabled) {
        ensureDisplay(match, index, generator, baseHeight)
        match.floatingDisplays[index]?.let { floating ->
          if (floating.isValid) {
            val angle = ((match.elapsed * 1.8) % (Math.PI * 2.0)).toFloat()
            val bob = (kotlin.math.sin(match.elapsed * 2.5) * 0.12).toFloat()
            floating.interpolationDuration = 5
            floating.interpolationDelay = 0
            floating.transformation =
                Transformation(
                    Vector3f(0f, bob, 0f),
                    AxisAngle4f(angle, 0f, 1f, 0f),
                    Vector3f(0.65f, 0.65f, 0.65f),
                    AxisAngle4f(),
                )
          }
        }
        match.displays[index]?.let { text ->
          if (text.isValid) {
            val roman = listOf("I", "II", "III", "IV")[tier.coerceIn(1, 4) - 1]
            val title =
                when (generator.type) {
                  "diamond" -> "§b§lダイヤモンド"
                  "emerald" -> "§2§lエメラルド"
                  "gold" -> "§6金"
                  else -> "§f鉄"
                }
            val status =
                if (full) "§c§l満杯"
                else
                    "§e残り §c${kotlin.math.ceil((match.generatorNext[index] - match.elapsed).coerceAtLeast(0.0)).toInt()} §e秒"
            text.text(
                LegacyComponentSerializer.legacySection()
                    .deserialize("§eTier §c$roman\n$title\n$status")
            )
          }
        }
      }
    }

    // Hypixel Forge Level 3/4 spawns Emeralds at each team's base generator.
    match.config.teams.forEach { t ->
      val forgeLevel = match.upgrades[t.name]?.get("forge") ?: 0
      if (forgeLevel < 3) return@forEach
      if (match.rules.fighters.values.none { it.team == t.name && it.active }) return@forEach
      val interval = if (forgeLevel >= 4) 40.0 else 60.0
      val cap = if (forgeLevel >= 4) 4 else 2
      val next =
          match.baseEmeraldNext
              .getOrPut(t.name) { match.elapsed + interval }
              .let { minOf(it, match.elapsed + interval) }
      match.baseEmeraldNext[t.name] = next
      if (match.elapsed >= next) {
        val baseGen =
            match.config.generators
                .firstOrNull {
                  it.type in setOf("iron", "gold") &&
                      resolveBwName(it.team.orEmpty(), teamNames) == t.name
                }
                ?.point
                ?.location()
                ?: match.config.generators
                    .filter { it.type in setOf("iron", "gold") }
                    .minByOrNull { it.point.location().distanceSquared(t.spawn.location()) }
                    ?.point
                    ?.location()
        if (baseGen != null) {
          val nearby =
              baseGen.world!!
                  .getNearbyEntities(baseGen, 2.0, 2.0, 2.0)
                  .filterIsInstance<Item>()
                  .filter {
                    it.itemStack.type == Material.EMERALD &&
                        it.persistentDataContainer.get(
                            worldObjects.entityKey,
                            PersistentDataType.STRING,
                        ) == match.id
                  }
                  .sumOf { it.itemStack.amount }
          if (nearby < cap) worldObjects.drop(match, baseGen, ItemStack(Material.EMERALD, 1), true)
        }
        match.baseEmeraldNext[t.name] = match.elapsed + interval
      }
    }
  }

  private fun ensureDisplay(
      match: BwMatch,
      index: Int,
      generator: BwGenerator,
      height: Double,
  ) {
    val existingText = match.displays[index]
    val existingFloating = match.floatingDisplays[index]
    if (existingText?.isValid == true && existingFloating?.isValid == true) return
    val defaultMapping =
        when (generator.type) {
          "diamond" -> "DIAMOND_BLOCK"
          "emerald" -> "EMERALD_BLOCK"
          else -> null
        }
    val mapping =
        files.sba.getString(
            "floating-generator.mapping.${BedWarsShop.resource(generator.type).name}"
        ) ?: defaultMapping ?: return
    val material = Material.matchMaterial(mapping) ?: return
    val point = generator.point.location().add(0.0, height, 0.0)
    if (existingFloating == null || !existingFloating.isValid) {
      val floating = point.world!!.spawn(point, ItemDisplay::class.java)
      floating.setItemStack(ItemStack(material))
      floating.billboard = Display.Billboard.FIXED
      floating.interpolationDuration = 5
      floating.interpolationDelay = 0
      floating.transformation =
          Transformation(
              Vector3f(0f, 0f, 0f),
              AxisAngle4f(),
              Vector3f(0.65f, 0.65f, 0.65f),
              AxisAngle4f(),
          )
      worldObjects.own(match, floating)
      match.floatingDisplays[index] = floating
    }
    if (existingText == null || !existingText.isValid) {
      val text = point.world!!.spawn(point.clone().add(0.0, 0.85, 0.0), TextDisplay::class.java)
      text.billboard = Display.Billboard.CENTER
      text.text(LegacyComponentSerializer.legacySection().deserialize(generator.type))
      worldObjects.own(match, text)
      match.displays[index] = text
    }
  }

  fun createDisplays(match: BwMatch) {
    if (!files.sba.getBoolean("floating-generator.enabled", true)) return
    val height = files.sba.getDouble("floating-generator.height", 2.5)
    for ((index, generator) in match.config.generators.withIndex()) {
      if (!generator.hologramEnabled) continue
      ensureDisplay(match, index, generator, height)
    }
  }
}
