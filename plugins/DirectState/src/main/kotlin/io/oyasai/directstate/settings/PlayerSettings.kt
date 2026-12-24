package io.oyasai.directstate.settings

import io.oyasai.directstate.edit.replace.TypeReplaceMode
import io.oyasai.directstate.phase.PhaseSession
import io.oyasai.directstate.whisk.WhiskPreviewMode
import io.oyasai.directstate.whisk.WhiskToolType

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
    var connectAdjacentOnPlace: Boolean = false,
    var editSound: Boolean = true,
    var pickBlockState: Boolean = true,
    var pickRelativeDirection: Boolean = false,
    var phaseScale: Double = PhaseSession.DEFAULT_SCALE,
    var phaseMargin: Double = PhaseSession.DEFAULT_MARGIN,
    var phaseGhost: Boolean = true,
    var replacePlacementGuard: Boolean = true,
    var replacePreview: Boolean = true,
    var itemStatePreview: Boolean = false,
    var fastPlaceEnabled: Boolean = false,
    var fastBreakEnabled: Boolean = false,
    var fastPlaceCooldownTicks: Int = 4,
    var fastPlaceRampUpTicks: Int = 0,
    var fastBreakCooldownTicks: Int = 1,
    var fastBreakRampUpTicks: Int = 10,
    var whiskToolType: WhiskToolType = WhiskToolType.MOVE,
    var whiskPreviewMode: WhiskPreviewMode = WhiskPreviewMode.GREEDY,
    var whiskOutlineMaterial: String = "LIGHT_BLUE_STAINED_GLASS",
    var whiskIgnoreAir: Boolean = true,
    var whiskCopyEntities: Boolean = true,
    var whiskCopyBiomes: Boolean = false,
    var whiskShowSelectionBox: Boolean = true,
    var whiskKeepExisting: Boolean = false,
    var whiskMagicRadius: Int? = null,
    var whiskBigStep: Int? = null,
    var whiskExplicitBind: Boolean = true,
    var playerName: String? = null,
)
