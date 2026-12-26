{ package-lock2nix, oyasaiDockerTools }:
let
  final = package-lock2nix.mkNpmModule {
    src = ./.;
    passthru = oyasaiDockerTools.serviceImage final { };
  };
in
final
