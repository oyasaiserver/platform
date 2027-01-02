import { Container } from "@oyasaiserver/cdktf-bindings/providers/docker/container";
import { Image } from "@oyasaiserver/cdktf-bindings/providers/docker/image";
import { Network } from "@oyasaiserver/cdktf-bindings/providers/docker/network";
import { DockerProvider } from "@oyasaiserver/cdktf-bindings/providers/docker/provider";
import { Bytes } from "@oyasaiserver/cdktf-bindings/providers/random/bytes";
import { Password } from "@oyasaiserver/cdktf-bindings/providers/random/password";
import { RandomProvider } from "@oyasaiserver/cdktf-bindings/providers/random/provider";
import { LocalBackend } from "cdktf";
import { Construct } from "constructs";
import { ok } from "node:assert";
import { join } from "node:path";
import { envs, mapRecord, mustEnv, ports } from "../helpers.ts";
import { secret } from "../secrets.ts";
import type { CommonInfra } from "./common-infra.ts";
import { OyasaiPlatformTerraformStack } from "./oyasai-terraform-stack.ts";
import type { PlatformInfra } from "./platform-infra.ts";

type Props = Readonly<{
  commonInfra: CommonInfra;
  platformInfra: PlatformInfra;
}>;

export class PlatformServices extends OyasaiPlatformTerraformStack {
  constructor(
    scope: Construct,
    id: string,
    environment: string,
    { commonInfra, platformInfra }: Props,
  ) {
    super(scope, id, environment);

    new RandomProvider(this, this.t("random-provider"));

    const { r2Bucket } = platformInfra;

    if (this.isMaster) {
      this.createS3Backend();

      new DockerProvider(this, id, {
        host: `tcp://${platformInfra.ipv4}:2376`,
        caMaterial: secret("TLS_CA_PEM"),
        certMaterial: secret("TLS_CERT_PEM"),
        keyMaterial: secret("TLS_KEY_PEM"),
      });
    } else {
      new LocalBackend(this);

      new DockerProvider(this, id, {
        host: "unix:///var/run/docker.sock",
      });
    }

    const randoms = {
      // Can't find official spec but this works - ueda 2026-07
      rconPassword: new Password(this, this.t("rcon-password"), {
        length: 32,
        special: false,
      }),
      // Can't find official spec but this works - ueda 2026-07
      velocityForwardingSecret: new Password(
        this,
        this.t("velocity-forwarding-secret"),
        {
          length: 32,
          special: false,
        },
      ),
      // Floodgate's key.pem is a 16-byte AES-128 key.
      floodgateKey: new Bytes(this, this.t("floodgate-key"), {
        length: 16,
      }),
    } as const;

    const imageTags: Record<string, string> = JSON.parse(
      mustEnv("OYASAI_IMAGE_IDS"),
    );

    const dockerImages = mapRecord(imageTags, (name, tag) => [
      name,
      new Image(this, this.t(`${name}-image`), {
        name: tag,
        keepLocally: true,
        lifecycle: { createBeforeDestroy: true },
      }),
    ]);

    const imageId = (name: string): string => {
      const image = dockerImages[name];
      ok(image, `Missing image in OYASAI_IMAGE_IDS: ${name}`);
      return image.imageId;
    };

    const baseHostPath = join("/opt/platform", this.environment);
    const hostPaths = {
      // keep-sorted start
      caddy: join(baseHostPath, "caddy"),
      mariadb: join(baseHostPath, "mariadb"),
      minecraftAxiom: join(baseHostPath, "minecraft-axiom"),
      minecraftLobby: join(baseHostPath, "minecraft-lobby"),
      minecraftMain: join(baseHostPath, "minecraft-main"),
      minecraftSurvival: join(baseHostPath, "minecraft-survival"),
      velocity: join(baseHostPath, "velocity"),
      // keep-sorted end
    } as const;

    const network = new Network(this, this.t("network"), {
      name: "network",
    });

    const mariadbContainer = new Container(this, this.t("mariadb-container"), {
      image: imageId("mariadb"),
      name: "mariadb",
      restart: "unless-stopped",
      env: envs({
        MARIADB_ROOT_PASSWORD: secret("MARIADB_PASSWORD"),
      }),
      networksAdvanced: [network],
      volumes: [
        {
          containerPath: "/var/lib/mysql",
          hostPath: hostPaths.mariadb,
        },
        {
          containerPath: "/docker-entrypoint-initdb.d",
          hostPath: hostPaths.mariadb,
        },
      ],
    });

    const minecraftMainContainer = new Container(
      this,
      this.t("minecraft-main-container"),
      {
        image: imageId("oyasai-minecraft-main"),
        name: "oyasai-minecraft-main",
        dependsOn: [mariadbContainer],
        restart: "unless-stopped",
        tty: true,
        stdinOpen: true,
        destroyGraceSeconds: 2 * 60,
        init: true,
        networksAdvanced: [network],
        ports: ports({
          tcp: [
            8100, // Bluemap
            8192, // Votifier
            25575, // Rcon
          ],
        }),
        env: envs({
          MEMORY: this.isMaster
            ? // On-prem has 64GB. ZGC heaps count as shared memory and can
              // only go to swap, so keep the on-prem heap total (main 26 +
              // survival 4 + axiom 6 + velocity 4 + lobby 2) at 42G or less.
              "26G"
            : // GitHub Action runners have 16G
              "10G",
          RCON_PASSWORD: randoms.rconPassword.result,

          ...(this.isMaster && {
            DISCORDSRV_TOKEN: secret("DISCORDSRV_TOKEN"),
          }),
          FLOODGATE_KEY_PEM_B64: randoms.floodgateKey.base64,
          OYASAI_TELEMETRY_DB_PASSWORD: secret("MARIADB_PASSWORD"),
          OYASAI_TELEMETRY_DB_URL:
            "jdbc:mariadb://mariadb:3306/oyasai_telemetry?sslMode=disable&useUnicode=true&characterEncoding=utf8mb4&rewriteBatchedStatements=true",
          OYASAI_TELEMETRY_DB_USER: "root",
          OYASAI_TELEMETRY_SERVER_ID: "main",
          PAPER_VELOCITY_SECRET: randoms.velocityForwardingSecret.result,
        }),
        volumes: [
          {
            containerPath: "/data",
            hostPath: hostPaths.minecraftMain,
          },
        ],
        ...(this.isMaster && {
          // Pin container to P-cores only (logical CPUs 0–11) to avoid latency
          // spikes caused by the main tick thread being scheduled on E-cores.
          cpuSet: "0-11",
        }),
      },
    );

    const minecraftLobbyContainer = new Container(
      this,
      this.t("minecraft-lobby-container"),
      {
        image: imageId("oyasai-minecraft-lobby"),
        name: "oyasai-minecraft-lobby",
        dependsOn: [mariadbContainer],
        restart: "unless-stopped",
        tty: true,
        stdinOpen: true,
        destroyGraceSeconds: 2 * 60,
        init: true,
        networksAdvanced: [network],
        env: envs({
          FLOODGATE_KEY_PEM_B64: randoms.floodgateKey.base64,
          MEMORY: this.isMaster ? "2G" : "1G",
          OYASAI_TELEMETRY_DB_PASSWORD: secret("MARIADB_PASSWORD"),
          OYASAI_TELEMETRY_DB_URL:
            "jdbc:mariadb://mariadb:3306/oyasai_telemetry?sslMode=disable&useUnicode=true&characterEncoding=utf8mb4&rewriteBatchedStatements=true",
          OYASAI_TELEMETRY_DB_USER: "root",
          OYASAI_TELEMETRY_SERVER_ID: "lobby",
          PAPER_VELOCITY_SECRET: randoms.velocityForwardingSecret.result,
        }),
        volumes: [
          {
            containerPath: "/data",
            hostPath: hostPaths.minecraftLobby,
          },
        ],
      },
    );

    const minecraftAxiomContainer = new Container(
      this,
      this.t("minecraft-axiom-container"),
      {
        image: imageId("oyasai-minecraft-axiom"),
        name: "oyasai-minecraft-axiom",
        dependsOn: [mariadbContainer],
        restart: "unless-stopped",
        tty: true,
        stdinOpen: true,
        destroyGraceSeconds: 2 * 60,
        init: true,
        networksAdvanced: [network],
        env: envs({
          FLOODGATE_KEY_PEM_B64: randoms.floodgateKey.base64,
          MEMORY: this.isMaster ? "6G" : "1G",
          OYASAI_TELEMETRY_DB_PASSWORD: secret("MARIADB_PASSWORD"),
          OYASAI_TELEMETRY_DB_URL:
            "jdbc:mariadb://mariadb:3306/oyasai_telemetry?sslMode=disable&useUnicode=true&characterEncoding=utf8mb4&rewriteBatchedStatements=true",
          OYASAI_TELEMETRY_DB_USER: "root",
          OYASAI_TELEMETRY_SERVER_ID: "axiom",
          PAPER_VELOCITY_SECRET: randoms.velocityForwardingSecret.result,
          RCON_PASSWORD: randoms.rconPassword.result,
        }),
        volumes: [
          {
            containerPath: "/data",
            hostPath: hostPaths.minecraftAxiom,
          },
        ],
      },
    );

    const minecraftSurvivalContainer = new Container(
      this,
      this.t("minecraft-survival-container"),
      {
        image: imageId("oyasai-minecraft-survival"),
        name: "oyasai-minecraft-survival",
        dependsOn: [mariadbContainer],
        restart: "unless-stopped",
        tty: true,
        stdinOpen: true,
        destroyGraceSeconds: 2 * 60,
        init: true,
        networksAdvanced: [network],
        env: envs({
          FLOODGATE_KEY_PEM_B64: randoms.floodgateKey.base64,
          MEMORY: this.isMaster ? "4G" : "1G",
          OYASAI_TELEMETRY_DB_PASSWORD: secret("MARIADB_PASSWORD"),
          OYASAI_TELEMETRY_DB_URL:
            "jdbc:mariadb://mariadb:3306/oyasai_telemetry?sslMode=disable&useUnicode=true&characterEncoding=utf8mb4&rewriteBatchedStatements=true",
          OYASAI_TELEMETRY_DB_USER: "root",
          OYASAI_TELEMETRY_SERVER_ID: "survival",
          PAPER_VELOCITY_SECRET: randoms.velocityForwardingSecret.result,
          RCON_PASSWORD: randoms.rconPassword.result,
        }),
        volumes: [
          {
            containerPath: "/data",
            hostPath: hostPaths.minecraftSurvival,
          },
        ],
      },
    );

    new Container(this, this.t("velocity-container"), {
      image: imageId("oyasai-velocity"),
      name: "oyasai-velocity",
      restart: "unless-stopped",
      tty: true,
      stdinOpen: true,
      networksAdvanced: [network],
      ports: ports({
        tcp: [
          25565, // Java
          19132, // Bedrock NetherNet
        ],
        udp: [
          19132, // Bedrock
          19133, // Bedrock RakNet
        ],
      }),
      env: envs({
        FLOODGATE_KEY_PEM_B64: randoms.floodgateKey.base64,
        OYASAI_TELEMETRY_DB_PASSWORD: secret("MARIADB_PASSWORD"),
        OYASAI_TELEMETRY_DB_URL:
          "jdbc:mariadb://mariadb:3306/oyasai_telemetry?sslMode=disable&useUnicode=true&characterEncoding=utf8mb4&rewriteBatchedStatements=true",
        OYASAI_TELEMETRY_DB_USER: "root",
        OYASAI_TELEMETRY_SERVER_ID: "velocity",
        VELOCITY_FORWARDING_SECRET: randoms.velocityForwardingSecret.result,
        MEMORY: this.isMaster ? "4G" : "2G",
      }),
      volumes: [
        {
          containerPath: "/data",
          hostPath: hostPaths.velocity,
        },
      ],
    });

    const oyasaiWebContainer = new Container(
      this,
      this.t("oyasai-web-container"),
      {
        image: imageId("oyasai-web"),
        name: "oyasai-web",
        restart: "unless-stopped",
        networksAdvanced: [network],
        env: envs({
          OYASAI_LISTEN_PORT: 80,
        }),
      },
    );

    new Container(this, this.t("caddy-container"), {
      image: imageId("caddy"),
      name: "caddy",
      restart: "unless-stopped",
      networksAdvanced: [network],
      ports: ports({
        tcp: [
          80, // http
          443, // https
        ],
      }),
      command: [
        "reverse-proxy",
        "--from",
        platformInfra.rootDnsRecord.name,
        "--to",
        oyasaiWebContainer.name,
      ],
      volumes: [
        {
          containerPath: "/data",
          hostPath: hostPaths.caddy,
        },
      ],
    });

    if (this.isMaster) {
      const cloudflareBaseUrl = `https://${commonInfra.cloudflareAccountId}.r2.cloudflarestorage.com`;

      const backedupMinecraftContainers = {
        ["minecraft-main"]: minecraftMainContainer,
        ["minecraft-axiom"]: minecraftAxiomContainer,
        ["minecraft-survival"]: minecraftSurvivalContainer,
      } as const;

      for (const [backupId, minecraftContainer] of Object.entries(
        backedupMinecraftContainers,
      )) {
        new Container(this, this.t(`${backupId}-backup-container`), {
          name: `${backupId}-backup`,
          dependsOn: [minecraftContainer],
          image: imageId("mc-backup"),
          networksAdvanced: [network],
          restart: "unless-stopped",
          env: envs({
            // keep-sorted start block=yes
            AWS_ACCESS_KEY_ID: secret("CLOUDFLARE_ACCESS_KEY_ID"),
            AWS_SECRET_ACCESS_KEY: secret("CLOUDFLARE_SECRET_ACCESS_KEY"),
            BACKUP_INTERVAL: "6h",
            BACKUP_METHOD: "restic",
            BACKUP_NAME: minecraftContainer.name,
            EXCLUDES: [
              // keep-sorted start
              "*.hprof", // Spark profiles - they are huge.
              "*.jar",
              "*.tmp",
              "archive",
              "bluemap",
              "cache",
              "crash-reports",
              "debug",
              "logs",
              "versions",
              // keep-sorted end
            ].join(","),
            // Group by tag (the container name): restic groups by hostname by
            // default, which is the container ID and changes on every
            // redeploy, so old groups were never pruned.
            PRUNE_RESTIC_RETENTION:
              "--group-by tags --keep-daily 7 --keep-weekly 4 --keep-monthly 3",
            RCON_HOST: minecraftContainer.name,
            RCON_PASSWORD: randoms.rconPassword.result,
            RESTIC_ADDITIONAL_TAGS: "", // Set to an empty string to disable additional tags.
            RESTIC_PASSWORD: secret("RESTIC_PASSWORD"),
            RESTIC_REPOSITORY: `s3:${cloudflareBaseUrl}/${r2Bucket.name}/${backupId}-backup`,
            // keep-sorted end
          }),
          volumes: minecraftContainer.volumesInput,
        });
      }

      new Container(this, this.t("mariadb-backup-container"), {
        name: "mariadb-backup",
        dependsOn: [mariadbContainer],
        image: imageId("mysql-backup"),
        restart: "unless-stopped",
        networksAdvanced: [network],
        command: ["dump"],
        env: envs({
          // keep-sorted start
          AWS_ACCESS_KEY_ID: secret("CLOUDFLARE_ACCESS_KEY_ID"),
          AWS_ENDPOINT_URL: cloudflareBaseUrl,
          AWS_REGION: "auto",
          AWS_SECRET_ACCESS_KEY: secret("CLOUDFLARE_SECRET_ACCESS_KEY"),
          DB_DEBUG: true,
          DB_DUMP_COMPRESSION: "gzip",
          DB_DUMP_FREQUENCY: 360,
          DB_DUMP_RETENTION: "14d",
          DB_DUMP_TARGET: `s3://${r2Bucket.name}/mariadb-backup`,
          DB_PASS: secret("MARIADB_PASSWORD"),
          DB_SERVER: "mariadb",
          DB_USER: "root",
          // keep-sorted end
        }),
      });
    }
  }
}
