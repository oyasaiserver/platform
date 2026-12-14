{
  lib,
  nix-copy-to-s3,
  wrapWithSops,
}:

# nix-copy-to-s3 with the signing key and Cloudflare R2 credentials from
# secrets.yaml. Expects NIX_CACHE_SUBSTITUTER (the s3:// upload URL) in the env.

wrapWithSops {
  name = "oyasai-nix-copy-to-s3";
  program = lib.getExe nix-copy-to-s3;
  secrets = [
    "CLOUDFLARE_ACCESS_KEY_ID"
    "CLOUDFLARE_SECRET_ACCESS_KEY"
    "NIX_CACHE_SIGNING_KEY"
  ];
  # `nix copy` to an s3:// store reads the standard AWS env vars.
  preExec = ''
    export AWS_ACCESS_KEY_ID="$CLOUDFLARE_ACCESS_KEY_ID"
    export AWS_SECRET_ACCESS_KEY="$CLOUDFLARE_SECRET_ACCESS_KEY"
  '';
}
