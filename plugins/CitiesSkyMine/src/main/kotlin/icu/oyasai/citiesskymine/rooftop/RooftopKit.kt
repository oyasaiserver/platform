package icu.oyasai.citiesskymine.rooftop

internal data class Cell(val x: Int, val z: Int)

/** Coordinates are local to a roof or a part. The first layer above the roof is y = 1. */
internal data class Voxel(val x: Int, val y: Int, val z: Int, val state: String)

internal enum class Density {
  LOW,
  MEDIUM,
  HIGH,
}

internal enum class Preset {
  OFFICE,
  APARTMENT,
  COMMERCIAL,
  FACTORY,
  HIGHRISE,
}

internal enum class Kind {
  AC,
  AC_BANK,
  CHILLER,
  DUCT,
  CUBICLE,
  SWITCHBOARD,
  TOWER_TANK,
  TANK,
  MAST,
  LIGHTNING,
  SOLAR,
  PENTHOUSE,
  HATCH,
  RAILING,
}

/** The optional connection is on the north edge at y = 3, above two clear walking blocks. */
internal data class Part(
    val kind: Kind,
    val width: Int,
    val depth: Int,
    val blocks: List<Voxel>,
    val port: Cell?,
)

internal object Kit {
  const val PIPE = "minecraft:polished_andesite"

  fun priority(preset: Preset): List<Kind> =
      when (preset) {
        Preset.OFFICE -> listOf(Kind.PENTHOUSE, Kind.CUBICLE, Kind.CHILLER, Kind.TANK)
        Preset.APARTMENT -> listOf(Kind.PENTHOUSE, Kind.TOWER_TANK, Kind.SWITCHBOARD)
        Preset.COMMERCIAL -> listOf(Kind.PENTHOUSE, Kind.CHILLER, Kind.CUBICLE, Kind.TANK)
        Preset.FACTORY -> listOf(Kind.PENTHOUSE, Kind.CUBICLE, Kind.TOWER_TANK, Kind.CHILLER)
        Preset.HIGHRISE ->
            listOf(Kind.PENTHOUSE, Kind.TANK, Kind.CUBICLE, Kind.MAST, Kind.LIGHTNING)
      }

  // Repeated entries give the common equipment of each building a larger share.
  fun pool(preset: Preset): List<Kind> =
      when (preset) {
        Preset.OFFICE ->
            listOf(
                Kind.AC_BANK,
                Kind.AC_BANK,
                Kind.AC,
                Kind.DUCT,
                Kind.SOLAR,
                Kind.MAST,
                Kind.RAILING,
            )
        Preset.APARTMENT ->
            listOf(
                Kind.AC,
                Kind.AC,
                Kind.AC_BANK,
                Kind.SOLAR,
                Kind.SOLAR,
                Kind.RAILING,
                Kind.LIGHTNING,
            )
        Preset.COMMERCIAL ->
            listOf(
                Kind.CHILLER,
                Kind.AC_BANK,
                Kind.DUCT,
                Kind.DUCT,
                Kind.SWITCHBOARD,
                Kind.AC,
                Kind.SOLAR,
            )
        Preset.FACTORY ->
            listOf(
                Kind.CHILLER,
                Kind.DUCT,
                Kind.DUCT,
                Kind.TANK,
                Kind.SOLAR,
                Kind.SWITCHBOARD,
                Kind.LIGHTNING,
            )
        Preset.HIGHRISE ->
            listOf(
                Kind.AC_BANK,
                Kind.CHILLER,
                Kind.MAST,
                Kind.AC,
                Kind.LIGHTNING,
                Kind.RAILING,
                Kind.DUCT,
            )
      }

  private const val GRILLE = "waxed_oxidized_copper_grate"
  private const val LID = "iron_trapdoor[facing=north,half=bottom]"
  private const val VENT = "iron_trapdoor[facing=south,half=bottom,open=true]"
  private const val CAP = "smooth_stone_slab[type=bottom]"
  private const val STEEL = "iron_block"
  private const val FRAME = "polished_andesite"

  private class Model {
    val blocks = mutableListOf<Voxel>()

    fun put(x: Int, y: Int, z: Int, state: String) {
      blocks.add(Voxel(x, y, z, "minecraft:$state"))
    }

    fun post(x: Int, z: Int, levels: IntRange, state: String) {
      for (y in levels) put(x, y, z, state)
    }

    fun condenser(x: Int) {
      put(x, 1, 0, GRILLE)
      put(x + 1, 1, 0, STEEL)
      put(x, 2, 0, LID)
      put(x + 1, 2, 0, CAP)
    }
  }

  private fun part(
      kind: Kind,
      width: Int,
      depth: Int,
      portX: Int? = null,
      draw: Model.() -> Unit,
  ): Part = Part(kind, width, depth, Model().apply(draw).blocks, portX?.let { Cell(it, 0) })

