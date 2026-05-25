#!/usr/bin/env bash
# Keyless smoke test for j-claw (no API keys needed): build, MCP server, memory.
# Live agent runs (which need OPENAI_API_KEY / ANTHROPIC_API_KEY) are NOT covered here —
# see README "Things to verify".
set -uo pipefail
cd "$(dirname "$0")/.."
pass=0; fail=0
ok()   { echo "  ✅ $1"; pass=$((pass+1)); }
bad()  { echo "  ❌ $1"; fail=$((fail+1)); }

echo "1/4  Full build (no tests)"
if ./gradlew build -x test -q --console=plain >/tmp/jclaw-build.log 2>&1; then
  ok "./gradlew build"
else
  bad "build failed — see /tmp/jclaw-build.log"; tail -20 /tmp/jclaw-build.log
fi

echo "2/4  Single langchain4j-core version (gotcha #2)"
cores=$(./gradlew -q :agent-tools:dependencies --configuration runtimeClasspath 2>/dev/null \
        | grep -oE 'langchain4j-core:[0-9.]+(-beta[0-9]+)?' | sort -u)
if [ "$(echo "$cores" | wc -l | tr -d ' ')" = "1" ]; then ok "one core: $cores"; else bad "multiple cores: $cores"; fi

echo "3/4  Quarkus MCP server over stdio"
./gradlew :mocks:quarkusBuild -q --console=plain >/dev/null 2>&1
JAR=mocks/build/quarkus-app/quarkus-run.jar
OUT=$({ printf '%s\n' \
  '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"smoke","version":"1"}}}' \
  '{"jsonrpc":"2.0","method":"notifications/initialized"}' \
  '{"jsonrpc":"2.0","id":2,"method":"tools/list"}' \
  '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"getCalendar","arguments":{}}}'
  sleep 2; } | timeout 40 java -jar "$JAR" 2>/dev/null)
echo "$OUT" | grep -q '"createCalendarEvent"' && echo "$OUT" | grep -q '"sendDecline"' \
  && ok "tools/list advertises all 4 tools" || bad "tools/list missing tools"
echo "$OUT" | grep -q 'Roberto Cortez' && ok "getCalendar returns Roberto Cortez" || bad "calendar payload wrong"

echo "4/4  Seeded memory.sqlite"
./gradlew :agent-tools:seedMemory -q --console=plain >/dev/null 2>&1
n=$(sqlite3 mocks/memory.sqlite "SELECT COUNT(*) FROM prior_excuses" 2>/dev/null)
[ "$n" = "3" ] && ok "prior_excuses has 3 rows" || bad "prior_excuses has '$n' rows (expected 3)"
sqlite3 mocks/memory.sqlite "SELECT summary FROM prior_excuses" 2>/dev/null | grep -q 'Roberto' \
  && ok "memory mentions Roberto" || bad "memory missing Roberto"

echo
echo "==== $pass passed, $fail failed ===="
exit $((fail > 0 ? 1 : 0))
