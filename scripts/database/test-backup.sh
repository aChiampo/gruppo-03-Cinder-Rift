#!/usr/bin/env bash
# Fast script-level tests; native export/restore and Compose are tested separately.
set -Eeuo pipefail
script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
backup_script=${BACKUP_SCRIPT:-$script_dir/backup.sh}
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/backups"
export BACKUP_DIR="$work/backups" APP_DATABASE_BACKUP_ZONE=UTC
export DEPLOYED_COMMIT_FILE="$work/commit" BUILD_STATE_FILE="$work/state"
printf '1111111111111111111111111111111111111111\n' >"$DEPLOYED_COMMIT_FILE"
printf 'clean\n' >"$BUILD_STATE_FILE"
export PGHOST=test PGDATABASE=test PGUSER=test TEST_ROOT=$work TEST_NOW=1796778000 TEST_MODE=ok
export REAL_DATE
REAL_DATE=$(type -P date)
date() {
    if [[ $# == 1 && $1 == +%s ]]; then printf '%s\n' "$TEST_NOW"; else "$REAL_DATE" "$@"; fi
}
flock() { [[ $TEST_MODE != locked ]]; }
pg_dump() {
    printf 'export\n' >>"$TEST_ROOT/exports"
    [[ $TEST_MODE == empty-export ]] || printf 'fake-custom-archive\n'
    [[ $TEST_MODE != dump-failed ]]
}
pg_restore() {
    if [[ $* == *--list* ]]; then
        [[ $TEST_MODE != invalid-archive ]] || return 1
        [[ $TEST_MODE == missing-history ]] || printf '1; 0 123 TABLE DATA public flyway_schema_history postgres\n'
    else
        [[ $TEST_MODE != unreadable-data ]]
    fi
}
export -f date flock pg_dump pg_restore
run() { bash "$backup_script" >"$work/output" 2>&1; }
count() { find "$BACKUP_DIR/$1" -mindepth 1 -maxdepth 1 -type d | wc -l; }
expect_counts() { [[ $(count daily) == "$1" && $(count weekly) == "$2" ]] || { cat "$work/output"; exit 1; }; }

run
expect_counts 1 1
bundle=$(find "$BACKUP_DIR/daily" -mindepth 1 -maxdepth 1 -type d)
(cd "$bundle" && sha256sum --check --status SHA256SUMS)
[[ $(cat "$bundle/commit.txt") == 1111111111111111111111111111111111111111 ]]
[[ $(wc -l <"$work/exports") == 1 ]]
for TEST_MODE in dump-failed empty-export invalid-archive missing-history unreadable-data locked; do
    export TEST_MODE
    TEST_NOW=$((TEST_NOW + 86400))
    if run; then printf 'Expected failure: %s\n' "$TEST_MODE" >&2; exit 1; fi
    expect_counts 1 1
done
TEST_MODE=ok
TEST_NOW=$((TEST_NOW + 2 * 86400))
printf 'unknown\n' >"$DEPLOYED_COMMIT_FILE"
if run; then exit 1; fi
expect_counts 1 1
printf '1111111111111111111111111111111111111111\n' >"$DEPLOYED_COMMIT_FILE"
printf 'invalid\n' >"$BUILD_STATE_FILE"
if run; then exit 1; fi
expect_counts 1 1
printf 'dirty\n' >"$BUILD_STATE_FILE"
run
expect_counts 1 2
new_bundle=$(find "$BACKUP_DIR/daily" -mindepth 1 -maxdepth 1 -type d)
grep -q '^build_state=dirty$' "$new_bundle/metadata.txt"
first_week=$(find "$BACKUP_DIR/weekly" -mindepth 1 -maxdepth 1 -type d | sort | head -1)
(cd "$first_week" && sha256sum --check --status SHA256SUMS)
for ((week=0; week<10; week++)); do TEST_NOW=$((TEST_NOW + 7 * 86400)); run; done
for ((day=0; day<8; day++)); do TEST_NOW=$((TEST_NOW + 86400)); run; done
[[ $(count daily) -ge 7 && $(count daily) -le 8 && $(count weekly) == 8 ]]
[[ -s $BACKUP_DIR/last-success ]]
[[ -z $(find "$BACKUP_DIR" -maxdepth 1 -name '.pending.*' -print) ]]
printf 'PASS: export, eight failure paths, commit/build state, checksums, daily/weekly retention and year boundary.\n'
