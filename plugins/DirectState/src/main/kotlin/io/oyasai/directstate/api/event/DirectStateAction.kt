package io.oyasai.directstate.api.event

/** Identifiers for committed DirectState actions reported through [DirectStateActionEvent]. */
enum class DirectStateAction(val id: String) {
  HAND_EDIT("hand_edit"),
  REPLACE("replace"),
  UPDATE_SUPPRESS("update_suppress"),
  FORCE_PLACE("force_place"),
  AIR_PLACE("air_place"),
  SLAB_HALF_BREAK("slab_half_break"),
  FAST_PLACE("fast_place"),
  FAST_BREAK("fast_break"),
  PICK_COPY_PLACE("pick_copy_place"),
  WHISK_MOVE("whisk_move"),
  WHISK_CLONE("whisk_clone"),
  WHISK_PASTE("whisk_paste"),
  WHISK_STACK("whisk_stack"),
  WHISK_SMEAR("whisk_smear"),
  WHISK_EXTRUDE("whisk_extrude"),
  WHISK_SCALE("whisk_scale"),
  UNDO("undo"),
  REDO("redo");

  companion object {
    private val byId = entries.associateBy(DirectStateAction::id)

    /** Resolves an action by its stable lowercase [id], or returns `null` if unknown. */
    @JvmStatic fun fromId(id: String): DirectStateAction? = byId[id]
  }
}
