#!/usr/bin/env bash
#
# End-to-end test: rescheduling a program notifies its enrolled learners through Kafka.
#
#   admin login -> register learner -> create program -> enroll learner
#   -> update the program's dates -> eCampus publishes to Kafka
#   -> notification-service logs "Notify learner <id> : learning object <id> RESCHEDULED on <date>"
#
# Black-box: only HTTP calls and container logs, never the Java code or the database.
# Runs its own Compose project (own containers, database, broker, volumes) on other host ports,
# so it doesn't touch the dev stack, and removes everything at the end.
#
# Usage (from anywhere):  e2e/run.sh
#   E2E_KEEP=true e2e/run.sh   keep the stack running afterwards, to debug
# Needs: docker (with compose), curl, the root .env file (see DOCKER.md). jq is optional.

set -euo pipefail   # stop on any error, on unset variables, and on failures inside pipes

cd "$(dirname "$0")/.."   # repository root, where compose.yaml and .env are

PROJECT=ecampus-e2e
export ECAMPUS_HOST_PORT="${ECAMPUS_HOST_PORT:-18080}"
export NOTIFICATIONS_HOST_PORT="${NOTIFICATIONS_HOST_PORT:-18081}"
export KAFKA_HOST_PORT="${KAFKA_HOST_PORT:-19092}"
BASE_URL="http://localhost:${ECAMPUS_HOST_PORT}"
ADMIN_USER="${E2E_ADMIN_USER:-admin}"          # bootstrap admin created by AdminDataSeeder
ADMIN_PASSWORD="${E2E_ADMIN_PASSWORD:-admin}"
KEEP="${E2E_KEEP:-false}"
RUN_ID="$(date +%s)"                           # unique data per run: old log lines can't match

WORK_DIR="$(mktemp -d)"
COOKIES="$WORK_DIR/cookies.txt"                # jwt + JSESSIONID (the CSRF token lives in the session)
RESPONSE="$WORK_DIR/response.json"
CSRF_TOKEN=""                                  # fetched ONCE after login and reused, like a real client

compose() { docker compose -p "$PROJECT" "$@"; }

# jq parses JSON; if it isn't installed, run it from its Docker image instead
if ! command -v jq >/dev/null; then
    jq() { docker run --rm -i ghcr.io/jqlang/jq:1.7.1 "$@"; }
fi

cleanup() {
    rm -rf "$WORK_DIR"
    if [ "$KEEP" = true ]; then
        echo "Stack kept: docker compose -p $PROJECT logs | down -v"
    else
        compose down -v --remove-orphans >/dev/null 2>&1 || true
    fi
}
trap cleanup EXIT   # runs on success, on failure and on Ctrl+C

step() { echo "▶ $*"; }

# Messages go to stderr: fail is often called inside $(...), whose stdout is captured
fail() {
    {
        echo "--- last ecampus logs";       compose logs --no-log-prefix --tail 30 ecampus
        echo "--- last notifications logs"; compose logs --no-log-prefix --tail 30 notifications
        echo "❌ FAIL: $*"   # last, so it's what you see at the bottom of the output
    } >&2
    exit 1
}

# request METHOD PATH EXPECTED_STATUS [JSON_BODY]: checks the HTTP status, prints the response body
request() {
    local method=$1 path=$2 expected=$3 body=${4:-}
    local args=(--silent --output "$RESPONSE" --write-out '%{http_code}'
        --request "$method" --cookie "$COOKIES" --cookie-jar "$COOKIES"
        --header 'Content-Type: application/json')

    if [ -n "$CSRF_TOKEN" ]; then args+=(--header "X-CSRF-TOKEN: $CSRF_TOKEN"); fi
    if [ -n "$body" ]; then args+=(--data "$body"); fi

    local status
    status=$(curl "${args[@]}" "$BASE_URL$path") || status="no response"
    [ "$status" = "$expected" ] \
        || fail "$method $path returned HTTP $status, expected $expected: $(cat "$RESPONSE" 2>/dev/null)"
    cat "$RESPONSE"
}

# wait_for SECONDS DESCRIPTION COMMAND...: retries COMMAND every second (Awaitility, in Bash)
wait_for() {
    local timeout=$1 description=$2; shift 2
    for ((i = 0; i < timeout; i++)); do
        if "$@" >/dev/null 2>&1; then return 0; fi
        sleep 1
    done
    fail "timed out after ${timeout}s waiting for: $description"
}

# ---------------------------------------------------------------------------------------------

step "Starting the stack (project $PROJECT, eCampus on port $ECAMPUS_HOST_PORT)"
compose up --detach --build --wait --quiet-pull
wait_for 90 "eCampus to answer HTTP" curl --silent --fail "$BASE_URL/csrf"

step "Logging in as admin '$ADMIN_USER'"
request POST /admin/login 200 "{\"username\":\"$ADMIN_USER\",\"password\":\"$ADMIN_PASSWORD\"}" >/dev/null
CSRF_TOKEN=$(request GET /csrf 200 | jq -r .token)

step "Registering a learner"
LEARNER_ID=$(request POST /register 201 \
    "{\"username\":\"e2e-learner-$RUN_ID\",\"password\":\"e2e-password\"}" | jq -r .id)
echo "  learner id = $LEARNER_ID"

step "Creating a program"
PROGRAM_ID=$(request POST /programs 201 \
    "{\"title\":\"E2E program $RUN_ID\",\"description\":\"end-to-end test\",\"startDate\":\"2030-01-10\",\"endDate\":\"2030-01-20\"}" \
    | jq -r .id)
echo "  program id = $PROGRAM_ID"

step "Enrolling the learner in the program"
request POST /admin/enrollements 201 \
    "{\"learnerId\":$LEARNER_ID,\"learningObjectId\":$PROGRAM_ID}" >/dev/null

step "Rescheduling the program (new dates publish a RESCHEDULED notification)"
NEW_START=2030-02-10
request PUT "/programs/$PROGRAM_ID" 200 \
    "{\"title\":\"E2E program $RUN_ID\",\"description\":\"end-to-end test\",\"startDate\":\"$NEW_START\",\"endDate\":\"2030-02-20\"}" >/dev/null

EXPECTED="Notify learner $LEARNER_ID : learning object $PROGRAM_ID RESCHEDULED on $NEW_START"
step "Waiting for the notification service to log: $EXPECTED"
notification_logged() { compose logs notifications | grep --quiet --fixed-strings "$EXPECTED"; }
wait_for 30 "the notification log line" notification_logged

echo "✅ PASS: the reschedule went through eCampus, Kafka and the notification service"
