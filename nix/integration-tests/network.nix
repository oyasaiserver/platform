# The production servers behind the production proxy, on one machine. Each
# backend has its own loopback address, so that they can all use the usual ports.
{
  config,
  lib,
  pkgs,
  ...
}:

let
  cfg = config.oyasai.network;
  inherit (config.oyasai) scope;

  addresses = {
    main = "127.0.1.1";
    lobby = "127.0.1.2";
    axiom = "127.0.1.3";
    survival = "127.0.1.4";
  };

  forwardingSecret = "integration-test";

  yaml = name: (pkgs.formats.yaml { }).generate name;

  backendFiles = pkgs.linkFarm "backend-files" {
    # By default, CoreProtect rewrites this for DuckDB. That fails in nspawn, and
    # DuckDB needs a libstdc++ that the server doesn't have.
    "plugins/CoreProtect/config.yml" = yaml "config.yml" { database-type = "sqlite"; };

    "plugins/OyasaiVotifier/config.yml" =
      pkgs.runCommand "config.yml"
        { config = ../../plugins/OyasaiVotifier/src/main/resources/config.yml; }
        ''
          substitute "$config" "$out" \
            --replace-fail REPLACE_WITH_THE_EXISTING_PRODUCTION_TOKEN ${cfg.voteToken} \
            --replace-fail "votes-needed: 60" "votes-needed: 3"
        '';

    # There is no internet to look for updates on.
    "plugins/FastAsyncVoxelSniper/config.yml" = yaml "config.yml" { update-checker.enabled = false; };
    "plugins/ViaVersion/config.yml" = yaml "config.yml" { check-for-updates = false; };
  };

  velocity = scope.oyasai-velocity.override (prev: {
    oyasaiVelocity =
      args:
      prev.oyasaiVelocity (
        args
        // {
          velocityConfig = args.velocityConfig // {
            bind = "127.0.0.1:25565";
            online-mode = false; # There is no Mojang to ask
            advanced.login-ratelimit = 0; # All players share an address
          };
        }
      );
  });

  velocityFiles = pkgs.linkFarm "velocity-files" (
    {
      "plugins/oyasaiban/config.yml" = yaml "config.yml" {
        webhook-ban-url = "http://127.0.0.1:${toString cfg.webhookPort}/ban";
      };
    }
    # LuckPerms downloads its libraries when it starts. The others are locked for
    # the backends already, but it only needs these on Velocity.
    // lib.mapAttrs' (name: lib.nameValuePair "plugins/luckperms/libs/${name}") (
      lib.mapAttrs (_: pkgs.fetchurl) {
        "configurate-core-3.7.3.jar" = {
          url = "https://repo1.maven.org/maven2/org/spongepowered/configurate-core/3.7.3/configurate-core-3.7.3.jar";
          hash = "sha256-06R3WDViB84WtSkHTudV8TSPxF1eQyCyfab8L7Pvo2M=";
        };
        "configurate-yaml-3.7.3.jar" = {
          url = "https://repo1.maven.org/maven2/org/spongepowered/configurate-yaml/3.7.3/configurate-yaml-3.7.3.jar";
          hash = "sha256-a04vRkLhigIqiG/gdVvK7c1YiBQJ7k1q/kBNsS9OVDs=";
        };
        "snakeyaml-1.33.jar" = {
          url = "https://repo1.maven.org/maven2/org/yaml/snakeyaml/1.33/snakeyaml-1.33.jar";
          hash = "sha256-Ef9Fl4jwoteB9WpKhtfmkgLOus0Cc9UmnErp8C8/2PA=";
        };
      }
    )
  );

  copyFiles = files: "cp --recursive --dereference --no-preserve=ownership,mode ${files}/. .";

  service =
    name: attrs:
    lib.recursiveUpdate {
      wantedBy = [ "multi-user.target" ];
      serviceConfig = {
        StateDirectory = name;
        WorkingDirectory = "/var/lib/${name}";
        # The JVM exits with 143 when it's told to stop.
        SuccessExitStatus = 143;
      };
    } attrs;
in
{
  imports = [ ../nixos/oyasai-scope.nix ];

  options.oyasai.network = {
    backends = lib.mkOption { type = lib.types.listOf (lib.types.enum (lib.attrNames addresses)); };
    rconPassword = lib.mkOption { default = "rcon"; };
    voteToken = lib.mkOption { default = "integration-test-vote-token"; };
    webhookPort = lib.mkOption { default = 7001; };
    playerPort = lib.mkOption { default = 7000; };
  };

  config = {
    environment.systemPackages = [
      pkgs.mcrcon
      pkgs.sqlite
    ];

    networking.hosts = lib.mapAttrs' (
      name: address: lib.nameValuePair address [ "oyasai-minecraft-${name}" ]
    ) addresses;

    systemd.services = {
      velocity = service "velocity" {
        environment = {
          VELOCITY_FORWARDING_SECRET = forwardingSecret;
        };
        preStart = ''
          ${copyFiles velocityFiles}
          cp --no-preserve=ownership,mode \
            ${scope.oyasai-plugin-registry.libraries}/plugins/LuckPerms/libs/*.jar plugins/luckperms/libs
        '';
        serviceConfig = {
          ExecStart = lib.getExe velocity;
          Sockets = "velocity.socket";
          StandardInput = "socket";
          StandardOutput = "journal";
          StandardError = "journal";
        };
      };

      # Stands in for Discord, and prints what it's sent.
      webhook = service "webhook" {
        serviceConfig.ExecStart = "${lib.getExe scope.nodejs} ${pkgs.writeText "webhook.mjs" ''
          import { createServer } from "node:http";
          import { text } from "node:stream/consumers";
          createServer(async (request, response) => {
            console.log(await text(request));
            response.writeHead(204).end();
          }).listen(${toString cfg.webhookPort}, "127.0.0.1");
        ''}";
      };

      players = service "players" {
        serviceConfig.ExecStart = "${
          lib.getExe (scope.callPackage ./player/package.nix { })
        } ${toString cfg.playerPort}";
      };
    }
    // lib.listToAttrs (
      map (name: {
        name = "minecraft-${name}";
        value = service "minecraft-${name}" {
          environment = {
            MEMORY = "1G";
            NoUpdateChecks = "1"; # DiscordSRV
            PAPER_VELOCITY_SECRET = forwardingSecret;
            RCON_PASSWORD = cfg.rconPassword;
          };
          preStart = copyFiles backendFiles;
          serviceConfig.ExecStart = "${
            lib.getExe scope."oyasai-minecraft-${name}"
          } --host ${addresses.${name}}";
        };
      }) cfg.backends
    );

    # The proxy has no RCON, but reads commands from its console.
    systemd.sockets.velocity.socketConfig = {
      ListenFIFO = "/run/velocity.stdin";
      RemoveOnStop = true;
    };
  };
}
