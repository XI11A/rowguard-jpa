#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE_FILE="${ROOT_DIR}/rowguard-demo/docker-compose.yml"
REPORT_HTML="${ROOT_DIR}/target/demo-report.html"
REPORT_JSON="${ROOT_DIR}/target/demo-report.json"

DB_ENGINE="${ROWGUARD_DEMO_DB:-postgres}"
if [ "${1:-}" = "--db" ] && [ -n "${2:-}" ]; then
  DB_ENGINE="$2"
fi

case "${DB_ENGINE}" in
  postgres)
    SERVICE="postgres"
    JDBC_URL="jdbc:postgresql://localhost:5432/rowguard_demo"
    COMPOSE_ARGS=()
    ;;
  mysql)
    SERVICE="mysql"
    JDBC_URL="jdbc:mysql://localhost:3306/rowguard_demo"
    COMPOSE_ARGS=(--profile mysql)
    ;;
  mariadb)
    SERVICE="mariadb"
    JDBC_URL="jdbc:mariadb://localhost:3307/rowguard_demo"
    COMPOSE_ARGS=(--profile mariadb)
    ;;
  *)
    echo "Unsupported demo database '${DB_ENGINE}'. Expected: postgres, mysql, or mariadb." >&2
    exit 2
    ;;
esac

echo "Starting ${DB_ENGINE} demo database..."
docker compose -f "${COMPOSE_FILE}" "${COMPOSE_ARGS[@]}" up -d "${SERVICE}"

echo "Waiting for ${DB_ENGINE} to become ready..."
ready=0
for _ in $(seq 1 40); do
  if [ "${DB_ENGINE}" = "postgres" ]; then
    if docker compose -f "${COMPOSE_FILE}" exec -T postgres pg_isready -U rowguard_admin -d rowguard_demo >/dev/null 2>&1; then
      ready=1
      break
    fi
  elif [ "${DB_ENGINE}" = "mysql" ]; then
    if docker compose -f "${COMPOSE_FILE}" exec -T mysql mysqladmin ping -h localhost -uroot -prowguard_root --silent >/dev/null 2>&1; then
      ready=1
      break
    fi
  else
    if docker compose -f "${COMPOSE_FILE}" exec -T mariadb healthcheck.sh --connect --innodb_initialized >/dev/null 2>&1; then
      ready=1
      break
    fi
  fi
  sleep 2
done

if [ "${ready}" -ne 1 ]; then
  echo "${DB_ENGINE} demo database did not become ready in time." >&2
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
  --jdbc-url "${JDBC_URL}" \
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
