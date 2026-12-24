#!/usr/bin/env bash
# Runs app/src/androidTest on a virtual phone: phone-tests.sh emulator-5580 app.apk tests.apk
# Never use a real phone: the tests belong to a phone without treks.
set -euo pipefail
phone=$1
app=$2
tests=$3

case "$phone" in
  emulator-*) ;;
  *)
    echo "::error::These tests run only on a virtual phone, not on $phone."
    exit 1
    ;;
esac

adb=adb
if ! command -v "$adb" > /dev/null 2>&1 && [ -n "${ANDROID_HOME:-}" ] && [ -x "$ANDROID_HOME/platform-tools/adb" ]; then
  adb="$ANDROID_HOME/platform-tools/adb"
fi

"$adb" -s "$phone" install -r "$app"
"$adb" -s "$phone" install -r "$tests"
output=$("$adb" -s "$phone" shell am instrument -w com.trektalk.app.test/androidx.test.runner.AndroidJUnitRunner | tr -d '\r')
echo "$output"

# "am instrument" reports success even when a test fails, so its text decides. No tests at all is a failure too.
if ! grep -qE '^OK \([1-9][0-9]* tests?\)$' <<< "$output"; then
  echo "::error::The tests on the virtual phone failed or did not finish."
  exit 1
fi
