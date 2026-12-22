#!/usr/bin/env bash
# Starts the freshly built APK on the emulator, fails if it does not stay up, and captures what the
# main screens actually look like so a person (and the agent) can check them instead of guessing.
#
# Run by the smoke job in .github/workflows/build-apk.yml. It is a file rather than an inline
# script because the emulator action hands its script to /bin/sh, which mangles a multi-line if.
#
# Screens captured: the screen the app opens on, Settings, and a chat. A capture that cannot be
# reached is reported and skipped; it never fails the build, because the point of the smoke test is
# that the app stays up, and the pictures are evidence, not a gate.
set -euo pipefail

APK="${1:?usage: smoke-release-apk.sh path/to/app.apk}"
PACKAGE="com.mohammed.wuppbuild"
ACTIVITY="com.wa.beastclient.MainActivity"
OUT="${SMOKE_SHOT_DIR:-$PWD/smoke-shots}"

mkdir -p "$OUT"
echo "screenshots will be written to $OUT"

# One screen: a PNG plus the UI hierarchy as XML, so the structure can be read as well as looked at.
shot() {
  local name="$1"
  adb exec-out screencap -p > "$OUT/$name.png" 2>/dev/null || echo "screencap failed for $name"
  if adb shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1; then
    adb pull /sdcard/window.xml "$OUT/$name.xml" >/dev/null 2>&1 || true
  fi
  echo "captured $name: $(ls -l "$OUT/$name.png" 2>/dev/null | awk '{print $5}') bytes"
}

# Finds the first node whose text or content description matches a regex and taps its centre.
# Returns non-zero when nothing matches, so the caller can say so and move on.
tap_label() {
  local pattern="$1"
  adb shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1 || return 1
  adb pull /sdcard/window.xml "$OUT/.window.xml" >/dev/null 2>&1 || return 1
  local point
  point="$(python3 - "$OUT/.window.xml" "$pattern" <<'PY'
import re, sys

path, pattern = sys.argv[1], sys.argv[2]
xml = open(path, encoding="utf-8", errors="ignore").read()
rx = re.compile(pattern, re.IGNORECASE)
for tag in re.findall(r"<node[^>]*>", xml):
    text = re.search(r'text="([^"]*)"', tag)
    desc = re.search(r'content-desc="([^"]*)"', tag)
    label = " ".join(x.group(1) for x in (text, desc) if x)
    if not label.strip() or not rx.search(label):
        continue
    bounds = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if bounds:
        x = (int(bounds.group(1)) + int(bounds.group(3))) // 2
        y = (int(bounds.group(2)) + int(bounds.group(4))) // 2
        print(f"{x} {y}")
        break
PY
)"
  rm -f "$OUT/.window.xml"
  [ -n "$point" ] || return 1
  # shellcheck disable=SC2086
  adb shell input tap $point
  return 0
}

echo "installing $APK"
adb install -r "$APK"

adb logcat -c || true
adb shell am start -W -n "$PACKAGE/$ACTIVITY"

sleep 20

PID="$(adb shell pidof "$PACKAGE" | tr -d '\r' || true)"
echo "process after 20s: ${PID:-MISSING}"

shot "01-first-screen"

# The first launch of an unpaired install sits on the welcome screen. Get past it the way a person
# would, without granting anything, so the screens behind it can be captured too.
if tap_label 'Continue anyway|Skip|تخطي|المتابعة'; then
  sleep 5
  shot "02-after-setup"
fi

# Settings is reachable from the tab bar whenever the app is not stuck on the welcome screen.
if tap_label 'Settings|الإعدادات'; then
  sleep 4
  shot "03-settings"
else
  echo "no Settings tab on this screen; the app is probably still on setup or pairing"
fi

# A chat: back to the list, then tap the first conversation row. An unpaired install has no
# conversations, so this often lands on an empty list; the capture then shows exactly that.
adb shell input keyevent KEYCODE_BACK || true
sleep 2
adb shell input tap 540 700 || true
sleep 4
shot "04-chat"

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
ls -l "$OUT"
