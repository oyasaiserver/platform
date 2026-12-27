{
  buildGradlePackage,
  lib,
  runCommand,
  paperweight-userdev-setup-hook,
}:

let
  final = buildGradlePackage {
    name = "oyasai-plugins";

    version = "0.0.0";

    __darwinAllowLocalNetworking = true;

    src = lib.fileset.toSource {
      root = ../.;
      fileset = lib.fileset.unions [
        ../build.gradle.kts
        ../gradle
        ../plugins
        ../settings.gradle.kts
      ];
    };

    lockFile = ../gradle.lock;

    nativeBuildInputs = [ paperweight-userdev-setup-hook ];

    gradleBuildFlags = [
      "build"
      "--no-daemon"
    ];

    LC_ALL = "C.UTF-8";

    _JAVA_OPTIONS = "-Xmx8g -Xms1g -XX:MaxMetaspaceSize=512m -Djava.net.preferIPv4Stack=true";

    installPhase = ''
      runHook preInstall

      mkdir -p $out
      cp plugins/*/build/libs/*.jar $out

      runHook postInstall
    '';

    passthru = lib.mapAttrs' (
      name: _:
      let
        filename = "${name}.jar";
      in
      lib.nameValuePair (lib.toLower name) (
        runCommand filename { } ''
          cp ${final}/${filename} $out
        ''
      )
    ) (builtins.readDir ../plugins);
  };
in
final
