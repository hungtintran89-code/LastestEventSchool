#!/usr/bin/env bash
# One-command operator control script for LatestEventSchool on VM / VPS.
# Usage: sgu <start|stop|stop-tunnel|status|url|update|logs|poweroff>
set -euo pipefail

BASE_DIR="${SGU_BASE_DIR:-/opt/latesteventschool}"
LOG_DIR="${BASE_DIR}/logs"
LOCK_FILE="${LOG_DIR}/ctl.lock"
TUNNEL_LOG="${LOG_DIR}/tunnel.log"
TUNNEL_PID_FILE="${LOG_DIR}/tunnel.pid"
URL_FILE="${BASE_DIR}/current-url.txt"
RELEASE_FILE="${BASE_DIR}/current-release.txt"
CD_TIMER="sgu-notice-cd.timer"
LOCAL_ORIGIN="http://127.0.0.1:80"
HEALTH_URL="http://127.0.0.1:8080/actuator/health"

log() {
  printf '%s [sgu] %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"
}

die() {
  printf '%s [sgu] ERROR: %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*" >&2
  exit 1
}

acquire_lock() {
  mkdir -p "${LOG_DIR}"
  exec 9>"${LOCK_FILE}"
  if ! flock -n 9; then
    die "Mot lenh sgu khac dang chay (${LOCK_FILE}); vui long doi vai giay."
  fi
}

unit_installed() {
  systemctl list-unit-files "$1" --no-legend 2>/dev/null | grep -q "^$1"
}

ensure_service_active() {
  local svc="$1"
  if ! unit_installed "${svc}"; then
    return 0
  fi
  if ! systemctl is-active --quiet "${svc}"; then
    log "Dang bat ${svc}..."
    sudo systemctl start "${svc}"
  fi
}

ensure_service_stopped() {
  local svc="$1"
  if ! unit_installed "${svc}"; then
    return 0
  fi
  if systemctl is-active --quiet "${svc}"; then
    log "Dang dung ${svc}..."
    sudo systemctl stop "${svc}"
  fi
}

is_cloudflared_pid() {
  local pid="$1"
  [[ "${pid}" =~ ^[0-9]+$ ]] || return 1
  [[ "${pid}" != "$$" ]] || return 1
  kill -0 "${pid}" 2>/dev/null || return 1
  [[ -r "/proc/${pid}/cmdline" ]] || return 1
  local argv0
  argv0="$(tr '\0' '\n' < "/proc/${pid}/cmdline" 2>/dev/null | head -n 1)"
  [[ "${argv0}" == "cloudflared" || "${argv0}" == */cloudflared ]]
}

active_tunnel_pid() {
  if [[ -f "${TUNNEL_PID_FILE}" ]]; then
    local pid
    pid="$(tr -d '[:space:]' < "${TUNNEL_PID_FILE}" 2>/dev/null || true)"
    if is_cloudflared_pid "${pid}"; then
      printf '%s\n' "${pid}"
      return 0
    fi
  fi
  return 1
}

extract_tunnel_url() {
  [[ -f "${TUNNEL_LOG}" ]] || return 1
  grep -Eo 'https://[a-z0-9-]+\.trycloudflare\.com' "${TUNNEL_LOG}" | tail -n 1
}

wait_for_backend_and_nginx() {
  log "Dang doi backend san sang (${HEALTH_URL})..."
  local i body
  for i in $(seq 1 45); do
    body="$(curl -fsS --max-time 3 "${HEALTH_URL}" 2>/dev/null || true)"
    if [[ "${body}" == *'"status":"UP"'* ]]; then
      break
    fi
    if [[ "${i}" -eq 45 ]]; then
      die "Backend khong len trang thai UP sau 90 giay. Kiem tra: sgu logs backend"
    fi
    sleep 2
  done

  local code_root code_api code_act
  code_root="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 5 "${LOCAL_ORIGIN}/" || printf '000')"
  code_api="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 5 "${LOCAL_ORIGIN}/api/v1/public-config" || printf '000')"
  code_act="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 5 "${LOCAL_ORIGIN}/actuator/health" || printf '000')"
  if [[ "${code_root}" != "200" || "${code_api}" != "200" || "${code_act}" != "404" ]]; then
    die "Nginx smoke check loi (/=${code_root}, /api=${code_api}, /actuator=${code_act})"
  fi
  log "Local stack OK (/=200, /api=200, /actuator=404)."
}

