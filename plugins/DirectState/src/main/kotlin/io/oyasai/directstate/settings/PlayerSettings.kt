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
    var handDebounceMs: Int = 0,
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
    var replacePreview: Boolean = true,
    var itemStatePreview: Boolean = true,
    var fastPlaceEnabled: Boolean = false,
    var fastBreakEnabled: Boolean = false,
    var fastPlaceCooldownTicks: Int = 3,
    var fastPlaceRampUpTicks: Int = 10,
    var fastBreakCooldownTicks: Int = 1,
    var fastBreakRampUpTicks: Int = 10,
    var playerName: String? = null,
)
