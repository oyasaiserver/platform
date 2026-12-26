# To update both lock.json and libraries.lock.json, run in this directory:
#
#   nix run .#oyasai-plugin-registry -- 26.3 >lock.json
{
  package-lock2nix,
  lib,
  fetchurl,
  linkFarm,
  makeWrapper,
  oyasaiPurpur,
  oyasai-plugins,
  oyasai-external-plugins,
}:

let
  lock = lib.importJSON ./lock.json;

  # lock.json must not be used here, it's empty while it's being updated.
  lockServers = lib.mapAttrs (
    version: _:
    lib.getExe (oyasaiPurpur {
      name = "plugin-registry-lock-server";
      inherit version;
      plugins =
        map (name: ./static/paper + "/${version}/${name}") (
          lib.attrNames (builtins.readDir (./static/paper + "/${version}"))
        )
        ++ lib.filter lib.isDerivation (lib.attrValues oyasai-external-plugins.passthru)
        ++ map (name: oyasai-plugins.${lib.toLower name}) (
          lib.filter (name: builtins.pathExists (../../plugins + "/${name}/src/main/resources/plugin.yml")) (
            lib.attrNames (builtins.readDir ../../plugins)
          )
        );
      pluginLibraries = null;
    })
  ) (builtins.readDir ./static/paper);

  final = package-lock2nix.mkNpmModule {
    src = ./.;

    nativeBuildInputs = [ makeWrapper ];

    postFixup = ''
      wrapProgram $out/bin/lock \
        --set LOCK_SERVERS ${lib.escapeShellArg (builtins.toJSON lockServers)}
    '';

    meta.mainProgram = "lock";

    # Libraries that plugins download when the server starts, at the paths where
    # they look for them.
    passthru.libraries = linkFarm "plugin-libraries" (
      lib.mapAttrs (_: fetchurl) (lib.importJSON ./libraries.lock.json)
    );

    passthru.forPlatform =
      platform:
      let
        staticFrom =
          dir:
          lib.optionalAttrs (builtins.pathExists dir) (
            lib.mapAttrs' (name: _: lib.nameValuePair (lib.removeSuffix ".jar" name) (dir + "/${name}")) (
              lib.filterAttrs (_: t: t == "regular") (builtins.readDir dir)
            )
          );
      in
      if platform == "velocity" then
        let
          fromLock = lib.mapAttrs (id: plugins: fetchurl (plugins.velocity // { name = "${id}.jar"; })) (
            lib.filterAttrs (_: p: p ? velocity) lock
          );
        in
        fromLock // staticFrom (./static + "/velocity") // oyasai-plugins // oyasai-external-plugins
      else
        version:
        let
          fromLock = lib.mapAttrs (
            id: plugins: fetchurl (plugins.${platform}.${version} // { name = "${id}.jar"; })
          ) (lib.filterAttrs (_: p: lib.hasAttr version (p.${platform} or { })) lock);
        in
        fromLock
        // staticFrom (./static + "/${platform}/${version}")
        // oyasai-plugins
        // oyasai-external-plugins;
  };
in
final
