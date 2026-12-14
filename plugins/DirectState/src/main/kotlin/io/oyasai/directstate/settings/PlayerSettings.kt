package io.oyasai.directstate.settings

import io.oyasai.directstate.edit.replace.TypeReplaceMode
import io.oyasai.directstate.phase.PhaseSession

/** プレイヤーごとの設定値。保存処理はPlayerSettingsStoreが担当する。 */
internal data class PlayerSettings(
    var handEnabled: Boolean = false,
    var updateEnabled: Boolean = false,
    var replacementEnabled: Boolean = false,
    var typeReplacementMode: TypeReplaceMode = TypeReplaceMode.OFF,
    var itemlessModesDisabled: Boolean = false,
    var inverseRotateOnShift: Boolean = true,
    var adjustmentDivisor: Int = 8,
    var forcePlacement: Boolean = true,
    var keepState: Boolean = true,
    var embedCushionInNonFullBlock: Boolean = false,
    var placeThroughSelf: Boolean = false,
    var editSound: Boolean = true,
    var pickBlockState: Boolean = true,
    var pickRelativeDirection: Boolean = false,
    var phaseScale: Double = PhaseSession.DEFAULT_SCALE,
    var phaseMargin: Double = PhaseSession.DEFAULT_MARGIN,
    var phaseGhost: Boolean = true,
    var replacePlacementGuard: Boolean = true,
    var playerName: String? = null,
)
