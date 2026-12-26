{ oyasaiPurpur, oyasai-plugin-registry }:

oyasaiPurpur rec {
  name = "oyasai-minecraft-axiom";
  version = "26.4.1";

  properties = {
    # keep-sorted start
    enable-rcon = true;
    force-gamemode = true;
    gamemode = "creative";
    online-mode = false; # handled by velocity
    white-list = false; # access is checked by OyasaiBan on velocity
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
    arceon-axiom
    axiom-paper-plugin
    citiesskymine
    directstate
    ezedits
    fastasyncvoxelsniper
    fastasyncworldedit
    floodgate
    luckperms
    oyasaichat
    oyasaitab
    oyasaiutilities
    oyasaiworldgenerator
    plugmanx
    viaversion
    worldguard
    # keep-sorted end
  ];
}
