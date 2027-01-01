{
  dockerTools,
  lib,
  stdenv,
}:
let
  builders = builtins.mapAttrs (
    _:
    (
      builder:
      {
        platforms ? lib.platforms.linux,
        ...
      }@args:
      let
        args' = builtins.removeAttrs args [ "platforms" ];
        image = builder args';
      in
      (image.override { name = "ghcr.io/oyasaiserver/${image.imageName}"; }).overrideAttrs (old: {
        meta = (old.meta or { }) // {
          inherit platforms;
        };
      })
    )
  ) dockerTools;
in
builders
// {
  serviceImage =
    package: config:
    lib.optionalAttrs stdenv.hostPlatform.isLinux {
      docker = builders.buildLayeredImage {
        inherit (package) name;
        config = {
          Cmd = [ (lib.getExe package) ];
          WorkingDir = "/data";
        }
        // config;
      };
    };
}