stop_tunnel_internal() {
  local stopped="false"
  local pid
  if pid="$(active_tunnel_pid)"; then
    log "Dang tat Cloudflare Tunnel (PID ${pid})..."
    kill "${pid}" 2>/dev/null || true
    for _ in $(seq 1 10); do
      if ! kill -0 "${pid}" 2>/dev/null; then
        break
      fi
      sleep 0.5
    done
    if kill -0 "${pid}" 2>/dev/null; then
      kill -9 "${pid}" 2>/dev/null || true
    fi
    stopped="true"
  fi
  # Clean up any leftover quick tunnel pointed at 127.0.0.1:80 started manually.
  local extra
  for extra in $(pgrep -f "cloudflared tunnel .*127\.0\.0\.1:80" 2>/dev/null || true); do
    if is_cloudflared_pid "${extra}"; then
      log "Dang tat tien trinh cloudflared cu (PID ${extra})..."
      kill "${extra}" 2>/dev/null || true
      stopped="true"
    fi
  done
  rm -f "${TUNNEL_PID_FILE}" "${URL_FILE}"
  if [[ "${stopped}" == "true" ]]; then
    log "Da ngat link Internet (tunnel)."
  else
    log "Tunnel khong dang chay."
  fi
}

print_banner() {
  local url="$1"
  local live_status="$2"
  local rel="unknown"
  if [[ -f "${RELEASE_FILE}" ]]; then
    rel="$(head -n 1 "${RELEASE_FILE}" | tr -d '\r\n')"
  fi
  cat <<EOF

====================================================================
  BANG TIN SU KIEN — DANG CHAY (${live_status})
--------------------------------------------------------------------
  Link cong khai (gui nguoi khac) : ${url}
  Link quan tri (/admin)          : ${url}/admin
  Phien ban image                 : ${rel}
--------------------------------------------------------------------
  Xem lai link / trang thai       : sgu status
  Lay rieng link                  : sgu url
  Ngat link mang (van cao ngam)   : sgu stop-tunnel
  Tat toan bo du an (giu DB)      : sgu stop
  Tat an toan ca may ao VM        : sgu poweroff
====================================================================
  Luu y: Quick Tunnel doi URL moi moi lan bat lai. Neu can link
  xac nhan/huy trong Email tro dung URL nay, cap nhat Public URL
  trong trang /admin -> Cai dat.

EOF
}

