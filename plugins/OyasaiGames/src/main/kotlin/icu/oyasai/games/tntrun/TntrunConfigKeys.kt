package icu.oyasai.games.tntrun

internal fun globalKey(key: String): Boolean =
    key in
        setOf(
            "onjoin.fillhunger",
            "onjoin.fillhealth",
            "onstart.delay",
            "disablecollisions",
            "usexpbar.countdown",
            "usexpbar.timelimit",
            "gamemode",
            "currency.prefix",
            "currency.suffix",
            "anticamping.enabled",
            "anticamping.teleporttime",
            "special.UseBossBar",
            "special.BossBarColor",
            "special.UseTitle",
            "special.UseScoreboard",
            "special.FancyBlockBreak",
            "shop.enabled",
            "shop.name",
            "shop.size",
            "shop.doublejump.maxdoublejumps",
            "commandsonwin",
            "broadcastwinlevel",
            "scoreboard.removefromspectators",
            "scoreboard.header",
            "scoreboard.waiting",
            "scoreboard.playing",
            "database",
            "signs.prefix",
            "signs.arena",
            "signs.join",
            "signs.status.disabled",
            "signs.status.ingame",
            "signs.status.regenerating",
            "signs.status.waiting",
            "doublejumps.multiplier",
            "doublejumps.height",
            "parties.enabled",
            "fireworksonwin",
        ) ||
        key.matches(
            Regex("sounds\\.(arenastart|itemselect|blockbreak)\\.(enabled|sound|volume|pitch)")
        ) ||
        key.matches(Regex("items\\.(vote|info|shop|stats|leave)\\.(use|slot|material|name)"))
