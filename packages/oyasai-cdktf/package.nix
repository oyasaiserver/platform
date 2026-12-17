{
  package-lock2nix,
  terraform,
  writeShellApplication,
  wrapWithSops,
  lib,
  oyasai-cdktf-bindings,
  constants,
  oyasaiImageIds ? null,
}:
let
  oyasaiCdktf = package-lock2nix.mkNpmModule { src = ./.; };

  unwrapped = writeShellApplication {
    name = "oyasai-cdktf-unwrapped";

    excludeShellChecks = [
      "SC2089"
      "SC2090"
    ];

    runtimeEnv = {
      CDKTF_APP = lib.getExe oyasaiCdktf;
      CDKTF_IGNORE_MISSING_STACK_DEPENDENCIES = "true";
      NIX_CACHE_PUBLIC_KEY = constants.oyasai.nix-cache.publicKey;
    }
    // (lib.optionalAttrs (oyasaiImageIds != null) { OYASAI_IMAGE_IDS = lib.toJSON oyasaiImageIds; });

    runtimeInputs = [
      oyasai-cdktf-bindings
      terraform
    ];

    text = ''
      cdktf "$@"
    '';
  };
in
wrapWithSops {
  name = "oyasai-cdktf";
  program = lib.getExe unwrapped;
  secrets = [
    "CLOUDFLARE_API_TOKEN"
    "CLOUDFLARE_ACCESS_KEY_ID"
    "CLOUDFLARE_SECRET_ACCESS_KEY"
    "CI_BOT_APP_ID"
    "CI_BOT_APP_PRIVATE_KEY"
    "GITHUB_APP_ID"
    "GITHUB_APP_INSTALLATION_ID"
    "GITHUB_APP_PEM_FILE"
    "DISCORDSRV_TOKEN"
    "DISCORD_X_CRON_WEBHOOK_URL"
    "MARIADB_PASSWORD"
    "RESTIC_PASSWORD"
    "TLS_CA_PEM"
    "TLS_CERT_PEM"
    "TLS_KEY_PEM"
    "TWITTERAPIIO_API_KEY"
  ];
  # The S3 backend (Cloudflare R2) reads the standard AWS env vars.
  preExec = ''
    export AWS_ACCESS_KEY_ID="$CLOUDFLARE_ACCESS_KEY_ID"
    export AWS_SECRET_ACCESS_KEY="$CLOUDFLARE_SECRET_ACCESS_KEY"
  '';
}
