{
  lib,
  jre,
  oyasaiDockerTools,
  stdenv,
  mc-monitor,
  writeShellApplication,
  writeTextFile,
  formats,
  oyasai-plugin-registry,
  coreutils,
  purpurServers,
}:

{
  name,
  version,
  plugins ? [ ],
  pluginLibraries ? oyasai-plugin-registry.libraries,
  icon ? null,
  properties ? { },
  paperConfig ? null,
  purpurConfig ? null,
}:

let
  package = purpurServers."purpur-${lib.replaceString "." "_" version}".override { inherit jre; };

  serverProperties = writeTextFile {
    name = "server.properties";
    text = lib.generators.toKeyValue { } properties;
  };

  paperGlobalYml =
    if paperConfig != null then (formats.yaml { }).generate "paper-global.yml" paperConfig else null;

  purpurYml =
    if purpurConfig != null then (formats.yaml { }).generate "purpur.yml" purpurConfig else null;

  result = writeShellApplication {
    inherit name;

    runtimeInputs = [
      coreutils
      jre
    ];

    text = ''
      # Technically not required but prepopulate the cache to ensure
      # reproducibility.
      mkdir -p cache
      cp --no-preserve=ownership,mode ${package.vanillaJar} cache/mojang_${version}.jar

      # Server icon
      ${lib.optionalString (icon != null) ''
        cp --no-preserve=ownership,mode ${icon} server-icon.png
      ''}

      # Plugins
      mkdir -p plugins
      rm -rf plugins/.paper-remapped
      rm -f plugins/*.jar

      # Cleaner to inject as `--add-plugin` but doesn't work with Plugman well :(
      ${lib.optionalString (plugins != [ ]) ''
        cp --no-preserve=ownership,mode ${lib.concatStringsSep " " plugins} plugins
      ''}

      # Libraries that plugins would otherwise download on startup
      ${lib.optionalString (pluginLibraries != null) ''
        cp --recursive --dereference --no-preserve=ownership,mode ${pluginLibraries}/. .
      ''}

      # Floodgate key.pem is 16 raw bytes (AES-128), base64-encoded in the envvar.
      if [[ -n "''${FLOODGATE_KEY_PEM_B64:-}" ]]; then
        mkdir -p plugins/floodgate
        <<<"''${FLOODGATE_KEY_PEM_B64}" base64 -d  >plugins/floodgate/key.pem
      fi

      # Doesn't have cli flag
      ${lib.optionalString (paperConfig != null) ''
        mkdir -p config
        cp --no-preserve=ownership,mode ${paperGlobalYml} config/paper-global.yml
      ''}

      ${lib.optionalString (purpurConfig != null) ''
        cp --no-preserve=ownership,mode ${purpurYml} purpur.yml
      ''}

      # Sighs. Doesn't take rcon password as a envvar.
      {
        cat ${serverProperties}
        if [[ -n "''${RCON_PASSWORD:-}" ]]; then
          printf 'rcon.password=%s\n' "''${RCON_PASSWORD}"
        fi
      } >server.properties

      MEMORY="''${MEMORY:-2G}"

      # Mostly taken from: https://exa.y2k.diy/garden/jvm-args/
      exec java \
        -Xmx"''${MEMORY}" \
        -Xms"''${MEMORY}" \
        -XX:+UseZGC \
        -XX:+UseCompactObjectHeaders \
        -XX:-OmitStackTraceInFastThrow \
        -Dfile.encoding=UTF-8 \
        -Dcom.mojang.eula.agree=true \
        -Dpaper.disableStartupVersionCheck \
        -jar "${package}/lib/minecraft/server.jar" \
        nogui \
        "$@"
    '';

    passthru = lib.optionalAttrs stdenv.hostPlatform.isLinux {
      docker = oyasaiDockerTools.buildLayeredImage {
        inherit name;
        config = {
          Cmd = [ (lib.getExe result) ];
          WorkingDir = "/data";
          Healthcheck = {
            Test = [
              "CMD"
              (lib.getExe mc-monitor)
              "status"
            ];
            Interval = 5 * 1000000000;
            Timeout = 5 * 1000000000;
            StartPeriod = 60 * 1000000000;
            Retries = 20;
          };
        };
      };
    };
  };
in
result
