package com.github.srain3.painttools.tools

import icu.oyasai.frames.OyasaiFrames
import org.bukkit.Material
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Player

/** 細々した呼び出し頻度のある便利ボックス */
object ToolBox {
  /** メインクラス[PaintTools]を利用できるようにする変数 */
  lateinit var pl: OyasaiFrames

  fun canModify(frame: ItemFrame, player: Player): Boolean {
    if (pl.canModify(frame, player)) return true
    player.sendMessage("§c[Gakubuchi] §fこの額縁はロックされています。")
    return false
  }

  /**
   * &をMinecraftで使われている装飾用記号(§)に変換して返す
   *
   * @param message 変換したい文字列
   * @return &を§に変換した文字列
   */
  private val AMPERSAND_COLOR_CODE = Regex("&([0-9A-FK-ORXa-fk-orx])")

  fun colorMessage(message: String): String {
    return AMPERSAND_COLOR_CODE.replace(message, "§$1")
  }

  val dyeList =
      listOf(
          Material.WHITE_DYE,
          Material.LIGHT_GRAY_DYE,
          Material.GRAY_DYE,
          Material.BLACK_DYE,
          Material.BROWN_DYE,
          Material.RED_DYE,
          Material.ORANGE_DYE,
          Material.YELLOW_DYE,
          Material.LIME_DYE,
          Material.GREEN_DYE,
          Material.CYAN_DYE,
          Material.LIGHT_BLUE_DYE,
          Material.BLUE_DYE,
          Material.PURPLE_DYE,
          Material.MAGENTA_DYE,
          Material.PINK_DYE,
      )

  fun checkDye(material: Material?): Boolean {
    return dyeList.contains(material ?: return false)
  }
}
