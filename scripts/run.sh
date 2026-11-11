#!/usr/bin/env bash
# Runs one load test against a fresh copy of the shop API:
#   scripts/run.sh smoke | load | capacity | closed | open | regression
# Builds the project, starts the API on port 8088, waits until it answers, runs the Gatling simulation, stops the API.
# The exit code is Gatling's: non-zero when an assertion (service level objective) failed.
# "regression" is the load test against an API whose payment provider is five times slower (PAYMENT_MILLIS=250):
# it is expected to FAIL, which proves the SLO gate catches a slowdown.
set -euo pipefail

cd "$(dirname "$0")/.."
PORT=8088
case "${1:-smoke}" in
  smoke)    SIMULATION=SmokeSimulation ;;
  load)     SIMULATION=LoadSimulation ;;
  capacity) SIMULATION=CapacitySimulation ;;
  closed)   SIMULATION=ClosedModelSimulation ;;
  open)     SIMULATION=OpenModelSimulation ;;
  regression) SIMULATION=LoadSimulation; export PAYMENT_MILLIS=250 ;;
  *) echo "Usage: $0 smoke|load|capacity|closed|open|regression" >&2; exit 2 ;;
esac

./mvnw -B -q test-compile

java -cp target/classes com.niranjankagri.shopapi.ShopApi "$PORT" > target/shop-api.log 2>&1 &
API_PID=$!
# Stop the API however this script ends (success, failed assertion, Ctrl+C)
trap 'kill "$API_PID" 2>/dev/null || true' EXIT

for _ in $(seq 1 50); do
  curl -sf "http://localhost:$PORT/health" > /dev/null && break
  sleep 0.2
done
curl -sf "http://localhost:$PORT/health" > /dev/null || { echo "Shop API did not start; see target/shop-api.log" >&2; exit 1; }

set +e
./mvnw -B gatling:test -Dsimulation="com.niranjankagri.gatling.simulations.$SIMULATION" \
  -DbaseUrl="http://localhost:$PORT" 2>&1 | tee "target/gatling-$1.log"
STATUS=${PIPESTATUS[0]}
set -e

echo "$1 finished with exit code $STATUS"
exit "$STATUS"
