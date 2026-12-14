{
  inputs,
  makeWrapper,
  maven,
  jdk,
}:

let
  final = maven.buildMavenPackage (finalAttrs: {
    pname = "coreprotect";

    version = inputs.coreprotect.shortRev;

    src = inputs.coreprotect;

    mvnJdk = jdk;

    mvnHash = "sha256-Q2rTJg1GXyvtNh/6YYvNE3zBEHtqyEI7BKn4XGB3gbY=";

    nativeBuildInputs = [ makeWrapper ];

    mvnParameters = "-Dproject.branch=development";

    installPhase = ''
      runHook preInstall

      cp target/CoreProtect-*.jar $out

      runHook postInstall
    '';
  });
in
final.overrideAttrs (_: {
  name = "coreprotect.jar";
})
