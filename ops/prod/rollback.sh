#!/usr/bin/env bash
# Manual 1-command rollback to the previous verified GHCR image digest & frontend snapshot (M08-T03).
# Note: rolling back the container image does NOT revert Flyway DB migrations;
# restore a pre-deploy dump from /opt/latesteventschool/backups/ if a schema rollback is required.
set -euo pipefail

BASE_DIR="/opt/latesteventschool"
PREV_DIR="${BASE_DIR}/previous"
ENV_FILE="${BASE_DIR}/.env"
CURRENT_FILE="${BASE_DIR}/current-release.txt"
LOG_FILE="${BASE_DIR}/logs/deploy.log"

mkdir -p "${BASE_DIR}/logs"

if [[ ! -f "${PREV_DIR}/app.env" ]]; then
  echo "ERROR: No previous release snapshot found in ${PREV_DIR}" >&2
  exit 1
fi

PREV_TAG="$(cat "${PREV_DIR}/release-tag.txt" 2>/dev/null || echo previous)"
echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) [rollback] Restoring image release ${PREV_TAG}..." | tee -a "${LOG_FILE}"

cp "${PREV_DIR}/app.env" "${ENV_FILE}"
if [[ -d "${PREV_DIR}/frontend" ]]; then
  rm -rf "${BASE_DIR}/frontend.rollback" "${BASE_DIR}/frontend.old"
  cp -a "${PREV_DIR}/frontend" "${BASE_DIR}/frontend.rollback"
  chmod -R u=rwX,go=rX,go-w "${BASE_DIR}/frontend.rollback"
  mv "${BASE_DIR}/frontend" "${BASE_DIR}/frontend.old" 2>/dev/null || true
  mv "${BASE_DIR}/frontend.rollback" "${BASE_DIR}/frontend"
  rm -rf "${BASE_DIR}/frontend.old"
fi
printf '%s\n' "${PREV_TAG}" > "${CURRENT_FILE}"

(cd "${BASE_DIR}" && docker compose up -d --force-recreate backend </dev/null)

for _ in $(seq 1 30); do
  if curl -fsS --max-time 3 http://127.0.0.1:8080/actuator/health 2>/dev/null | grep -q '"status":"UP"'; then
    root_code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 http://127.0.0.1:80/)"
    api_code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 http://127.0.0.1:80/api/v1/sources)"
    act_code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 http://127.0.0.1:80/actuator/health)"
    echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) [rollback] OK: ${PREV_TAG} UP (/=${root_code}, api=${api_code}, actuator=${act_code})" | tee -a "${LOG_FILE}"
    exit 0
  fi
  sleep 2
done

echo "ERROR: Backend did not become healthy after rollback to ${PREV_TAG}" >&2
exit 1
