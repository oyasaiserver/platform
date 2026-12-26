{
  perSystem =
    { pkgs, config, ... }:
    let
      oyasaiScope = config.oyasai.scope;
    in
    {
      devshells.default = {
        packages =
          with pkgs;
          with oyasaiScope;
          [
            # keep-sorted start
            age
            gradle
            jdk
            just
            nixd
            nodejs
            nvfetcher
            restic
            sops
            terraform
            typescript-language-server
            # keep-sorted end
          ];
      };
    };
}
