#!/bin/sh
# Regression check on an emulator or test phone (debug build, signed in to tools/fluxmock.py): rapid Back on a pushed
# screen (three quick taps, or typing while the back button has keyboard focus, where Space presses it) must leave
# the Chats tab showing, never a blank tab. Usage: sh tools/check-rapid-back.sh <adb serial> [package]
SERIAL=${1:?adb serial, e.g. emulator-5554}
PKG=${2:-com.vknxworks.fluxctrl.debug}
adb() { command adb -s "$SERIAL" "$@"; }
OPEN() { adb shell am start -a com.vknxworks.fluxctrl.OPEN -n "$PKG/com.vknxworks.fluxctrl.MainActivity" --es target "$1" >/dev/null 2>&1; }
ok=0
check() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  if adb shell cat /sdcard/ui.xml | grep -q 'text="Chats"'; then echo "PASS: $1"; else echo "FAIL: $1 (blank or wrong screen)"; ok=1; fi
}
OPEN chats; sleep 2; OPEN channel/3001; sleep 4
adb shell input text "Hello%sfrom%sthe%semulator"; sleep 3; check "typing with the back button focused"
OPEN chats; sleep 2; OPEN channel/3001; sleep 4
adb shell "input tap 111 212; input tap 111 212; input tap 111 212"; sleep 3; check "triple tap on Back"
exit $ok
