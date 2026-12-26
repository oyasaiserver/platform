{
  constants,
  inputs,
  lib,
  linkFarm,
  testers,
}:

let
  networkTest =
    name: backends:
    testers.runNixOSTest (
      { config, ... }: {
        inherit name;

        containers.machine = { pkgs, ... }: {
          imports = [ ./network.nix ];
          _module.args = { inherit inputs constants; };
          environment.systemPackages = [ pkgs.python3 ];
          oyasai.network = { inherit backends; };
        };

        testScript =
          let
            cfg = config.containers.machine.oyasai.network;
          in
          ''
            RCON_PASSWORD = "${cfg.rconPassword}"
            VOTE_TOKEN = "${cfg.voteToken}"
            PLAYER_PORT = ${toString cfg.playerPort}
          ''
          + lib.concatMapStrings builtins.readFile [
            ./driver.py
            ./${name}.py
          ];
      }
    );

  tests = lib.mapAttrs networkTest {
    economy = [ "main" ];
    network = [
      "main"
      "lobby"
      "axiom"
      "survival"
    ];
  };
in
linkFarm "integration-tests" tests // tests
