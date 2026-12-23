// mc-backup runs each hook in a separate bash process with errexit in the parent.
// Keep world backups running on snapshot errors. Never release an unverified pair.
const common = `
state=/tmp/cpbackup-job
ready="$SRC_DIR/plugins/CoreProtect/backup-ready"
cpbackup() {
  timeout -k 2s 10s rcon-cli cpbackup "$@" | tr -d '\\r'
}
warn() {
  echo "[ERROR] CoreProtect: $*. World backup continues; check snapshot manifest before restore." >&2
  exit 0
}
set -o pipefail
`;

export const coreProtectBackupHooks = {
  PRE_SAVE_ALL_SCRIPT:
    common +
    `
rm -f "$state" || warn "cannot reset job"
reply=$(cpbackup start) || warn "RCON start failed"
[[ $reply == "CPBACKUP UNSUPPORTED" ]] && exit 0
read -r tag result job <<< "$reply"
[[ $tag == CPBACKUP && $result == ACCEPTED && $job =~ ^[a-f0-9-]{36}$ ]] || warn "start rejected ($result)"
deadline=$((SECONDS + 300))
while (( SECONDS < deadline )); do
  sleep 3
  reply=$(cpbackup status) || warn "RCON status failed"
  if [[ $reply == "CPBACKUP READY $job" ]]; then
    echo "$job" > "$state" || warn "cannot record job"
    exit 0
  fi
  [[ $reply == "CPBACKUP RUNNING $job" ]] || warn "job $job did not complete"
done
warn "job $job timed out"
`,
  PRE_BACKUP_SCRIPT:
    common +
    `
[[ -f $state ]] || exit 0
read -r job < "$state"
rm -f "$state" || warn "cannot reset job"
reply=$(cpbackup status) || warn "RCON recheck failed"
[[ $reply == "CPBACKUP READY $job" ]] &&
  [[ -s "$ready/snapshot.duckdb" ]] &&
  size=$(stat -c %s "$ready/snapshot.duckdb") &&
  jq -e --arg job "$job" --argjson size "$size" '.jobId == $job and .size == $size' "$ready/manifest.json" >/dev/null ||
  warn "job $job does not match the published snapshot"
echo "$job" > "$state" || warn "cannot confirm job"
`,
  POST_BACKUP_SCRIPT:
    common +
    `
[[ -f $state ]] || exit 0
read -r job < "$state"
rm -f "$state"
if [[ $1 == 0 ]]; then
  reply=$(cpbackup release "$job") && [[ $reply == "CPBACKUP ACCEPTED $job" ]] ||
    echo "[WARN] CoreProtect: could not release job $job" >&2
fi
exit 0
`,
};
