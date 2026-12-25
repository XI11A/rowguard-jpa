#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE_FILE="${ROOT_DIR}/rowguard-demo/docker-compose.yml"
REPORT_HTML="${ROOT_DIR}/target/demo-report.html"
REPORT_JSON="${ROOT_DIR}/target/demo-report.json"

echo "Starting PostgreSQL demo database..."
docker compose -f "${COMPOSE_FILE}" up -d

echo "Waiting for PostgreSQL to become ready..."
ready=0
for _ in $(seq 1 30); do
  if docker compose -f "${COMPOSE_FILE}" exec -T postgres pg_isready -U rowguard_admin -d rowguard_demo >/dev/null 2>&1; then
    ready=1
    break
  fi
  sleep 2
done

if [ "${ready}" -ne 1 ]; then
  echo "PostgreSQL demo database did not become ready in time." >&2
  exit 3
fi

echo "Building rowguard-jpa..."
(
  cd "${ROOT_DIR}"
  ./mvnw -B -DskipTests package
)

echo "Running rowguard scan against demo HR entities as read-only user rowguard_ro..."
mkdir -p "${ROOT_DIR}/target"
export ROWGUARD_DEMO_PASSWORD="${ROWGUARD_DEMO_PASSWORD:-rowguard_ro}"

set +e
"${ROOT_DIR}/bin/rowguard" scan \
  --classes "${ROOT_DIR}/rowguard-demo/target/classes" \
  --jdbc-url "jdbc:postgresql://localhost:5432/rowguard_demo" \
  --user "rowguard_ro" \
  --password-env "ROWGUARD_DEMO_PASSWORD" \
  --report "${REPORT_HTML}" \
  --json "${REPORT_JSON}"
scan_exit=$?
set -e

if [ "${scan_exit}" -gt 1 ]; then
  echo "Demo scan failed with unexpected exit code ${scan_exit}." >&2
  exit "${scan_exit}"
fi

echo "Demo scan completed (exit code ${scan_exit})."
echo "HTML report: ${REPORT_HTML}"
echo "JSON report: ${REPORT_JSON}"

if [ -z "${CI:-}" ]; then
  if [ "$(uname -s)" = "Darwin" ] && command -v open >/dev/null 2>&1; then
    open "${REPORT_HTML}" >/dev/null 2>&1 || true
  elif { [ -n "${DISPLAY:-}" ] || [ -n "${WAYLAND_DISPLAY:-}" ]; } && command -v xdg-open >/dev/null 2>&1; then
    nohup xdg-open "${REPORT_HTML}" >/dev/null 2>&1 </dev/null &
  fi
fi
