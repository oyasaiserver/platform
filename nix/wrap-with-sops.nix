{
  lib,
  writeShellApplication,
  jq,
  sops,
}:

# Wrap a program so it runs with selected secrets from a sops file in its env.
# Only the listed keys are exported; a listed key missing from the file is an
# error.

{
  name,
  # Program to run with the secrets in its env.
  program,
  # Top-level keys of the sops file to export as env vars of the same name.
  secrets,
  # sops-encrypted file to read them from.
  secretsFile ? ../secrets.yaml,
  # Shell run after the secrets are exported, before `program` (e.g. to derive
  # env vars from secrets).
  preExec ? "",
}:

writeShellApplication {
  inherit name;
  runtimeInputs = [
    jq
    sops
  ];
  text = ''
    exports="$(
      sops decrypt --output-type json ${secretsFile} |
        jq -r --args '
          . as $secrets
            | $ARGS.positional[] as $key
            | if $secrets | has($key)
              then "export \($key)=\($secrets[$key] | @sh)"
              else error("secret not found in ${baseNameOf secretsFile}: \($key)")
              end
        ' ${lib.escapeShellArgs secrets}
    )"
    eval "$exports"
    unset exports
    ${preExec}
    exec ${program} "$@"
  '';
}
