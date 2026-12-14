import { Fn } from "cdktf";
import { mustEnv } from "./helpers.ts";

// Keep this list minimal. The oyasai-cdktf wrapper exports these from
// secrets.yaml (see packages/oyasai-cdktf/package.nix).
const secretKeys = [
  // R2 access for backups
  "CLOUDFLARE_ACCESS_KEY_ID",
  "CLOUDFLARE_SECRET_ACCESS_KEY",

  // Runtime secrets
  "DISCORDSRV_TOKEN",
  "DISCORD_X_CRON_WEBHOOK_URL",
  "TWITTERAPIIO_API_KEY",

  // This is static, do not change.
  "RESTIC_PASSWORD",

  // Docker daemon certs
  "TLS_CA_PEM",
  "TLS_CERT_PEM",
  "TLS_KEY_PEM",

  // Ideally we'd want this generated via Random provider but is hardcoded to
  // plugins' config files :( - ueda 2026-07
  "MARIADB_PASSWORD",
] as const;

export type SecretKey = (typeof secretKeys)[number];

/** Reads a secret from the env, marked sensitive so plans redact it. */
export function secret(key: SecretKey): string {
  return Fn.sensitive(mustEnv(key));
}
