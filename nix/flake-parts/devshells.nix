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
            npm-list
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
