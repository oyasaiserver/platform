{ self, ... }: {
  perSystem =
    {
      config,
      lib,
      pkgs,
      ...
    }:
    {
      # Not in packages, so that nix flake check doesn't run them.
      legacyPackages = {
        integration-tests =
          self.legacyPackages.${pkgs.pkgsLinux.stdenv.hostPlatform.system}.integration-tests-native;
      }
      // lib.optionalAttrs pkgs.stdenv.hostPlatform.isLinux {
        integration-tests-native = config.oyasai.scope.callPackage ../integration-tests { };
      };
    };
}
