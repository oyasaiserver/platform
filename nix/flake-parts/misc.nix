{ inputs, ... }: {
  perSystem =
    {
      lib,
      self',
      system,
      ...
    }:
    {
      _module.args = {
        pkgs = import inputs.nixpkgs {
          inherit system;
          config.allowUnfree = true;
          overlays = [ (import ../oyasai-overlay.nix { inherit inputs; }) ];
        };
      };

      # nix flake check only builds checks, so expose every package and devshell as one.
      checks =
        lib.mapAttrs' (name: lib.nameValuePair "build-${name}") self'.packages
        // lib.mapAttrs' (name: lib.nameValuePair "devshell-${name}") self'.devShells;
    };
}
