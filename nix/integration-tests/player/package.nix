{
  jre,
  nodejs,
  runCommand,
  unzip,
  vanillaServers,
  writeShellApplication,
}:

let
  version = "26.3";

  # The server itself tells the packet IDs, which change with every version.
  protocol =
    runCommand "minecraft-protocol-${version}"
      {
        nativeBuildInputs = [
          jre
          unzip
        ];
        serverJar = "${
          vanillaServers."vanilla-${builtins.replaceStrings [ "." ] [ "_" ] version}"
        }/lib/minecraft/server.jar";
      }
      ''
        java -DbundlerMainClass=net.minecraft.data.Main -jar "$serverJar" --reports --output reports
        install -D --target-directory "$out" reports/reports/packets.json
        unzip -p "$serverJar" version.json >"$out/version.json"
      '';
in
writeShellApplication {
  name = "oyasai-test-player";
  runtimeInputs = [ nodejs ];
  text = ''
    exec node ${
      builtins.path {
        path = ./.;
        name = "oyasai-test-player-src";
        filter = path: _: baseNameOf path != "package.nix";
      }
    }/player.ts ${protocol} "$@"
  '';
}
