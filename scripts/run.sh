#!/usr/bin/env bash
# Launch a j-claw round in the TamboUI three-pane shell — from a REAL terminal.
#
# TamboUI needs a TTY. `./gradlew run` does NOT work for it: the Gradle daemon has no
# terminal, so JLine falls back to a "dumb terminal" and you see a blank screen. This
# script builds the install dist and execs the binary directly in YOUR terminal.
#
# Usage:  scripts/run.sh [1|2|3|4]      (default 4 = the headline pipeline)
#         JCLAW_UI=console scripts/run.sh 4   # force the plain console UI instead
set -euo pipefail
cd "$(dirname "$0")/.."

round="${1:-4}"
case "$round" in
  1) mod="round1-chatbot"   ;;
  2) mod="round2-tools-mcp" ;;
  3) mod="round3-memory"    ;;
  4) mod="round4-pipeline"  ;;
  *) echo "usage: scripts/run.sh [1|2|3|4]"; exit 2 ;;
esac

# Rounds 2–4 need the mock MCP server jar and the seeded memory.
if [ "$round" != "1" ]; then
  [ -f mocks/build/quarkus-app/quarkus-run.jar ] || ./gradlew :mocks:quarkusBuild -q
  [ -f mocks/memory.sqlite ]                     || ./gradlew :agent-tools:seedMemory -q
fi

echo "Building $mod ..."
./gradlew ":$mod:installDist" -q

export JCLAW_UI="${JCLAW_UI:-tamboui}"
echo "Launching $mod (JCLAW_UI=$JCLAW_UI). Ctrl-C or 'q' to quit."
exec "$mod/build/install/$mod/bin/$mod"