  val parts: Map<Kind, Part> =
      listOf(
              part(Kind.AC, 2, 1) { condenser(0) },
              part(Kind.AC_BANK, 5, 1, 2) {
                condenser(0)
                condenser(3)
                post(2, 0, 1..3, FRAME)
              },
              part(Kind.CHILLER, 5, 3, 2) {
                for (x in 0..4) for (z in 0..2) {
                  val fan = z == 1 && x % 2 == 1
                  put(x, 1, z, FRAME)
                  put(x, 2, z, if (fan || z == 2) GRILLE else STEEL)
                  put(
                      x,
                      3,
                      z,
                      when {
                        fan -> LID
                        x == 2 && z == 0 -> FRAME
                        else -> CAP
                      },
                  )
                }
              },
              part(Kind.DUCT, 3, 2) {
                for (x in 0..2) {
                  put(x, 1, 0, FRAME)
                  put(x, 2, 0, "smooth_quartz_stairs[facing=north,half=top]")
                  put(x, 2, 1, VENT)
                }
              },
              part(Kind.CUBICLE, 4, 2, 0) {
                for (x in 0..3) {
                  post(x, 0, 1..2, if (x == 0) FRAME else "light_gray_concrete")
                  put(x, 1, 1, if (x == 0) STEEL else GRILLE)
                  put(x, 2, 1, if (x == 0) "yellow_concrete" else STEEL)
                  put(x, 3, 0, if (x == 0) FRAME else CAP)
                  put(x, 3, 1, CAP)
                }
              },
              part(Kind.SWITCHBOARD, 2, 1) {
                post(0, 0, 1..2, STEEL)
                put(1, 1, 0, "gray_concrete")
                put(1, 2, 0, "yellow_concrete")
                for (x in 0..1) put(x, 3, 0, CAP)
              },
              part(Kind.TOWER_TANK, 5, 5, 2) {
                for (x in 1..3 step 2) for (z in 1..3 step 2) post(x, z, 1..3, FRAME)
                post(2, 0, 1..3, FRAME)
                for (x in 0..4) for (z in 0..4) {
                  if ((x == 0 || x == 4) && (z == 0 || z == 4)) continue
                  put(x, 4, z, "light_blue_concrete")
                  put(x, 5, z, STEEL)
                  put(x, 6, z, if (x == 2 && z == 2) LID else CAP)
                }
              },
              part(Kind.TANK, 3, 3, 1) {
                for (x in 0..2) for (z in 0..2) {
                  if (x != 1 && z != 1) put(x, 1, z, FRAME)
                  put(x, 2, z, "light_blue_concrete")
                  put(x, 3, z, if (x == 1 && z == 0) FRAME else STEEL)
                  put(x, 4, z, if (x == 1 && z == 1) LID else CAP)
                }
              },
              part(Kind.MAST, 3, 3) {
                put(1, 1, 1, FRAME)
                post(1, 1, 2..6, "iron_bars")
                for (x in 0..2) {
                  put(x, 7, 1, STEEL)
                  if (x != 1) put(x, 8, 1, "end_rod[facing=up]")
                }
                put(1, 7, 0, "end_rod[facing=north]")
                put(1, 7, 2, "end_rod[facing=south]")
                post(1, 1, 8..9, "iron_bars")
                put(1, 10, 1, "red_stained_glass")
              },
              part(Kind.LIGHTNING, 1, 1) {
                put(0, 1, 0, STEEL)
                post(0, 0, 2..3, "iron_bars")
                put(0, 4, 0, "waxed_lightning_rod[facing=up]")
              },
              part(Kind.SOLAR, 4, 3) {
                for (x in 0..3) {
                  if (x == 0 || x == 3) {
                    post(x, 0, 1..2, FRAME)
                    put(x, 1, 1, FRAME)
                  } else {
                    put(x, 2, 0, "smooth_stone_slab[type=top]")
                    put(x, 1, 1, "smooth_stone_slab[type=top]")
                  }
                  put(x, 3, 0, "blue_stained_glass")
                  put(x, 2, 1, "tinted_glass")
                  put(x, 1, 2, "polished_blackstone_stairs[facing=north,half=bottom]")
                }
              },
              part(Kind.PENTHOUSE, 6, 5, 2) {
                for (x in 0..5) for (z in 0..4) {
                  val entrance = (x == 2 || x == 3) && z == 4
                  if (x == 0 || x == 5 || z == 0 || z == 4) {
                    if (!entrance) post(x, z, 1..2, "white_concrete")
                    put(
                        x,
                        3,
                        z,
                        when {
                          x == 2 && z == 0 -> FRAME
                          entrance -> "sea_lantern"
                          z in 1..3 -> "gray_stained_glass"
                          else -> "white_concrete"
                        },
                    )
                  }
                  put(x, 4, z, CAP)
                }
              },
              part(Kind.HATCH, 2, 1, 0) {
                post(0, 0, 1..3, FRAME)
                put(1, 1, 0, LID)
              },
              part(Kind.RAILING, 4, 1) {
                put(0, 1, 0, FRAME)
                for (x in 1..2) put(x, 1, 0, "iron_bars[east=true,west=true]")
                put(3, 1, 0, FRAME)
              },
          )
          .associateBy { it.kind }
}
