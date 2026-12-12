#!/usr/bin/env bash
set -euo pipefail
umask 077

cd /opt/gcmb
api=https://api.github.com/repos/minhcao2004/GCMB
site=https://gcmb.103.78.1.178.sslip.io
state=/opt/gcmb/private/auto-deploy
mkdir -p "$state"
exec 9>private/release.lock
flock -n 9 || exit 0

if [[ -f "$state/needs-review" ]]; then
  echo "Deployment paused. See $state/needs-review." >&2
  exit 1
fi

github() {
  curl -4fsS --connect-timeout 10 --max-time 25 "$1"
}

main_revision() {
  github "$api/git/ref/heads/main" | jq -er '.object.sha | select(test("^[0-9a-f]{40}$"))'
}

revision() {
  docker inspect -f '{{index .Config.Labels "org.opencontainers.image.revision"}}' "$1"
}

schema_fingerprint() {
  docker compose exec -T db sh -c 'exec psql -X -At -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' <<'SQL'
SELECT md5(string_agg(row_to_json(h)::text, chr(10) ORDER BY installed_rank))
FROM public.flyway_schema_history h;
SQL
}

switch_services() {
  docker compose up -d --no-build --pull never --no-deps --wait --wait-timeout 165 backend &&
  docker compose up -d --no-build --pull never --no-deps --wait --wait-timeout 55 web
}

download_images() {
  local url="$1" bytes="$2" output="$3"
  local chunk=$(( (bytes + 5) / 6 )) start end
  local -a requests=() parts=()
  for (( start=0; start<bytes; start+=chunk )); do
    end=$(( start + chunk - 1 ))
    if (( end >= bytes )); then end=$(( bytes - 1 )); fi
    local piece="$output.part.${#parts[@]}"
    parts+=("$piece")
    requests+=(-4fsS --retry 2 --connect-timeout 10 --max-time 600 \
      --range "$start-$end" --max-filesize "$(( end - start + 1 ))" -o "$piece" "$url" --next)
  done
  unset "requests[${#requests[@]}-1]"
  curl --parallel --parallel-immediate --parallel-max 6 --fail-early "${requests[@]}"
  cat -- "${parts[@]}" > "$output"
  rm -- "${parts[@]}"
}

sha="$(main_revision)"
if [[ "$(revision gcmb-backend-1)" == "$sha" && "$(revision gcmb-web-1)" == "$sha" ]]; then
  exit 0
fi
if [[ -f "$state/failed" && "$(cat "$state/failed")" == "$sha" ]]; then
  exit 0
fi

work="$(mktemp -d "$state/incoming.XXXXXX")"
switched=0
finish() {
  local status=$? after
  if (( switched == 1 && status != 0 )); then
    printf '%s\n' "$sha" > "$state/failed"
    if after="$(schema_fingerprint)" && [[ "$after" == "$before_schema" ]]; then
      echo "Deployment $sha failed. Restoring the previous images."
      if docker tag "$old_backend" gcmb-backend:latest &&
        docker tag "$old_web" gcmb-web:latest && switch_services; then
        echo 'Previous images restored.'
      else
        printf 'Rollback of %s failed. Backup: %s\n' "$sha" "$backup" > "$state/needs-review"
      fi
    else
      printf 'Flyway history changed or could not be read during %s. Backup: %s\n' "$sha" "$backup" > "$state/needs-review"
    fi
  fi
  rm -rf -- "$work"
  exit "$status"
}
trap finish EXIT
trap 'exit 143' TERM
trap 'exit 130' INT

http_code="$(curl -4sS --connect-timeout 10 --max-time 25 -o "$work/release.json" -w '%{http_code}' "$api/releases/tags/vps-auto")"
[[ "$http_code" != 404 ]] || exit 0
[[ "$http_code" == 200 ]]
asset="$(jq -r --arg name "gcmb-$sha.tar.gz" '.assets[] | select(.name == $name and .state == "uploaded") | [.id, .digest, .size] | @tsv' "$work/release.json")"
proof_id="$(jq -r --arg name "gcmb-$sha.sigstore.json" '.assets[] | select(.name == $name and .state == "uploaded") | .id' "$work/release.json")"
[[ -n "$asset" && -n "$proof_id" ]] || exit 0
IFS=$'\t' read -r asset_id digest bytes <<< "$asset"
[[ "$asset_id" =~ ^[0-9]+$ && "$proof_id" =~ ^[0-9]+$ && "$digest" =~ ^sha256:[0-9a-f]{64}$ && "$bytes" =~ ^[1-9][0-9]*$ ]]
free_bytes="$(df -B1 --output=avail "$state" | tail -n 1)"
if (( free_bytes < bytes + 1073741824 )); then
  echo 'Insufficient space for the GCMB bundle and local backup.' >&2
  exit 1
