#!/usr/bin/env bash
# Pull-based GHCR CD deployer for LatestEventSchool (M08-T03).
# Pulls immutable JRE 21 image from ghcr.io (no PAT required for public GHCR),
# extracts static frontend bundle for host Nginx, runs pre-deploy DB backup,
# recreates backend pinned by digest, verifies health + Nginx smoke gate,
# auto-rolls back on failure, and prunes obsolete images to protect 30 GB disk.
set -euo pipefail

BASE_DIR="/opt/latesteventschool"
LOG_DIR="${BASE_DIR}/logs"
LOG_FILE="${LOG_DIR}/deploy.log"
LOCK_FILE="${LOG_DIR}/deploy.lock"
PREV_DIR="${BASE_DIR}/previous"
ENV_FILE="${BASE_DIR}/.env"
CURRENT_FILE="${BASE_DIR}/current-release.txt"
GHCR_AUTH_FILE="${BASE_DIR}/secrets/ghcr.env"
ALERT_ENV_FILE="${BASE_DIR}/secrets/ops-alert.env"

DEFAULT_IMAGE="ghcr.io/hungtintran89-code/lastesteventschool:latest"
TARGET_IMAGE="${DEFAULT_IMAGE}"
NO_PULL="false"
FORCE_DEPLOY="false"
SKIP_BACKUP="false"

usage() {
  cat <<'EOF'
Usage:
  deploy.sh [--image <ghcr-or-local-image>] [--no-pull] [--force] [--skip-backup]
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --image) TARGET_IMAGE="${2:-}"; shift 2 ;;
    --no-pull) NO_PULL="true"; shift ;;
    --force) FORCE_DEPLOY="true"; shift ;;
    --skip-backup) SKIP_BACKUP="true"; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Unknown option: $1" >&2; usage; exit 2 ;;
  esac
done

mkdir -p "${LOG_DIR}" "${BASE_DIR}/frontend" "${BASE_DIR}/backups" "${BASE_DIR}/spool"

log() {
  local line
  line="$(date -u +%Y-%m-%dT%H:%M:%SZ) [deploy] $*"
  echo "${line}" | tee -a "${LOG_FILE}"
}

send_ops_alert() {
  local level="$1"
  local msg="$2"
  [[ -f "${ALERT_ENV_FILE}" ]] || return 0
  local bot_token="" chat_id="" on_success="false"
  while IFS='=' read -r k v; do
    k="${k// /}"
    v="${v%$'\r'}"
    case "$k" in
      OPS_ALERT_TELEGRAM_BOT_TOKEN) bot_token="$v" ;;
      OPS_ALERT_TELEGRAM_CHAT_ID) chat_id="$v" ;;
      OPS_ALERT_ON_SUCCESS) on_success="$v" ;;
    esac
  done < "${ALERT_ENV_FILE}"
  [[ -n "${bot_token}" && -n "${chat_id}" ]] || return 0
  if [[ "${level}" == "OK" && "${on_success}" != "true" ]]; then
    return 0
  fi
  printf 'url = "https://api.telegram.org/bot%s/sendMessage"\n' "${bot_token}" | \
    curl -fsS --max-time 10 -K - \
      --data-urlencode "chat_id=${chat_id}" \
      --data-urlencode "text=[SGU-OPS][${level}] ${msg}" >/dev/null 2>&1 || true
}

optional_ghcr_login() {
  [[ -f "${GHCR_AUTH_FILE}" ]] || return 0
  local ghcr_user="" ghcr_token=""
  while IFS='=' read -r k v; do
    k="${k// /}"
    v="${v%$'\r'}"
    case "$k" in
      GHCR_USERNAME) ghcr_user="$v" ;;
      GHCR_TOKEN) ghcr_token="$v" ;;
    esac
  done < "${GHCR_AUTH_FILE}"
  if [[ -n "${ghcr_user}" && -n "${ghcr_token}" ]]; then
    printf '%s\n' "${ghcr_token}" | docker login ghcr.io -u "${ghcr_user}" --password-stdin >/dev/null 2>&1
  fi
}

