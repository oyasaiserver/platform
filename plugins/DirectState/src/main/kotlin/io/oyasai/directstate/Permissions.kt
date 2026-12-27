package io.oyasai.directstate

import org.bukkit.permissions.Permissible

/** コマンドと機能の権限。dsはすべての機能を含む。 */
internal object Permissions {
  const val ALL = "directstate.ds"
  const val HAND = "directstate.dsh"
  const val REPLACE = "directstate.dsr"
  const val UPDATE = "directstate.dsu"
  const val PHASE = "directstate.dsp"
  const val AIR_PLACE = "directstate.dsap"
  const val FAST_PLACE = "directstate.dsfp"
  const val FAST_BREAK = "directstate.dsfb"
  const val WHISK = "directstate.dsw"
  const val GET_TOOL = "directstate.gettool"
  const val STICK = "directstate.stick"
  const val SIMPLE_STICK = "directstate.sstick"
  const val HOLD_STICK = "directstate.hstick"
  const val HISTORY_OTHER = "directstate.history.other"

  fun has(permissible: Permissible, permission: String) =
      permissible.hasPermission(ALL) || permissible.hasPermission(permission)
}
