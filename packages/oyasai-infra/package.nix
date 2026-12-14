{
  lib,
  makeWrapper,
  stdenvNoCC,
  awscli2,
  curl,
  jq,
  just,
  wrapWithSops,
}:

let
  unwrapped = stdenvNoCC.mkDerivation (finalAttrs: {
    name = "oyasai-infra-unwrapped";
    src =
      with lib.fileset;
      toSource {
        root = ./.;
        fileset = unions [
          ./justfile
          (fileFilter (file: file.hasExt "just") ./.)
        ];
      };
    buildInputs = [
      awscli2
      curl
      jq
      just
    ];
    dontBuild = true;
    nativeBuildInputs = [ makeWrapper ];
    installPhase = ''
      mkdir -p $out/bin $out/share
      cp * $out/share/
      makeWrapper $out/share/justfile $out/bin/$name \
        --suffix PATH : ${lib.makeBinPath finalAttrs.buildInputs}
    '';
    meta.mainProgram = finalAttrs.name;
  });
in
wrapWithSops {
  name = "oyasai-infra";
  program = lib.getExe unwrapped;
  secrets = [
    "CLOUDFLARE_ACCESS_KEY_ID"
    "CLOUDFLARE_SECRET_ACCESS_KEY"
  ];
  # The aws CLI (Cloudflare R2) reads the standard AWS env vars.
  preExec = ''
    export AWS_ACCESS_KEY_ID="$CLOUDFLARE_ACCESS_KEY_ID"
    export AWS_SECRET_ACCESS_KEY="$CLOUDFLARE_SECRET_ACCESS_KEY"
  '';
}
