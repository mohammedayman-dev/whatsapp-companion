#!/usr/bin/env bash
# Starts the freshly built APK on the emulator and fails if it does not stay up.
#
# Run by the smoke job in .github/workflows/build-apk.yml. It is a file rather than an inline
# script because the emulator action hands its script to /bin/sh, which mangles a multi-line if.
set -euo pipefail

APK="${1:?usage: smoke-release-apk.sh path/to/app.apk}"
PACKAGE="com.mohammed.wuppbuild"
ACTIVITY="com.wa.beastclient.MainActivity"

echo "installing $APK"
adb install -r "$APK"

adb logcat -c || true
adb shell am start -W -n "$PACKAGE/$ACTIVITY"

sleep 20

PID="$(adb shell pidof "$PACKAGE" | tr -d '\r' || true)"
echo "process after 20s: ${PID:-MISSING}"

adb logcat -d -b crash | tail -60 || true

if adb logcat -d -b crash | grep -q "FATAL EXCEPTION"; then
  echo "::error::the minified build crashed on start"
  exit 1
fi

if [ -z "$PID" ]; then
  echo "::error::the app process is not running 20s after start"
  exit 1
fi

echo "smoke test passed: $PACKAGE is running"