cmd_start() {
  local wait_dns="true"
  while [[ $# -gt 0 ]]; do
    case "$1" in
      --no-wait) wait_dns="false"; shift ;;
      *) die "Tham so khong hop le cho start: $1" ;;
    esac
  done

  acquire_lock
  command -v docker >/dev/null 2>&1 || die "Chua cai docker."
  command -v cloudflared >/dev/null 2>&1 || die "Chua cai cloudflared."
  [[ -f "${BASE_DIR}/docker-compose.yml" ]] || die "Khong tim thay ${BASE_DIR}/docker-compose.yml"

  log "Dang khoi dong stack Docker (Postgres + Redis + Backend)..."
  (cd "${BASE_DIR}" && docker compose up -d </dev/null)
  ensure_service_active "nginx"
  ensure_service_active "${CD_TIMER}"
  wait_for_backend_and_nginx

  local pid url=""
  if pid="$(active_tunnel_pid)" && [[ -f "${URL_FILE}" ]]; then
    url="$(tr -d '[:space:]' < "${URL_FILE}")"
    if [[ "${url}" =~ ^https://[a-z0-9-]+\.trycloudflare\.com$ ]]; then
      log "Cloudflare Tunnel da chay san (PID ${pid}) — giu nguyen link cu."
      print_banner "${url}" "DA SAN SANG"
      return 0
    fi
  fi

  # Remove any stale/manual quick tunnel before starting a managed one.
  stop_tunnel_internal
  : > "${TUNNEL_LOG}"

  log "Dang mo Cloudflare Quick Tunnel (IPv4 + HTTP/2 -> ${LOCAL_ORIGIN})..."
  nohup cloudflared tunnel \
    --edge-ip-version 4 \
    --protocol http2 \
    --url "${LOCAL_ORIGIN}" \
    > "${TUNNEL_LOG}" 2>&1 < /dev/null &
  pid="$!"
  printf '%s\n' "${pid}" > "${TUNNEL_PID_FILE}"

  local i registered="false"
  for i in $(seq 1 30); do
    if ! kill -0 "${pid}" 2>/dev/null; then
      tail -n 25 "${TUNNEL_LOG}" >&2 || true
      rm -f "${TUNNEL_PID_FILE}"
      die "cloudflared thoat som; xem log tai ${TUNNEL_LOG}"
    fi
    if [[ -z "${url}" ]]; then
      url="$(extract_tunnel_url || true)"
    fi
    if grep -q "Registered tunnel connection" "${TUNNEL_LOG}" 2>/dev/null; then
      registered="true"
    fi
    if [[ -n "${url}" && "${registered}" == "true" ]]; then
      break
    fi
    sleep 1
  done

  if [[ -z "${url}" ]]; then
    tail -n 25 "${TUNNEL_LOG}" >&2 || true
    die "Khong lay duoc URL tu cloudflared sau 30 giay."
  fi

  printf '%s\n' "${url}" > "${URL_FILE}"
  chmod 644 "${URL_FILE}"
  log "Da cap link: ${url} (PID ${pid})."

  local live_status="DANG LAN TRUYEN DNS"
  if [[ "${wait_dns}" == "true" ]]; then
    log "Dang kiem tra link HTTPS cong khai (toi da 60s cho DNS Cloudflare)..."
    for i in $(seq 1 12); do
      if curl -fsS --max-time 5 "${url}/api/v1/public-config" >/dev/null 2>&1; then
        live_status="ONLINE — HTTP 200"
        log "Link da truy cap duoc tu Internet!"
        break
      fi
      sleep 5
    done
  fi

  print_banner "${url}" "${live_status}"
}

cmd_stop_tunnel() {
  acquire_lock
  stop_tunnel_internal
}

cmd_stop() {
  acquire_lock
  stop_tunnel_internal
  ensure_service_stopped "${CD_TIMER}"
  ensure_service_stopped "nginx"
  if [[ -f "${BASE_DIR}/docker-compose.yml" ]]; then
    log "Dang dung Docker Compose (giu nguyen volume PostgreSQL)..."
    (cd "${BASE_DIR}" && docker compose down </dev/null)
  fi
  log "Da tat toan bo du an an toan (du lieu DB van giu nguyen). Bat lai bang: sgu start"
}

cmd_poweroff() {
  acquire_lock
  stop_tunnel_internal
  log "Dang tat may ao VM an toan (graceful shutdown Nginx + Docker + PostgreSQL)..."
  sudo poweroff
}

cmd_url() {
  local pid url
  if ! pid="$(active_tunnel_pid)" || [[ ! -f "${URL_FILE}" ]]; then
    die "Tunnel chua bat. Chay: sgu start"
  fi
  url="$(tr -d '[:space:]' < "${URL_FILE}")"
  [[ -n "${url}" ]] || die "Khong doc duoc URL. Chay: sgu start"
  printf '%s\n' "${url}"
}

cmd_status() {
  printf '=== TRANG THAI DU AN (%s) ===\n' "$(date '+%Y-%m-%d %H:%M:%S %Z')"
  if [[ -f "${RELEASE_FILE}" ]]; then
    printf 'Release     : %s\n' "$(head -n 1 "${RELEASE_FILE}" | tr -d '\r\n')"
  fi
  printf 'Nginx       : %s\n' "$(systemctl is-active nginx 2>/dev/null || printf 'inactive')"
  if unit_installed "${CD_TIMER}"; then
    printf 'CD Timer    : %s\n' "$(systemctl is-active "${CD_TIMER}" 2>/dev/null || printf 'inactive')"
  fi
  local pid url
  if pid="$(active_tunnel_pid)"; then
    url="$(tr -d '[:space:]' < "${URL_FILE}" 2>/dev/null || extract_tunnel_url || printf 'unknown')"
    printf 'Tunnel      : active (PID %s)\n' "${pid}"
    printf 'Public URL  : %s\n' "${url}"
  else
    printf 'Tunnel      : stopped\n'
  fi
  printf '\n--- Containers ---\n'
  if [[ -f "${BASE_DIR}/docker-compose.yml" ]]; then
    (cd "${BASE_DIR}" && docker compose ps --format 'table {{.Name}}\t{{.Status}}' </dev/null 2>/dev/null || true)
  fi
  printf '\n--- Memory ---\n'
  free -h
}

cmd_update() {
  [[ -x "${BASE_DIR}/deploy.sh" ]] || die "Khong tim thay ${BASE_DIR}/deploy.sh"
  "${BASE_DIR}/deploy.sh" "$@"
}

cmd_logs() {
  local target="${1:-tunnel}"
  case "${target}" in
    tunnel)
      [[ -f "${TUNNEL_LOG}" ]] || die "Chua co ${TUNNEL_LOG}"
      tail -n 50 "${TUNNEL_LOG}"
      ;;
    deploy)
      [[ -f "${LOG_DIR}/deploy.log" ]] || die "Chua co ${LOG_DIR}/deploy.log"
      tail -n 50 "${LOG_DIR}/deploy.log"
      ;;
    backend)
      (cd "${BASE_DIR}" && docker compose logs --tail 60 backend </dev/null)
      ;;
    *)
      die "Chon log hop le: sgu logs [tunnel|backend|deploy]"
      ;;
  esac
}

