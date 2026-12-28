package io.oyasai.anybuilder.aircraftbuilder.model

import io.oyasai.anybuilder.runtime.BaseVehicleEntityList
import java.util.LinkedHashSet
import org.bukkit.entity.Player

object AircraftBuilderEntityList : BaseVehicleEntityList<AircraftBuilderEntityData>() {
  override val cache: MutableSet<AircraftBuilderEntityData> = LinkedHashSet()

  fun syncViewerPresentation(player: Player) {
    for (data in cache) {
      data.syncViewerPresentationIfNearby(player)
    }
  }
}
