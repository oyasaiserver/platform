{ oyasaiPurpur, oyasai-plugin-registry }:

oyasaiPurpur rec {
  name = "oyasai-minecraft-main";
  version = "26.3";

  icon = ../assets/icon-64x64.png;

  properties = {
    # keep-sorted start
    allow-flight = true;
    allow-nether = false;
    difficulty = "normal";
    enable-command-block = true;
    enable-jmx-monitoring = true;
    enable-rcon = true;
    enforce-secure-profile = false;
    generate-structures = false;
    level-name = "lifeworld";
    max-players = 70;
    network-compression-threshold = 96;
    online-mode = false; # handled by velocity
    pvp = false;
    simulation-distance = 16;
    spawn-animals = false;
    spawn-npcs = false;
    spawn-protection = 0;
    sync-chunk-writes = false;
    view-distance = 32;
    white-list = false; # 26.3 changed the default to true
    # keep-sorted end
  };

  paperConfig = {
    proxies.velocity = {
      enabled = true;
      online-mode = true;
    };
  };

  plugins = with oyasai-plugin-registry.forPlatform "paper" version; [
    # keep-sorted start
    arceon
    bluemap
    citiesskymine
    coreprotect
    directstate
    discordsrv
    dynamicprofile
    entitypose
    ezedits
    fastasyncvoxelsniper
    fastasyncworldedit
    floodgate
    luckperms
    oyasaiadmintools
    oyasaichat
    oyasaieconomy
    oyasaiframes
    oyasaigames
    oyasailwc
    oyasaimenu
    oyasaimusic
    oyasaiparticles
    oyasaipets
    oyasaisignshop
    oyasaitab
    oyasaitelemetry
    oyasaiutilities
    oyasaivehicles
    oyasaivotifier
    oyasaiworldgenerator
    plugmanx
    skbee
    skript
    sociallikes3
    socialvotes
    viaversion
    worldguard
    zombies
    # keep-sorted end
  ];
}
