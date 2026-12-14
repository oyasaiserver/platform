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
    # S3 backend (Cloudflare R2), mapped below.
    "CLOUDFLARE_ACCESS_KEY_ID"
    "CLOUDFLARE_SECRET_ACCESS_KEY"
    # Cloudflare provider
    "CLOUDFLARE_API_TOKEN"
    # GitHub provider (app auth), used by common-internal
    "GITHUB_APP_ID"
    "GITHUB_APP_INSTALLATION_ID"
    "GITHUB_APP_PEM_FILE"
  ];
  # The S3 backend (Cloudflare R2) reads the standard AWS env vars.
  preExec = ''
    export AWS_ACCESS_KEY_ID="$CLOUDFLARE_ACCESS_KEY_ID"
    export AWS_SECRET_ACCESS_KEY="$CLOUDFLARE_SECRET_ACCESS_KEY"
  '';
}