fi

echo "Downloading main $sha"
image_url="$(curl -4fsS --connect-timeout 10 --max-time 25 -o /dev/null -w '%{redirect_url}' \
  -H 'Accept: application/octet-stream' "$api/releases/assets/$asset_id?download=$(date +%s)")"
[[ "$image_url" == https://release-assets.githubusercontent.com/* ]]
download_images "$image_url" "$bytes" "$work/images.tar.gz"
printf '%s  %s\n' "${digest#sha256:}" "$work/images.tar.gz" | sha256sum --check
curl -4fLsS --connect-timeout 10 --max-time 25 \
  -H 'Accept: application/octet-stream' "$api/releases/assets/$proof_id?download=$sha" -o "$work/proof.json"
GH_NO_UPDATE_NOTIFIER=1 /usr/local/lib/gcmb/gh attestation verify "$work/images.tar.gz" \
  --bundle "$work/proof.json" --repo minhcao2004/GCMB \
  --custom-trusted-root /usr/local/lib/gcmb/trusted-root.jsonl \
  --signer-workflow minhcao2004/GCMB/.github/workflows/deploy-vps.yml \
  --source-ref refs/heads/main --source-digest "$sha" --deny-self-hosted-runners
[[ "$(main_revision)" == "$sha" ]] || exit 0
docker image load -i "$work/images.tar.gz"
rm -- "$work/images.tar.gz"
[[ "$(revision "gcmb-backend:$sha")" == "$sha" && "$(revision "gcmb-web:$sha")" == "$sha" ]]

old_backend="$(docker inspect -f '{{.Image}}' gcmb-backend-1)"
old_web="$(docker inspect -f '{{.Image}}' gcmb-web-1)"
before_schema="$(schema_fingerprint)"
[[ "$before_schema" =~ ^[0-9a-f]{32}$ ]]
docker compose config --quiet
mkdir "$work/backup"
docker compose exec -T db sh -c 'exec pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' </dev/null > "$work/backup/gcmb.dump"
docker compose exec -T db pg_restore --list < "$work/backup/gcmb.dump" > "$work/backup/archive-list.txt"
test -s "$work/backup/archive-list.txt"
docker compose exec -T backend tar -C /app/data/attachments -cf - . </dev/null | gzip -1 > "$work/backup/attachments.tar.gz"
gzip --test "$work/backup/attachments.tar.gz"
printf '%s\n' "$old_backend" "$old_web" "$before_schema" > "$work/backup/before.txt"
backup="$state/backup-$(date -u +%Y%m%dT%H%M%SZ)-$sha"
mv -- "$work/backup" "$backup"

echo "Deploying main $sha"
switched=1
docker tag "gcmb-backend:$sha" gcmb-backend:latest
docker tag "gcmb-web:$sha" gcmb-web:latest
switch_services
[[ "$(revision gcmb-backend-1)" == "$sha" && "$(revision gcmb-web-1)" == "$sha" ]]
curl -4fsS --retry 3 --connect-timeout 5 --max-time 12 "$site/api/v1/auth/health" | jq -e '.status == "UP"' >/dev/null
curl -4fsS --connect-timeout 5 --max-time 12 "$site/dang-nhap" > "$work/web.html"
grep -q '/static/js/main\.' "$work/web.html"
switched=0
rm -f -- "$state/failed"
echo "Deployed main $sha"

# Keep the last two automatic backups and their image tags.
mapfile -t expired < <(find "$state" -maxdepth 1 -type d -name 'backup-*' -printf '%f\n' | sort -r | tail -n +3)
for name in "${expired[@]}"; do
  if [[ "$name" =~ ^backup-[0-9]{8}T[0-9]{6}Z-([0-9a-f]{40})$ ]]; then
    expired_sha="${BASH_REMATCH[1]}"
    if [[ "$expired_sha" != "$sha" ]]; then
      docker image rm "gcmb-backend:$expired_sha" "gcmb-web:$expired_sha" 2>/dev/null || true
    fi
    rm -rf -- "$state/$name"
  fi
done
