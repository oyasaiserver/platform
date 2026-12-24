{
  inputs,
  constants,
  pkgs,
  lib,
  stdenv,
  ...
}:
let
  inherit (stdenv.hostPlatform) system;

  scope = lib.makeScope pkgs.newScope (
    scopeSelf:
    let
      inherit (scopeSelf) callPackage;

      terraformProvidersBin = inputs.nixpkgs-terraform-providers-bin.legacyPackages.${system};

      oyasaiTerraformProviders =
        with terraformProvidersBin.providers;
        [
          # keep-sorted start
          cloudflare.cloudflare
          hashicorp.random
          integrations.github
          kreuzwerker.docker
          # keep-sorted end
        ]
        ++ [
          # Not in nixpkgs-terraform-providers-bin.
          (terraformProvidersBin.mkTerraformProvider (lib.importJSON ./terraform-providers/uptimerobot.json))
        ];

      pl2nixOverlay = final: prev: {
        mkNpmModule =
          args:
          let
            orig = prev.mkNpmModule args;
          in
          orig.overrideAttrs (
            self:
            lib.optionalAttrs (builtins.pathExists (self.src + "/tsconfig.json")) {
              nativeBuildInputs =
                self.nativeBuildInputs or [ ]
                ++ (with pkgs; [
                  jq
                  moreutils
                ]);
              prePatch = orig.prePatch or "" + ''
                jq --arg tsconfig ${../tsconfig.json} '
                  if has("extends")
                  then .extends = $tsconfig
                  else .
                  end
                ' tsconfig.json | sponge tsconfig.json
              '';
              preInstall = orig.preInstall or "" + ''
                if [[ -d node_modules/@typescript ]]; then
                  chmod -R u+w node_modules
                  rm -rf node_modules/@typescript
                fi
              '';
            }
          );
      };
    in
    {
      inherit inputs constants oyasaiTerraformProviders;
      inherit (pkgs) bore-cli mc-monitor;
      inherit (inputs.tools.packages.${system}) nix-flake-check-changed nix-grep-to-build npm-list;
      inherit (inputs.nix-minecraft.legacyPackages.${system})
        purpurServers
        neoforgeServers
        vanillaServers
        velocityServers
        ;

      terraform = pkgs.terraform.withPlugins (_: oyasaiTerraformProviders);
      nodejs = pkgs.nodejs_26;
      jdk = pkgs.javaPackages.compiler.temurin-bin.jdk-25;
      jre = pkgs.javaPackages.compiler.temurin-bin.jre-25;
      gradle = pkgs.gradle_9.override { java = scopeSelf.jdk; };
      maven = pkgs.maven.override { jdk_headless = scopeSelf.jdk; };

      package-lock2nix = callPackage inputs.package-lock2nix.lib.package-lock2nix {
        overrideScope = pl2nixOverlay;
      };

      gradle2nix = inputs.gradle2nix.packages.${system}.gradle2nix.overrideAttrs {
        # Gradle wants local networking
        __darwinAllowLocalNetworking = true;
      };

      buildGradlePackage =
        args:
        inputs.gradle2nix.builders.${system}.buildGradlePackage (
          args
          // {
            inherit (scopeSelf) gradle;
            buildJdk = scopeSelf.jdk;
          }
        );

      oyasaiPurpur = callPackage ./oyasai-purpur.nix { };
      oyasaiVelocity = callPackage ./oyasai-velocity.nix { };
      oyasaiDockerTools = callPackage ./oyasai-docker-tools.nix { };
      wrapWithSops = callPackage ./wrap-with-sops.nix { };
    }
    // lib.packagesFromDirectoryRecursive {
      inherit callPackage;
      directory = ../packages;
    }
  );

  overlay = final: prev: {
    oyasai-cdktf = prev.oyasai-cdktf.override {
      package-lock2nix = final.package-lock2nix.override { nodejs = pkgs.nodejs_22; };
    };
    oyasai-cdktf-bindings = prev.oyasai-cdktf-bindings.override {
      package-lock2nix = final.package-lock2nix.override { nodejs = pkgs.nodejs_22; };
    };
  };
in
scope.overrideScope overlay
