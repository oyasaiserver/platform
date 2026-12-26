{
  package-lock2nix,
  lib,
  fetchurl,
  oyasai-plugins,
  oyasai-external-plugins,
}:

let
  lock = lib.importJSON ./lock.json;

  staticFrom =
    dir:
    lib.optionalAttrs (builtins.pathExists dir) (
      lib.mapAttrs' (name: _: lib.nameValuePair (lib.removeSuffix ".jar" name) (dir + "/${name}")) (
        lib.filterAttrs (_: t: t == "regular") (builtins.readDir dir)
      )
    );

  # Later sources take precedence when multiple plugins share an ID.
  pluginsFor =
    path: dir:
    let
      entries = lib.filterAttrs (_: plugin: lib.hasAttrByPath path plugin) lock;
      fromLock = lib.mapAttrs (
        id: plugin: fetchurl ((lib.getAttrFromPath path plugin) // { name = "${id}.jar"; })
      ) entries;
    in
    fromLock // staticFrom dir // oyasai-plugins // oyasai-external-plugins;

  final = package-lock2nix.mkNpmModule {
    src = ./.;

    meta.mainProgram = "lock";

    passthru.forPlatform =
      platform:
      if platform == "velocity" then
        pluginsFor [ platform ] (./static + "/${platform}")
      else
        version: pluginsFor [ platform version ] (./static + "/${platform}/${version}");
  };
in
final
