#!/usr/bin/env bash
# Takes the screenshots of the store page from the real release APK on an emulator.
set -u
PKG=com.aistudio.nooralmurattil.qrxvkp
APK=${1:?apk}
OUT=${2:-shots}
mkdir -p "$OUT"

adb wait-for-device
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
adb install -r -g "$APK" || exit 1
for s in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $s 0; done
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put system accelerometer_rotation 0

# Half past twelve in Cairo, tomorrow: the same hour as the device test.
adb shell cmd alarm set-timezone Africa/Cairo
adb shell settings put global auto_time 0
adb shell cmd alarm set-time $(( ($(date +%s) / 86400 * 86400 + 86400 + 10 * 3600 + 1800) * 1000 ))
sleep 2

# A user who already chose Cairo.
UID_=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
python3 scripts/device-seed.py scripts/device-prefs "$(adb shell date +%s | tr -d '\r')"
adb push scripts/device-prefs/. /data/local/tmp/prefs/ >/dev/null
adb shell "mkdir -p /data/data/$PKG/shared_prefs && cp /data/local/tmp/prefs/*.xml /data/data/$PKG/shared_prefs/ && chown -R $UID_:$UID_ /data/data/$PKG/shared_prefs && restorecon -R /data/data/$PKG"

# A clean status bar: full battery and signal, no notifications.
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
clean() { demo enter; demo clock -e hhmm 1230; demo battery -e level 100 -e plugged false; demo network -e wifi show -e level 4 -e fully true; demo notifications -e visible false; }

shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "took $1"; }
open() { adb shell am start -W -n $PKG/com.example.MainActivity --es open_tab "$1" | grep -E 'TotalTime|Error'; sleep "${2:-5}"; }
seen() { for i in $(seq 1 "$2"); do adb logcat -d -s "$3:*" | grep -qE "$1" && return; sleep 5; done; echo "::warning::never seen: $1"; }

open today 12; clean; sleep 2
for s in today mushaf hub hifzplan salah prayer adhkar hisn stories sky khatmat ramadan umrah hajj kids studio reciters stats privacy; do open "$s" 6; shot "$s"; done

# The two 3D places are drawn in software here, so give them time.
open cinema 20; shot cinema; adb shell input keyevent KEYCODE_BACK; sleep 2
open mosque 75; seen "The hall (is ready|stays)" 60 Mosque; shot mosque; adb shell input keyevent KEYCODE_BACK; sleep 2
open haram 12; seen "can be seen" 20 Haram; sleep 8; shot haram; adb shell input keyevent KEYCODE_BACK
adb shell pidof $PKG >/dev/null || { echo "::error::the app is not running at the end"; exit 1; }
