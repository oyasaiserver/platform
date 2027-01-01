package io.oyasai.particles.gui

import io.oyasai.particles.item.ParticleItemFactory
import io.oyasai.particles.model.AmbientSoundPreset
import io.oyasai.particles.model.ParticleArea
import io.oyasai.particles.model.ParticleEffectConfig
import io.oyasai.particles.model.ParticlePreset
import io.oyasai.particles.model.PseudoWeather
import io.oyasai.particles.model.TimePreset
import io.oyasai.particles.selection.AreaLimitValidator
import io.oyasai.particles.selection.SelectionManager
import io.oyasai.particles.service.AreaService
import kotlin.test.Test
import kotlin.test.assertEquals
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.mockito.Mockito

class AreaOptionTest {
  @Test
  fun editorAndSelectorRecheckExistenceAndAccessBeforeUpdating() {
    val service = Mockito.mock(AreaService::class.java)
    val manager =
        AreaGuiManager(
            service,
            Mockito.mock(ParticleItemFactory::class.java),
            Mockito.mock(SelectionManager::class.java),
            Mockito.mock(AreaLimitValidator::class.java),
        )
    val player = Mockito.mock(Player::class.java)
    val inventory = Mockito.mock(Inventory::class.java)
    val selector = AreaOptionSelectHolder("area", EffectSelectionCategory.WEATHER)
    selector.slotOptionKeys[1] = "RAIN"
    fun clickBoth() {
      manager.handleEditorClick(
          player,
          AreaEditorHolder("area"),
          inventory,
          AreaGuiManager.SLOT_WEATHER,
          true,
      )
      manager.handleOptionSelectClick(player, selector, 1)
    }

    clickBoth()
    Mockito.verify(player, Mockito.times(2))
        .sendMessage(Component.text("対象のエリアは既に存在しません。", NamedTextColor.RED))
    val area = Mockito.mock(ParticleArea::class.java)
    Mockito.`when`(service.findById("area")).thenReturn(area)
    clickBoth()
    Mockito.verify(player, Mockito.times(2))
        .sendMessage(Component.text("このエリアを編集する権限がありません。", NamedTextColor.RED))
    Mockito.verify(player, Mockito.times(4)).closeInventory()
    Mockito.verify(service, Mockito.times(4)).findById("area")
    Mockito.verifyNoMoreInteractions(service)
    Mockito.verifyNoInteractions(inventory)
  }

  private val initial =
      ParticleEffectConfig(
          particle = ParticlePreset.HEART,
          weather = PseudoWeather.SNOW,
          time = TimePreset.NIGHT,
          sound = AmbientSoundPreset.CAVE,
          density = 4,
          itemDisplayName = "sample",
      )

  @Test
  fun resetChangesOnlyTheRightClickedCategory() {
    assertEquals(
        initial.copy(particle = ParticlePreset.NONE),
        initial.withOption(EffectSelectionCategory.PARTICLE, null),
    )
    assertEquals(
        initial.copy(weather = PseudoWeather.NONE),
        initial.withOption(EffectSelectionCategory.WEATHER, null),
    )
    assertEquals(
        initial.copy(time = TimePreset.DEFAULT),
        initial.withOption(EffectSelectionCategory.TIME, null),
    )
    assertEquals(
        initial.copy(sound = AmbientSoundPreset.NONE),
        initial.withOption(EffectSelectionCategory.SOUND, null),
    )
  }

  @Test
  fun selectionResolvesKeysWithinTheirOwnCategory() {
    assertEquals(
        initial.copy(particle = ParticlePreset.ASH),
        initial.withOption(EffectSelectionCategory.PARTICLE, "ASH"),
    )
    assertEquals(
        initial.copy(weather = PseudoWeather.RAIN),
        initial.withOption(EffectSelectionCategory.WEATHER, "RAIN"),
    )
    assertEquals(
        initial.copy(time = TimePreset.NOON),
        initial.withOption(EffectSelectionCategory.TIME, "NOON"),
    )
    assertEquals(
        initial.copy(sound = AmbientSoundPreset.RAIN),
        initial.withOption(EffectSelectionCategory.SOUND, "RAIN"),
    )
  }
}