usage() {
  cat <<'EOF'
LatestEventSchool Server Control (sgu)

Cach dung:
  sgu start [--no-wait]    Bat toan bo du an + mo Cloudflare Tunnel + in link gui nguoi khac
  sgu status               Xem trang thai container, Nginx, CD timer, RAM va link hien tai
  sgu url                  In rieng link HTTPS cong khai hien tai
  sgu stop-tunnel          Chi ngat link Internet (he thong van tu cao ngam trong VM)
  sgu stop                 Tat toan bo du an an toan (khong xoa du lieu DB)
  sgu poweroff             Ngat tunnel + tat em ca may ao VM (khong hong PostgreSQL)
  sgu update               Keo ban build moi nhat tu GHCR va deploy ngay
  sgu logs [tunnel|backend|deploy]  Xem 50 dong log gan nhat
EOF
}

cmd="${1:-help}"
if [[ $# -gt 0 ]]; then
  shift
fi

case "${cmd}" in
  start) cmd_start "$@" ;;
  stop) cmd_stop ;;
  stop-tunnel) cmd_stop_tunnel ;;
  status) cmd_status ;;
  url) cmd_url ;;
  update) cmd_update "$@" ;;
  logs) cmd_logs "$@" ;;
  poweroff) cmd_poweroff ;;
  -h|--help|help) usage ;;
  *)
    usage >&2
    exit 2
    ;;
esac
