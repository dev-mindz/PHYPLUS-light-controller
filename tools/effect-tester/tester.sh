#!/usr/bin/env bash
# Effect tester on the command line: plays the app's real effect code in node and prints a text
# timeline (no APK, no phone). Examples:
#   tools/effect-tester/tester.sh list
#   tools/effect-tester/tester.sh dups
#   tools/effect-tester/tester.sh check            # every inbox effect on every grid/mode/toggle
#   tools/effect-tester/tester.sh show WIG_WAG 2x2
#   tools/effect-tester/tester.sh show all 1x4 multi speed=0.8 ms=3000
# Options: [RxC] sync multi alt invert levels full speed=0.625 flashes=3 ms=2000 color=100 brightness=100
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
if [ $# -eq 0 ]; then sed -n '2,10p' "$0" | sed 's/^# \{0,1\}//'; exit 0; fi
"$here/../../gradlew" -q -p "$here" jsProductionExecutableCompileSync ${EFFECT_INBOX:+"-Pinbox=$EFFECT_INBOX"} >&2
exec node "$here/build/compileSync/js/main/productionExecutable/kotlin/effect-tester.js" "$@"
