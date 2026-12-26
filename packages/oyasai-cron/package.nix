{
  package-lock2nix,
  oyasaiDockerTools,
  cacert,
}:
let
  final = package-lock2nix.mkNpmModule {
    src = ./.;
    passthru = oyasaiDockerTools.serviceImage final {
      Env = [ "SSL_CERT_FILE=${cacert}/etc/ssl/certs/ca-bundle.crt" ];
    };
  };
in
final
