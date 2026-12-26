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

# Half past twelve in Cairo: after dhuhr, and the next hour has no other prayer.
adb shell cmd alarm set-timezone Africa/Cairo
adb shell settings put global auto_time 0
adb shell cmd alarm set-time $(( ($(date +%s) / 86400 * 86400 + 10 * 3600 + 1800) * 1000 ))
sleep 2

# Start as a returning user who already chose Cairo.
UID_=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
python3 scripts/device-seed.py scripts/device-prefs "$(adb shell date +%s | tr -d '\r')"
adb push scripts/device-prefs/. /data/local/tmp/prefs/ >/dev/null
adb shell "mkdir -p /data/data/$PKG/shared_prefs && cp /data/local/tmp/prefs/*.xml /data/data/$PKG/shared_prefs/ && chown -R $UID_:$UID_ /data/data/$PKG/shared_prefs && restorecon -R /data/data/$PKG"
adb logcat -G 8M; adb logcat -c

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
open() { adb shell am start -W -n $PKG/com.example.MainActivity --es open_tab "$1" | grep -E 'TotalTime|Error'; sleep "${2:-4}"; }
alive() { adb shell pidof $PKG >/dev/null || { echo "::error::app is not running after $1"; FAIL=1; }; }

echo "== cold start =="
for i in 1 2 3; do adb shell am force-stop $PKG; sleep 1; adb shell am start -W -n $PKG/com.example.MainActivity | grep TotalTime; sleep 3; done
sleep 6
# This build's number is lower than the published one, so the app offers an "update": close it.
adb shell input keyevent KEYCODE_BACK; sleep 2; open today 3
shot 00_home; alive launch

# Taps the middle of the first thing on screen whose text starts with $1.
tap() {
  adb shell uiautomator dump /sdcard/w.xml >/dev/null 2>&1; adb pull /sdcard/w.xml /tmp/w.xml >/dev/null 2>&1
  XY=$(python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as E
for n in E.parse('/tmp/w.xml').iter('node'):
    if n.get('text', '').startswith(sys.argv[1]):
        a = list(map(int, re.findall(r'\d+', n.get('bounds')))); print((a[0] + a[2]) // 2, (a[1] + a[3]) // 2); break
PY
)
  [ -n "$XY" ] && adb shell input tap $XY || { echo "::error::nothing on screen starts with: $1"; FAIL=1; }
  sleep 2
}

for s in ${SCREENS:-today hub hifzplan salah qiyam appointments reciters mushaf khatmat settings stats galaxy review mutashabihat compare books journal audio prayer}; do
  open "$s" 4; shot "$s"; alive "$s"
  case "$s" in today|hub|hifzplan|salah|qiyam|appointments) adb shell input swipe 540 1700 540 500 300; sleep 1; shot "${s}_2";; esac
done

echo "== qiyam prayer page =="
open qiyam 3; for i in 1 2; do adb shell input swipe 540 1700 540 500 300; sleep 1; done
tap "ابدأ الصلاة"; shot y1_qiyam_prayer; tap "الركعة التالية"; shot y2_qiyam_next; tap "كفاية كده"; sleep 1; shot y3_qiyam_done
adb shell cat /data/data/$PKG/shared_prefs/noor_qiyam.xml | tr -d "\n"; echo

playing() { sleep 12; adb shell dumpsys media_session | grep -A25 "$PKG" | grep -m2 -E 'state=PlaybackState|description='; }
echo "== Google Assistant request =="
adb shell am start -W -a android.media.action.MEDIA_PLAY_FROM_SEARCH -n $PKG/com.example.MainActivity --es query "'سورة الكهف'" | grep -E 'Error|Status'
playing; shot y4_assistant; alive assistant
echo "== quick settings tile =="
TILE=$PKG/com.example.playback.RecitationTileService
adb shell input keyevent KEYCODE_HOME
adb shell cmd statusbar add-tile $TILE; adb shell cmd statusbar expand-settings; sleep 3; shot y5_tile
adb shell cmd statusbar click-tile $TILE; playing; adb shell cmd statusbar collapse; alive tile
adb shell am force-stop $PKG; adb shell cmd statusbar expand-settings; sleep 2
echo "from a stopped app:"; adb shell cmd statusbar click-tile $TILE; R=$(playing); echo "$R"; adb shell cmd statusbar collapse
echo "$R" | grep -q PLAYING || { echo "::error::the tile did not start the recitation"; FAIL=1; }
adb shell input keyevent KEYCODE_MEDIA_STOP; adb shell am force-stop $PKG; open today 4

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
adb shell dumpsys audio | grep -E "$UID_" | grep -E 'new player|event:|focus' | tail -12
adb shell cmd statusbar expand-notifications; sleep 2; shot zz_salawat; adb shell cmd statusbar collapse
if { adb logcat -d; adb shell dumpsys audio; } | grep -E 'AudioHardening' | grep -q "$PKG"; then echo "::error::Android silenced the salawat reminder"; FAIL=1; fi

echo "== crashes =="
adb logcat -b crash -d | head -60
adb logcat -b crash -d | grep -q "$PKG" && { echo "::error::the app crashed"; FAIL=1; }
adb shell dumpsys activity exit-info $PKG | grep -E 'reason|description' | head -10
exit $FAIL
