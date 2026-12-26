#!/usr/bin/env bash
# Drives the real release APK on an emulator: opens every screen, takes screenshots, makes the
# background alarms ring for real, and fails if the app crashed or Android silenced its sound.
set -u
PKG=com.aistudio.nooralmurattil.qrxvkp
APK=${1:?apk}
OUT=${2:-shots}
mkdir -p "$OUT"
FAIL=0

adb wait-for-device
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
adb install -r -g "$APK" || exit 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell settings put secure immersive_mode_confirmations confirmed

# Start as a returning user who already chose Cairo.
UID_=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
adb push scripts/device-prefs/. /data/local/tmp/prefs/ >/dev/null
adb shell "mkdir -p /data/data/$PKG/shared_prefs && cp /data/local/tmp/prefs/*.xml /data/data/$PKG/shared_prefs/ && chown -R $UID_:$UID_ /data/data/$PKG/shared_prefs && restorecon -R /data/data/$PKG"
adb logcat -G 8M; adb logcat -c

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
open() { adb shell am start -W -n $PKG/com.example.MainActivity --es open_tab "$1" | grep -E 'TotalTime|Error'; sleep "${2:-4}"; }
alive() { adb shell pidof $PKG >/dev/null || { echo "::error::app is not running after $1"; FAIL=1; }; }

echo "== cold start =="
for i in 1 2 3; do adb shell am force-stop $PKG; sleep 1; adb shell am start -W -n $PKG/com.example.MainActivity | grep TotalTime; sleep 3; done
sleep 8; shot 00_home; alive launch

for s in ${SCREENS:-today hub hifzplan salah qiyam appointments reciters mushaf khatmat settings stats galaxy review mutashabihat compare books journal audio prayer}; do
  open "$s" 4; shot "$s"; alive "$s"
  case "$s" in today|hub|hifzplan|salah|qiyam|appointments) adb shell input swipe 540 1700 540 500 300; sleep 1; shot "${s}_2";; esac
done

echo "== background sound (salawat reminder) =="
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
echo "SDK $SDK"
adb shell input keyevent KEYCODE_HOME; sleep 2
NEXT=$(adb shell dumpsys alarm | grep -A6 "$PKG" | grep -B1 -A5 SALAWAT | head -8); echo "$NEXT"
adb logcat -c
NOW=$(adb shell date +%s | tr -d '\r')
# Jump to just before the next salawat reminder and let the alarm ring by itself.
NEXT_MS=$(( (NOW + ${SALAWAT_IN:-3600} ) * 1000 - 20000 ))
adb shell cmd alarm set-time $NEXT_MS
for i in $(seq 1 12); do
  sleep 4
  adb shell dumpsys audio | grep -E "u/pid:$UID_/|AudioHardening" | tail -3
done
adb shell dumpsys activity services $PKG | grep -E 'ServiceRecord|isForeground' | head
adb logcat -d | grep -iE 'AudioHardening|SalawatReminder|SalawatService|AdhanPlayer|ForegroundServiceStartNotAllowed' | head -20
shot zz_salawat
if adb logcat -d | grep -E 'AudioHardening' | grep -q "$PKG"; then echo "::error::Android silenced the salawat reminder"; FAIL=1; fi

echo "== crashes =="
adb logcat -b crash -d | head -60
adb logcat -b crash -d | grep -q "$PKG" && { echo "::error::the app crashed"; FAIL=1; }
adb shell dumpsys activity exit-info $PKG | grep -E 'reason|description' | head -10
exit $FAIL
