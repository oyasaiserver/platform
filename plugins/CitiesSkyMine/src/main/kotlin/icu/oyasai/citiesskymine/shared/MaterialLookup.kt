package icu.oyasai.citiesskymine.shared

import org.bukkit.Material

internal fun matchModernMaterial(raw: String): Material? =
    Material.matchMaterial(raw)?.takeUnless { it.isLegacy }