verify_runtime_health() {
  local attempt
  for attempt in $(seq 1 30); do
    if curl -fsS --max-time 3 http://127.0.0.1:8080/actuator/health 2>/dev/null | grep -q '"status":"UP"'; then
      break
    fi
    sleep 2
    if [[ "${attempt}" -eq 30 ]]; then
      log "ERROR: Backend /actuator/health did not become UP within 60s"
      return 1
    fi
  done

  local root_code api_code act_code
  root_code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 http://127.0.0.1:80/)"
  api_code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 http://127.0.0.1:80/api/v1/sources)"
  act_code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 http://127.0.0.1:80/actuator/health)"
  log "Smoke check: /=${root_code}, /api/v1/sources=${api_code}, /actuator/health=${act_code}"
  [[ "${root_code}" == "200" && "${api_code}" == "200" && "${act_code}" == "404" ]]
}

auto_rollback() {
  log "WARN: Starting automatic rollback to previous verified image..."
  if [[ ! -f "${PREV_DIR}/app.env" ]]; then
    log "ERROR: No previous release snapshot available for automatic rollback"
    send_ops_alert "CRITICAL" "Deploy ${RELEASE_LABEL} FAILED and no previous snapshot existed!"
    return 1
  fi
  cp "${PREV_DIR}/app.env" "${ENV_FILE}"
  if [[ -d "${PREV_DIR}/frontend" ]]; then
    rm -rf "${BASE_DIR}/frontend.rollback" "${BASE_DIR}/frontend.failed"
    cp -a "${PREV_DIR}/frontend" "${BASE_DIR}/frontend.rollback"
    chmod -R u=rwX,go=rX,go-w "${BASE_DIR}/frontend.rollback"
    mv "${BASE_DIR}/frontend" "${BASE_DIR}/frontend.failed" 2>/dev/null || true
    mv "${BASE_DIR}/frontend.rollback" "${BASE_DIR}/frontend"
    rm -rf "${BASE_DIR}/frontend.failed"
  fi
  if [[ -f "${PREV_DIR}/release-tag.txt" ]]; then
    cp "${PREV_DIR}/release-tag.txt" "${CURRENT_FILE}"
  fi
  (cd "${BASE_DIR}" && docker compose up -d --force-recreate backend </dev/null) >> "${LOG_FILE}" 2>&1 || true
  if verify_runtime_health; then
    local prev_label
    prev_label="$(cat "${CURRENT_FILE}" 2>/dev/null || echo unknown)"
    log "Rollback SUCCEEDED: restored ${prev_label} and passed health/smoke gates"
    send_ops_alert "ROLLBACK" "Deploy ${RELEASE_LABEL} failed smoke gate; auto-rolled back cleanly to ${prev_label}."
  else
    log "CRITICAL: Automatic rollback also failed healthcheck!"
    send_ops_alert "CRITICAL" "Deploy ${RELEASE_LABEL} FAILED and automatic rollback did NOT pass healthcheck!"
  fi
}

# Exclusive lock prevents overlapping systemd timer runs.
exec 9>"${LOCK_FILE}"
if ! flock -n 9; then
  log "Another deploy is already running; skipping."
  exit 0
fi

# 1. Pull image from GHCR (unless --no-pull for local drills)
if [[ "${NO_PULL}" != "true" ]]; then
  optional_ghcr_login
  log "Pulling image ${TARGET_IMAGE}..."
  docker pull -q "${TARGET_IMAGE}" </dev/null >> "${LOG_FILE}" 2>&1
fi

NEW_IMAGE_ID="$(docker image inspect --format '{{.Id}}' "${TARGET_IMAGE}")"
PINNED_REF="$(docker image inspect --format '{{if .RepoDigests}}{{index .RepoDigests 0}}{{end}}' "${TARGET_IMAGE}")"
if [[ -z "${PINNED_REF}" ]]; then
  # Local drill image without remote registry digest; keep explicit tag reference.
  PINNED_REF="${TARGET_IMAGE}"
fi
IMAGE_VERSION="$(docker image inspect --format '{{index .Config.Labels "org.opencontainers.image.version"}}' "${TARGET_IMAGE}" 2>/dev/null || true)"
RELEASE_LABEL="${IMAGE_VERSION:-${PINNED_REF}}"

CURRENT_IMAGE_ID=""
if [[ -f "${ENV_FILE}" ]]; then
  CURRENT_APP_IMAGE="$(sed -n 's/^APP_IMAGE=//p' "${ENV_FILE}" | head -n 1)"
  if [[ -n "${CURRENT_APP_IMAGE}" ]]; then
    CURRENT_IMAGE_ID="$(docker image inspect --format '{{.Id}}' "${CURRENT_APP_IMAGE}" 2>/dev/null || true)"
  fi
