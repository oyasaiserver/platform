# Setup hook that gives a Gradle build an already completed paperweight-userdev setup.
# The setup is slow and identical for every plugin, so it runs once, in `cache`.
{
  buildGradlePackage,
  jq,
  lib,
  makeSetupHook,
  vanillaServers,
}:

let
  catalog = lib.importTOML ../../gradle/libs.versions.toml;

  # "26.3.build.2655-stable" -> "26.3"
  minecraftVersion = lib.head (lib.splitString ".build." catalog.versions.purpur-api);

  vanillaServer = vanillaServers."vanilla-${lib.replaceString "." "_" minecraftVersion}";

  # Reimplementation of paperweight cache key
  vanillaServerKey = builtins.hashString "sha256" (builtins.hashString "sha256" minecraftVersion);

  cache = buildGradlePackage {
    name = "paperweight-userdev-cache";

    __darwinAllowLocalNetworking = true;

    src = lib.fileset.toSource {
      root = ../..;
      fileset = lib.fileset.unions [
        ../../gradle/libs.versions.toml
        ./build.gradle.kts
        ./settings.gradle.kts
      ];
    };

    sourceRoot = "source/packages/paperweight-userdev-setup-hook";

    lockFile = ../../gradle.lock;

    nativeBuildInputs = [ jq ];

    # Paperweight would download the vanilla server jar, which the Nix sandbox forbids.
    postConfigure = ''
      dir="$GRADLE_USER_HOME/caches/paperweight-userdev/v2/work/vanillaServerJarDownload_${vanillaServerKey}"
      mkdir -p "$dir"
      cp ${vanillaServer}/lib/minecraft/server.jar "$dir/vanillaServer.jar"
      jq -n \
        --arg hash "$(sha256sum "$dir/vanillaServer.jar" | cut -d' ' -f1)" \
        '{ outputHashes: [$hash], lastUsed: 0 }' \
        >"$dir/metadata.json"
    '';

    gradleBuildFlags = [
      "paperweightUserdevSetup"
      "--no-daemon"
    ];

    dontFixup = true;

    installPhase = ''
      runHook preInstall

      cp -r "$GRADLE_USER_HOME/caches/paperweight-userdev" $out

      runHook postInstall
    '';
  };
in
makeSetupHook {
  name = "paperweight-userdev-setup-hook";
  substitutions = { inherit cache; };
  passthru = { inherit cache; };
} ./setup-hook.sh
