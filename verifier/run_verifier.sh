#!/usr/bin/env bash
# Usage: verifier/run_verifier.sh [buggy|solution]
# Builds all five services in a temp dir, starts them, waits for the
# gateway to answer through to vehicle-service, then runs V01-V08.
# Exit code is the unittest exit code (buggy: non-zero, solution: 0).
set -u
MODE="${1:-buggy}"
case "$MODE" in buggy|solution) ;; *) echo "usage: $0 [buggy|solution]"; exit 2;; esac
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$(mktemp -d)"
echo "mode=$MODE"
echo "workspace=$ROOT"
echo "build_dir=$WORK"
java -version 2>&1 | head -1
mvn -version 2>/dev/null | head -1
python3 --version

for m in gateway appointment-service vehicle-service handover-service audit-service; do
  cp -r "$ROOT/$m" "$WORK/"
done
cp "$ROOT/pom.xml" "$WORK/"
find "$WORK" -name target -type d -prune -exec rm -rf {} +
if [ "$MODE" = "solution" ]; then
  cp -r "$ROOT/solution/." "$WORK/"
  rm -f "$WORK/README.md"
  echo "solution overlay applied"
fi

cd "$WORK" || exit 2
mvn -B -q -DskipTests package
BUILD_EXIT=$?
echo "build_exit_code=$BUILD_EXIT"
[ "$BUILD_EXIT" -ne 0 ] && exit "$BUILD_EXIT"
for m in gateway appointment-service vehicle-service handover-service audit-service; do
  [ -f "$m/target/$m-1.0.0.jar" ] || { echo "missing jar: $m/target/$m-1.0.0.jar"; exit 2; }
done

PIDS=""
cleanup() {
  # shellcheck disable=SC2086
  kill $PIDS 2>/dev/null
  # shellcheck disable=SC2086
  wait $PIDS 2>/dev/null
}
trap cleanup EXIT

for m in appointment-service vehicle-service handover-service audit-service gateway; do
  java -jar "$m/target/$m-1.0.0.jar" > "$m.log" 2>&1 &
  PIDS="$PIDS $!"
  echo "started $m pid=$!"
done

READY=0
for i in $(seq 1 120); do
  if curl -sf -o /dev/null -H 'Authorization: Bearer desktop-token' \
       -H 'X-Client-Type: DESKTOP' "http://localhost:18080/api/vehicles"; then
    echo "gateway_ready_after_seconds=$i"
    READY=1
    break
  fi
  sleep 1
done
if [ "$READY" -ne 1 ]; then
  echo "gateway_not_ready_after_seconds=120"
  for m in gateway appointment-service vehicle-service handover-service audit-service; do
    echo "----- $m.log (tail) -----"
    tail -n 40 "$m.log" 2>/dev/null
  done
  exit 2
fi

cd "$ROOT" || exit 2
GATEWAY_URL=http://localhost:18080 python3 -m unittest verifier.test_testdrive -v
TEST_EXIT=$?
echo "exit_code=$TEST_EXIT"
if [ "$TEST_EXIT" -ne 0 ]; then
  for m in gateway appointment-service vehicle-service handover-service audit-service; do
    echo "----- $m.log (tail) -----"
    tail -n 20 "$WORK/$m.log" 2>/dev/null
  done
fi
exit "$TEST_EXIT"
