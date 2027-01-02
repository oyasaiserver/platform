package icu.oyasai.games.planetarium

/** コースの分類。「すべて」は絞り込まないので null。 */
enum class Category(val key: String, val title: String, val icon: String) {
  SKY("sky", "四季と地球の空", "SUNFLOWER"),
  SOLAR("solar", "太陽系の旅", "FIRE_CHARGE"),
  SPACE("space", "宇宙の果て・SF", "ENDER_EYE"),
  RELAX("relax", "眺める夜・参加型", "SPYGLASS");

  fun filter(courses: List<Course>) = courses.filter { it.category == this }

  companion object {
    /** ID を知らない追加コースでも、同じ演出を使うものは同じ分類にする。 */
    fun defaultFor(id: String, cosmos: String?, players: Boolean, tonight: Boolean): Category {
      if (players || tonight || id == "winter") return RELAX
      return known(id) ?: cosmos?.let { known(it) ?: SPACE } ?: SKY
    }

    private fun known(id: String) =
        when (id) {
          "comet_tails",
          "ring_occultation",
          "saturn_shadow",
          "jupiter_moons",
          "mars_and_moon",
          "ice_giants",
          "mercury_day",
          "venus_clouds",
          "pluto_charon",
          "inside_rings",
          "abyss_to_europa",
          "giant_impact",
          "solar_heart",
          "halley_2000",
          "rocket_orbit",
          "voyager_record" -> SOLAR
          "star_cluster",
          "gravity_waves",
          "relativistic_flight",
          "trappist_harmony",
          "ringworld_sky" -> SPACE
          "total_eclipse",
          "guest_star_1054",
          "cretaceous_sky",
          "south_pole_magellan" -> SKY
          else -> null
        }
  }
}