fi

if [[ "${FORCE_DEPLOY}" != "true" && -n "${CURRENT_IMAGE_ID}" && "${NEW_IMAGE_ID}" == "${CURRENT_IMAGE_ID}" ]]; then
  log "Already running image ${RELEASE_LABEL} (${NEW_IMAGE_ID:0:19}); nothing to do."
  exit 0
fi

# 2. Extract static frontend bundle safely from the immutable image (no container execution)
log "Extracting static frontend from ${RELEASE_LABEL}..."
rm -rf "${BASE_DIR}/frontend.next"
mkdir -p "${BASE_DIR}/frontend.next"
TEMP_CID="$(docker create "${PINNED_REF}" </dev/null)"
cleanup_temp_cid() {
  docker rm -f "${TEMP_CID}" >/dev/null 2>&1 || true
}
trap cleanup_temp_cid EXIT
docker cp "${TEMP_CID}:/app/frontend-dist/." "${BASE_DIR}/frontend.next/"
cleanup_temp_cid
trap - EXIT

if [[ ! -f "${BASE_DIR}/frontend.next/index.html" ]]; then
  rm -rf "${BASE_DIR}/frontend.next"
  log "ERROR: Image ${RELEASE_LABEL} missing /app/frontend-dist/index.html; aborting deploy."
  send_ops_alert "ERROR" "Rejected image ${RELEASE_LABEL}: missing /app/frontend-dist/index.html."
  exit 1
fi
chmod -R u=rwX,go=rX,go-w "${BASE_DIR}/frontend.next"

# 3. Pre-deploy DB backup
if [[ "${SKIP_BACKUP}" != "true" && -x "${BASE_DIR}/backup.sh" ]]; then
  if (cd "${BASE_DIR}" && docker compose ps --status running --services </dev/null 2>/dev/null | grep -qx postgres); then
    log "Running pre-deploy DB backup..."
    "${BASE_DIR}/backup.sh" </dev/null >> "${LOG_FILE}" 2>&1
  fi
fi

# 4. Snapshot previous release (.env + frontend) for rollback
PREV_LABEL="$(cat "${CURRENT_FILE}" 2>/dev/null || echo initial)"
if [[ -f "${ENV_FILE}" ]]; then
  log "Snapshotting previous release (${PREV_LABEL}) to ${PREV_DIR}..."
  rm -rf "${PREV_DIR}.tmp"
  mkdir -p "${PREV_DIR}.tmp"
  cp "${ENV_FILE}" "${PREV_DIR}.tmp/app.env"
  if [[ -d "${BASE_DIR}/frontend" ]]; then
    cp -a "${BASE_DIR}/frontend" "${PREV_DIR}.tmp/frontend"
  fi
  printf '%s\n' "${PREV_LABEL}" > "${PREV_DIR}.tmp/release-tag.txt"
  rm -rf "${PREV_DIR}"
  mv "${PREV_DIR}.tmp" "${PREV_DIR}"
fi

# 5. Swap frontend atomically and pin APP_IMAGE in .env
rm -rf "${BASE_DIR}/frontend.old"
mv "${BASE_DIR}/frontend" "${BASE_DIR}/frontend.old" 2>/dev/null || true
mv "${BASE_DIR}/frontend.next" "${BASE_DIR}/frontend"
rm -rf "${BASE_DIR}/frontend.old"

printf 'APP_IMAGE=%s\n' "${PINNED_REF}" > "${ENV_FILE}"

# 6. Recreate backend container and verify health + Nginx smoke gate
log "Deploying ${RELEASE_LABEL} (${PINNED_REF})..."
(cd "${BASE_DIR}" && docker compose up -d --force-recreate backend </dev/null) >> "${LOG_FILE}" 2>&1

if verify_runtime_health; then
  printf '%s\n' "${RELEASE_LABEL}" > "${CURRENT_FILE}"
  # Prune dangling/unused layers while keeping currently running & previous images intact.
  docker image prune -f >/dev/null 2>&1 || true
  log "SUCCESS: Deployed ${RELEASE_LABEL} (${NEW_IMAGE_ID:0:19}) and passed all health/smoke gates."
  send_ops_alert "OK" "Deployed ${RELEASE_LABEL} cleanly on $(hostname)."
else
  auto_rollback
  exit 1
fi
