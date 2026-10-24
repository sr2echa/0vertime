#!/usr/bin/env bash
# Emulator helpers for manual/visual testing. Usage: source scripts/dev.sh
# Coordinates are in the 896x2000 space of a downscaled screenshot (device is 1280x2856).
export PATH="$PATH:/opt/homebrew/share/android-commandlinetools/platform-tools"
export JAVA_HOME="${JAVA_HOME:-/Library/Java/JavaVirtualMachines/jdk-17.jdk/Contents/Home}"
SHOTS="${SHOTS:-/tmp/shots}"; mkdir -p "$SHOTS"
S=1.43
tap()  { adb shell input tap $(awk "BEGIN{printf \"%d %d\", $1*$S, $2*$S}"); }
swipe() { adb shell input swipe $(awk "BEGIN{printf \"%d %d %d %d\", $1*$S, $2*$S, $3*$S, $4*$S}") 300; }
shot() { adb exec-out screencap -p > "$SHOTS/$1.png"; }
relaunch() { adb shell am force-stop app.overtime; adb shell am start -n app.overtime/.MainActivity >/dev/null; }
