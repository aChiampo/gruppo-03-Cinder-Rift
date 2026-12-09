#!/usr/bin/env bash
set -Eeuo pipefail
umask 077
die() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }
log() { printf '%s %s\n' "$(date -u +%FT%TZ)" "$*"; }
BACKUP_DIR=${BACKUP_DIR:-/backups}
BACKUP_ZONE=${APP_DATABASE_BACKUP_ZONE:-UTC}
DEPLOYED_COMMIT_FILE=${DEPLOYED_COMMIT_FILE:-/app/deployed-commit.txt}
BUILD_STATE_FILE=${BUILD_STATE_FILE:-/app/build-state.txt}

if [[ ${1:-} == start ]]; then
    if [[ ${APP_DATABASE_BACKUP_ENABLED:-false} == true ]]; then
        mkdir -p -- "$BACKUP_DIR"
        chmod 700 -- "$BACKUP_DIR"
        chown 10001:10001 -- "$BACKUP_DIR"
    fi
    exec su-exec 10001:10001 java -jar /app/app.jar
fi
# Manual Compose exec uses the same identity and permissions as scheduled runs.
if [[ $EUID == 0 ]]; then exec su-exec 10001:10001 /bin/bash "$0" "$@"; fi
[[ $BACKUP_DIR == /* && $BACKUP_DIR != / ]] || die 'BACKUP_DIR must be an absolute dedicated directory.'
[[ $BACKUP_ZONE == UTC || ( -f /usr/share/zoneinfo/$BACKUP_ZONE && $BACKUP_ZONE != *..* ) ]] || die 'Unknown backup timezone.'
: "${PGHOST:?}" "${PGDATABASE:?}" "${PGUSER:?}"
[[ -d $BACKUP_DIR && -w $BACKUP_DIR ]] || die 'Backup directory is not writable.'
exec 9>"$BACKUP_DIR/.backup.lock"
flock -n 9 || die 'Another backup holds the lock.'
commit=$(cat -- "$DEPLOYED_COMMIT_FILE")
[[ $commit =~ ^([0-9a-f]{40}|[0-9a-f]{64})$ ]] || die 'Invalid image build commit.'
build_state=$(cat -- "$BUILD_STATE_FILE")
[[ $build_state == clean || $build_state == dirty ]] || die 'Invalid image build state.'
stage=''
cleanup() {
    local result=$?
    trap - EXIT
    # Only the unique unpublished staging directory from this run is removed.
    if [[ -n $stage && -d $stage ]]; then rm -rf -- "$stage"; fi
    if (( result != 0 )); then log 'Backup failed; existing recovery points preserved until validation succeeds.' >&2; fi
    exit "$result"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

started=$(date +%s)
id=$(date -u -d "@$started" +%Y%m%dT%H%M%SZ)
week=$(TZ="$BACKUP_ZONE" date -d "@$started" +%G-W%V)
weekday=$(TZ="$BACKUP_ZONE" date -d "@$started" +%u)
# Calendar-week boundary follows the scheduling timezone, including DST.
week_start=$(TZ="$BACKUP_ZONE" date -d "$(TZ="$BACKUP_ZONE" date -d "@$started" +%F) -$((weekday - 1)) days 00:00:00" +%s)
mkdir -p -- "$BACKUP_DIR/daily" "$BACKUP_DIR/weekly"
[[ ! -e "$BACKUP_DIR/daily/$id" ]] || die 'A backup with this timestamp already exists.'
stage=$(mktemp -d "$BACKUP_DIR/.pending.XXXXXXXX")
log "Backup started: $id"
pg_dump --format=custom --no-password >"$stage/database.dump"
[[ -s $stage/database.dump ]] || die 'Empty archive.'
pg_restore --list "$stage/database.dump" >"$stage/archive.list"
grep -Eq 'TABLE DATA public flyway_schema_history ' "$stage/archive.list" || die 'Flyway history data missing from archive.'
# This reads/decompresses all archive data, beyond the table-of-contents check.
pg_restore --no-owner --no-privileges --file=/dev/null "$stage/database.dump"
printf '%s\n' "$commit" >"$stage/commit.txt"
printf 'format=1\nstarted_epoch=%s\nweek_start_epoch=%s\nweek=%s\nzone=%s\nencryption=none\nbuild_state=%s\n' "$started" "$week_start" "$week" "$BACKUP_ZONE" "$build_state" >"$stage/metadata.txt"
(cd -- "$stage" && sha256sum database.dump commit.txt metadata.txt archive.list >SHA256SUMS && sha256sum --check --status SHA256SUMS)
chmod 600 -- "$stage/"*
mv -- "$stage" "$BACKUP_DIR/daily/$id"
stage=''

# The first successful daily of each ISO week is retained independently, without
# another export. Hard links keep the entire bundle after daily cleanup.
if [[ ! -d "$BACKUP_DIR/weekly/$week" ]]; then
    stage=$(mktemp -d "$BACKUP_DIR/.pending.XXXXXXXX")
    cp -al -- "$BACKUP_DIR/daily/$id/." "$stage/"
    mv -- "$stage" "$BACKUP_DIR/weekly/$week"
    stage=''
fi

# Cleanup is unreachable for a failed export, validation, or weekly promotion.
# Only known bundle names with valid numeric metadata are ever candidates.
now=$(date +%s)
expired=()
for tier in daily weekly; do
    for bundle in "$BACKUP_DIR/$tier/"*; do
        [[ -d $bundle && ! -L $bundle ]] || continue
        name=${bundle##*/}
        if [[ $tier == daily ]]; then
            [[ $name =~ ^[0-9]{8}T[0-9]{6}Z$ ]] || continue
            timestamp=$(sed -n 's/^started_epoch=//p' "$bundle/metadata.txt")
            cutoff=$((now - 7 * 86400))
        else
            [[ $name =~ ^[0-9]{4}-W[0-9]{2}$ ]] || continue
            timestamp=$(sed -n 's/^week_start_epoch=//p' "$bundle/metadata.txt")
            # Keep current ISO week plus seven previous calendar weeks.
            cutoff=$(TZ="$BACKUP_ZONE" date -d "$(TZ="$BACKUP_ZONE" date -d "@$week_start" +%F) -49 days 00:00:00" +%s)
        fi
        [[ $timestamp =~ ^[0-9]{1,12}$ ]] || die "Invalid retention metadata in $tier/$name."
        if (( timestamp < cutoff )); then expired+=("$bundle"); fi
    done
done
# Validate the whole retention plan before removing any recovery point.
for bundle in "${expired[@]}"; do rm -rf -- "$bundle"; done
printf '%s %s %s\n' "$(date -u +%FT%TZ)" "$id" "$commit" >"$BACKUP_DIR/.last-success.tmp"
mv -- "$BACKUP_DIR/.last-success.tmp" "$BACKUP_DIR/last-success"
log "Backup successful: $id commit=$commit weekly=$week"
