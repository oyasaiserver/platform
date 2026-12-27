{
  buildGradlePackage,
  lib,
  linkFarmFromDrvs,
  paperweight-userdev-setup-hook,
}:

let
  names = lib.attrNames (builtins.readDir ../plugins);

  # The plugin itself and every plugin its build script references, transitively.
  withDeps =
    name:
    let
      script = builtins.readFile (../plugins + "/${name}/build.gradle.kts");
      deps = lib.filter (dep: lib.hasInfix ''project(":plugins:${dep}")'' script) names;
    in
    [ name ] ++ lib.concatMap withDeps deps;

  buildPlugin =
    name:
    buildGradlePackage {
      name = "${name}.jar";

      __darwinAllowLocalNetworking = true;

      src = lib.fileset.toSource {
        root = ../.;
        fileset = lib.fileset.unions (
          [
            ../build.gradle.kts
            ../gradle
            ../settings.gradle.kts
          ]
          ++ map (dep: ../plugins + "/${dep}") (withDeps name)
        );
      };

      LC_ALL = "C.UTF-8";

      lockFile = ../gradle.lock;

      nativeBuildInputs = [ paperweight-userdev-setup-hook ];

      gradleBuildFlags = [
        ":plugins:${name}:build"
        "--no-daemon"
      ];

      installPhase = ''
        runHook preInstall

        cp plugins/${name}/build/libs/${name}.jar $out

        runHook postInstall
      '';
    };

  plugins = lib.genAttrs' names (name: lib.nameValuePair (lib.toLower name) (buildPlugin name));
in
linkFarmFromDrvs "oyasai-plugins" (lib.attrValues plugins) // plugins
