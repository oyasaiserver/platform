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

    mvnHash = "sha256-UBmkPaIcwfr0ihve1Nqf427MzFF986cm69XM9T8BMl4=";

    nativeBuildInputs = [ makeWrapper ];

    postPatch = ''
      substituteInPlace src/main/resources/plugin.yml \
        --replace-fail 'branch: ''${project.branch}' 'branch: development'
    '';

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
