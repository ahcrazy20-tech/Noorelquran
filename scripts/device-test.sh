#!/usr/bin/env bash
# Drives the real release APK on an emulator: opens every screen, takes screenshots, makes the
# background alarms ring for real, and fails if the app crashed or Android silenced its sound.
set -u
PKG=com.aistudio.nooralmurattil.qrxvkp
APK=${1:?apk}
OUT=${2:-shots}
mkdir -p "$OUT"
FAIL=0
# One section only, to check a fix quickly. The whole run stays the default.
ONLY=""; case "${MESSAGE:-}" in *"[device: mosque]"*) ONLY=mosque; SCREENS=today;; *"[device: haram]"*) ONLY=haram; SCREENS=today;; *"[device: story]"*) ONLY=story; SCREENS="stories hub";; *"[device: book]"*) ONLY=book; SCREENS="today mushaf";; *"[device: live]"*) ONLY=live; SCREENS=today;; *"[device: seerah]"*) ONLY=seerah; SCREENS=today;; *"[device: rest]"*) ONLY=rest; SCREENS=today;; *"[device: teacher]"*) ONLY=teacher; SCREENS="today hub";; *"[device: english]"*) ONLY=english; SCREENS=today;; *"[device: journey]"*) ONLY=journey; SCREENS="today stats myfilm";; *"[device: alarms]"*) ONLY=alarms;; *"[device: check]"*) ONLY=check; SCREENS=today;; esac

crashes() {
  echo "== crashes =="
  adb logcat -b crash -d | head -60
  adb logcat -b crash -d | grep -q "$PKG" && { echo "::error::the app crashed"; FAIL=1; }
  # "isn't responding": what the main thread was waiting for. The emulator draws in software, one app at a time,
  # so a window waits here while a 3D hall is prepared (nSyncAndDrawFrame). Anything else is the app's own doing.
  for F in $(adb shell "grep -l 'Cmd line: $PKG' /data/anr/* 2>/dev/null"); do
    MAIN=$(adb shell cat "$F" | sed -n '/^"main"/,/^$/p' | head -60)
    if echo "$MAIN" | grep -m1 '^ *at ' | grep -q nSyncAndDrawFrame; then echo "::warning::a window waited for the emulator's software graphics ($F)"
    else echo "::error::the app stopped responding ($F)"; echo "$MAIN"; FAIL=1; fi
  done
  adb shell dumpsys activity exit-info $PKG | grep -E 'reason|description' | head -10
  exit $FAIL
}

adb wait-for-device
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
adb install -r -g "$APK" || exit 1
# The dialog of such a wait would cover the buttons of the next steps; the traces are read at the end.
adb shell settings put global hide_error_dialogs 1
# A dialog from before that line, when the emulator's own System UI was slow to start, stays over every screen: its owner starts again.
if adb shell dumpsys window windows | grep -q "Application Not Responding: com.android.systemui"; then
  echo "::warning::the emulator's System UI hung while starting, before the app was opened"; adb shell pkill -f com.android.systemui; sleep 15
fi
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell settings put secure immersive_mode_confirmations confirmed

# Tomorrow, because a certificate that was renewed this morning is not valid yet at an earlier hour.
# Half past twelve in Cairo: after dhuhr, and the next hour has no other prayer.
adb shell cmd alarm set-timezone Africa/Cairo
adb shell settings put global auto_time 0
adb shell cmd alarm set-time $(( ($(date +%s) / 86400 * 86400 + 86400 + 10 * 3600 + 1800) * 1000 ))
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
nodes = list(E.parse('/tmp/w.xml').iter('node'))
# The whole text first: a button before a sentence that begins with the same word.
for n in sorted(nodes, key=lambda n: n.get('text') != sys.argv[1]):
    if n.get('text', '').startswith(sys.argv[1]) or n.get('content-desc') == sys.argv[1]:
        a = list(map(int, re.findall(r'\d+', n.get('bounds')))); print((a[0] + a[2]) // 2, (a[1] + a[3]) // 2); break
PY
)
  [ -n "$XY" ] && adb shell input tap $XY || { echo "::error::nothing on screen starts with: $1"; FAIL=1; }
  sleep 2
}

for s in ${SCREENS:-today hub hifzplan salah qiyam appointments reciters mushaf khatmat settings stats galaxy review mutashabihat compare books journal audio prayer hisn ramadan zakat arqibla umrah kids home search studio sky routines stories hajj teacher myfilm}; do
  open "$s" 4; shot "$s"; alive "$s"
  case "$s" in today|hub|hifzplan|salah|qiyam|appointments|ramadan|zakat|kids|stats|prayer|studio|sky|stories|hajj|teacher) adb shell input swipe 540 1700 540 500 300; sleep 1; shot "${s}_2";; esac
done

# A new process that has already been told "later" about the published version.
fresh() { adb shell am force-stop $PKG; open today 9; adb shell uiautomator dump /sdcard/w.xml >/dev/null 2>&1; adb shell cat /sdcard/w.xml | grep -q "لاحقاً" && { adb shell input keyevent KEYCODE_BACK; sleep 2; }; }

# How much the phone works while nobody touches it: pictures drawn and processor time in ten seconds.
rest() {
  adb shell dumpsys gfxinfo $PKG reset >/dev/null; A=$(adb shell cat "/proc/$(adb shell pidof $PKG)/stat" | awk '{print $14 + $15}'); sleep 10
  B=$(adb shell cat "/proc/$(adb shell pidof $PKG)/stat" | awk '{print $14 + $15}'); N=$(adb shell dumpsys gfxinfo $PKG | grep -m1 'Total frames rendered' | grep -oE '[0-9]+')
  echo "at rest, $1: $N pictures, $(( (B - A) * 10 )) ms of processor"
}
rests() {
  # As on a real phone: the rest of the test runs with animations off.
  adb shell settings put global animator_duration_scale 1; restsOf "$1"; adb shell settings put global animator_duration_scale 0
}
restsOf() {
  fresh; sleep 5; rest "$1 today by day"; open hub 6; rest "$1 hub"; open mushaf 8; rest "$1 mushaf"
  open cinema 15; adb shell input keyevent KEYCODE_BACK; sleep 3; open mushaf 6; rest "$1 mushaf reciting"; open today 6; rest "$1 today reciting"
  adb shell input keyevent KEYCODE_HOME; sleep 4; rest "$1 reciting behind another app"
  adb shell input keyevent KEYCODE_MEDIA_STOP
  [ "$ONLY" = rest ] || return 0
  NOW=$(adb shell date +%s | tr -d '\r'); adb shell cmd alarm set-time $(( (NOW / 86400 * 86400 + 21 * 3600) * 1000 )); fresh; sleep 5; rest "$1 today at night"
  adb shell cmd alarm set-time $(( NOW * 1000 ))
}
if [ "$ONLY" = rest ]; then
  echo "== at rest: the version before, then this one =="
  if curl -sfL -o /tmp/before.apk https://github.com/ahcrazy20-tech/noorelquran/releases/download/v9.1-249/NoorAlMurattil-9.1-249.apk; then adb install -r -d /tmp/before.apk && rests "before"; adb install -r -d -g "$APK"; else echo "the version before could not be fetched"; fi
fi
if [ -z "$ONLY" ] || [ "$ONLY" = rest ]; then rests "now"; fi
[ "$ONLY" = rest ] && { open hub 6; shot hub_near; crashes; }

echo "== any sound at all =="
fresh; open cinema 15
R=$(adb shell dumpsys media_session | grep -A25 "$PKG" | grep -m2 -E 'state=PlaybackState|description='); echo "$R"
adb logcat -d | grep -A45 -E "Playback error|ExoPlayerImplInternal" | cut -c1-220 | head -70
echo "$R" | grep -q "PLAYING" || { echo "::error::nothing plays: stopping here"; exit 1; }
# Opened again while it recites: the process lives on, the screen is made anew.
P=$(adb shell pidof $PKG); adb shell am start -W --activity-clear-task -n $PKG/com.example.MainActivity --es open_tab cinema | grep -E 'TotalTime|Error'; sleep 6
[ "$P" = "$(adb shell pidof $PKG)" ] || { echo "::error::the app closed when it was opened again during a recitation"; FAIL=1; }
shot c1_cinema; sleep 4; shot c2_cinema; adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2; shot c3_cinema_paused; alive cinema
adb shell input keyevent KEYCODE_MEDIA_STOP; adb shell input keyevent KEYCODE_BACK

# Is this text on screen? The dump writes emoji as numbers, so the one in front is left out.
on() { adb shell uiautomator dump /sdcard/w.xml >/dev/null 2>&1; adb shell cat /sdcard/w.xml | grep -q "${1#* }"; }

# Two sections that the story check runs as well.
story_page() {
echo "== a story of the Quran =="
fresh; open stories 3; for i in $(seq 1 10); do on "🌊 موسى" && break; adb shell input swipe 540 1600 540 1000 1200; sleep 2; done; tap "🌊 موسى"; shot q1_story; tap "▶ اسمع"; sleep 14; shot q2_story_playing
R=$(adb shell dumpsys media_session | grep -A25 "$PKG" | grep -m2 -E 'state=PlaybackState|description='); echo "$R"
echo "$R" | grep -q PLAYING && echo "$R" | grep -q "القصص" || { echo "::error::the story is not playing"; FAIL=1; }
adb shell input keyevent KEYCODE_MEDIA_STOP; alive stories
}
ayat_video() {
echo "== a video of the ayat =="
which ffmpeg >/dev/null || sudo apt-get install -y -qq ffmpeg >/dev/null 2>&1
fresh; open studio 12; shot v3_studio; tap "اعمل الفيديو"; shot v4_working
VIDEO=; T0=$(date +%s)
for i in $(seq 1 60); do
  sleep 5; VIDEO=$(adb shell ls -t /sdcard/Movies/NoorAlMurattil/ 2>/dev/null | grep -m1 mp4 | tr -d '\r')
  [ -n "$VIDEO" ] && break
done
echo "exported in $(( $(date +%s) - T0 ))s: $VIDEO"; sleep 3; shot v5_done; alive studio
if [ -n "$VIDEO" ] && adb pull "/sdcard/Movies/NoorAlMurattil/$VIDEO" /tmp/v.mp4; then
  ffprobe -v error -show_entries format=duration,size:stream=codec_name,width,height,avg_frame_rate,nb_frames,duration,sample_rate -of compact /tmp/v.mp4
  ffmpeg -v error -i /tmp/v.mp4 -f null - 2>&1 | head -5
  ffmpeg -hide_banner -i /tmp/v.mp4 -af volumedetect,silencedetect=n=-45dB:d=0.4 -vn -f null - 2>&1 | grep -E 'mean_volume|max_volume|silence_'
  for t in 1 4 8; do ffmpeg -v error -ss $t -i /tmp/v.mp4 -frames:v 1 -y "$OUT/v6_frame_$t.png"; done
else echo "::error::no video was made"; FAIL=1; adb logcat -d | grep -iE 'studio|codec|EGL|muxer' | tail -30; fi
}

if [ "$ONLY" = journey ]; then
echo "== the film of the user's own journey =="
which ffmpeg >/dev/null || sudo apt-get install -y -qq ffmpeg >/dev/null 2>&1
echo "listening log after the recitation above:"; adb shell cat /data/data/$PKG/shared_prefs/noor_listening.xml | tail -3
adb shell input keyevent KEYCODE_MEDIA_STOP; fresh; adb logcat -c; open myfilm 20; for i in 1 2 3 4 5 6; do shot "j1_preview_$i"; sleep 7; done; alive myfilm
tap "احفظ الفيلم"; sleep 10; shot j2_working
VIDEO=; T0=$(date +%s); for i in $(seq 1 180); do sleep 8; VIDEO=$(adb shell ls -t /sdcard/Movies/NoorAlMurattil/ 2>/dev/null | grep -m1 noor_journey | tr -d '\r'); [ -n "$VIDEO" ] && break; adb shell pidof $PKG >/dev/null || break; [ $((i % 15)) = 0 ] && { shot j2_working; adb logcat -d -s Story:* | tail -2; }; done
echo "saved in $(( $(date +%s) - T0 ))s: $VIDEO"; sleep 4; shot j3_done; alive journey_film; adb logcat -d -s Story:* | tail -12
if [ -n "$VIDEO" ] && adb pull "/sdcard/Movies/NoorAlMurattil/$VIDEO" /tmp/journey.mp4; then
  ffprobe -v error -show_entries format=duration,size:stream=codec_name,width,height,avg_frame_rate,duration,sample_rate -of compact /tmp/journey.mp4
  ffmpeg -v error -i /tmp/journey.mp4 -f null - 2>&1 | head -5
  # Two voices with silence before, between and after them.
  ffmpeg -hide_banner -i /tmp/journey.mp4 -af volumedetect,silencedetect=n=-45dB:d=1.5 -vn -f null - 2>&1 | grep -E 'mean_volume|max_volume|silence_'
  D=$(ffprobe -v error -show_entries format=duration -of csv=p=0 /tmp/journey.mp4 | cut -d. -f1)
  for t in $(seq 3 4 "$D"); do ffmpeg -v error -ss "$t" -i /tmp/journey.mp4 -frames:v 1 -y "$OUT/$(printf 'j4_%03d' "$t").png"; done
else echo "::error::the film was not made"; FAIL=1; adb logcat -d | grep -iE 'studio|codec|EGL|muxer|Story' | tail -40; fi
crashes
fi

if [ -z "$ONLY" ] || [ "$ONLY" = story ]; then
echo "== the stories as films =="
seen() { for i in $(seq 1 "$2"); do adb logcat -d -s Story:* | grep -q "On screen: $1" && return; sleep 3; done; echo "::error::the film never showed: $1"; FAIL=1; }
adb shell settings put system accelerometer_rotation 0; fresh
film() { adb logcat -c; adb shell am start -W -n $PKG/com.example.MainActivity --es open_tab "story:$1" | grep Error; seen "$2" 20; sleep "${3:-9}"; shot "f_${1/:/_}"; alive "story $1"; adb logcat -d -s Story:* | grep -vE "beginning of" | tail -6 | cut -c1-200; adb logcat -d -s Story:* | grep "cannot draw" && { echo "::error::a world was not drawn: $2"; FAIL=1; }; adb shell input keyevent KEYCODE_BACK; sleep 2; }
film musa:6 TOWN 6
film harun:0 PEAKS 5
film musa:5 FIELD 5
adb shell am start -W -n $PKG/com.example.MainActivity --es open_tab story:fil | grep Error; sleep 14; shot f_controls
R=$(adb shell dumpsys media_session | grep -A25 "$PKG" | grep -m1 -E 'state=PlaybackState'); echo "$R" | grep -q PLAYING || { echo "::error::no recitation in the film"; FAIL=1; }
adb shell input keyevent KEYCODE_BACK; sleep 2
for s in nuh:3:ARK sulayman:2:PALACE kahf:1:CAVE yusuf:4:PRISON yusuf:0:SKY zakariyya:0:MIHRAB dhulqarnayn:1:BARRIER ukhdud:0:TRENCH salih:2:ROCK; do IFS=: read -r a b c <<< "$s"; film "$a:$b" "$c" 5; done
echo "== a story saved as a video =="
# The last scene of its story, and a touch only once it is drawn: building a world holds the whole emulator.
adb logcat -c; adb shell am start -W -n $PKG/com.example.MainActivity --es open_tab story:yahya:2 | grep Error; for i in $(seq 1 20); do adb logcat -d -s Story:* | grep -qE ": [0-9]+x[0-9]+ in" && break; sleep 1; done; sleep 2; shot f_before_save; adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 4; on "🎬 احفظ" || { adb shell input tap 540 500; sleep 3; }; tap "🎬 احفظ"; sleep 8; shot f_studio; tap "اعمل الفيديو"
VIDEO=; T0=$(date +%s); for i in $(seq 1 90); do sleep 5; VIDEO=$(adb shell ls -t /sdcard/Movies/NoorAlMurattil/ 2>/dev/null | grep -m1 noor_3_39 | tr -d '\r'); [ -n "$VIDEO" ] && break; done
echo "saved in $(( $(date +%s) - T0 ))s: $VIDEO"; sleep 3; shot f_saved; alive story_video; adb logcat -d -s Story:* | tail -4
which ffmpeg >/dev/null || sudo apt-get install -y -qq ffmpeg >/dev/null 2>&1
if [ -n "$VIDEO" ] && adb pull "/sdcard/Movies/NoorAlMurattil/$VIDEO" /tmp/story.mp4; then
  ffprobe -v error -show_entries format=duration,size:stream=codec_name,width,height,avg_frame_rate -of compact /tmp/story.mp4
  adb shell rm "/sdcard/Movies/NoorAlMurattil/$VIDEO"
  for t in 2 5; do ffmpeg -v error -ss $t -i /tmp/story.mp4 -frames:v 1 -y "$OUT/f_video_$t.png"; done
else echo "::error::the story was not saved"; FAIL=1; adb logcat -d | grep -iE 'studio|codec|EGL|muxer|Story' | tail -30; fi
adb shell input keyevent KEYCODE_BACK; sleep 1
fi
[ "$ONLY" = story ] && { story_page; ayat_video; crashes; }

if [ -z "$ONLY" ] || [ "$ONLY" = mosque ]; then
echo "== the mosque =="
# The emulator draws in software: give the hall time to be baked.
adb shell settings put system accelerometer_rotation 0
fresh; shot x0_today; open mosque 75; shot x1_first_row; sleep 5; shot x2_first_row; alive mosque
adb logcat -d -s Mosque:* | tail -8
adb logcat -d -s Mosque:* | grep -q "The hall can be seen" || { echo "::error::the mosque was not drawn"; FAIL=1; }
# The words must move with the reciter, not stand at the first slide.
[ "$(adb logcat -d -s Mosque:* | grep -c "The words: slide")" -ge 2 ] || { echo "::error::the words do not follow the reciter"; FAIL=1; }
R=$(adb shell dumpsys media_session | grep -A25 "$PKG" | grep -m1 -E 'state=PlaybackState'); echo "$R" | grep -q PLAYING && echo "recited in the mosque" || { echo "::error::no recitation in the mosque"; FAIL=1; }
adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 1; adb shell input tap 540 700; sleep 2; shot x3_controls
for p in "🌌 الصحن" "✨ وسط المسجد"; do tap "$p"; sleep 40; adb shell input tap 540 700; sleep 3; shot "x4_${#p}"; adb shell input tap 540 700; sleep 2; done
# A slow emulator may miss a swipe or a tap: bring the button into view first, then press it.
for i in 1 2 3 4; do
  adb shell uiautomator dump /sdcard/w.xml >/dev/null 2>&1; W=$(adb shell cat /sdcard/w.xml)
  echo "$W" | grep -q 'text="الليل"' && break
  echo "$W" | grep -q 'text="الظهر"' || { adb shell input tap 540 700; sleep 2; }
  adb shell input swipe 200 2020 900 2020 300; sleep 2
done
tap "الليل"; sleep 40; adb shell input tap 540 700; sleep 2; shot x5_night
adb shell input swipe 300 1200 900 1200 400; sleep 4; shot x6_turned; adb shell input swipe 540 900 540 1700 400; sleep 4; shot x7_up; alive mosque
for i in $(seq 1 15); do adb logcat -d -s Mosque:* | grep -qE "The hall (is ready|stays)" && break; sleep 10; done
adb logcat -d -s Mosque:* | tail -4; shot x8_sharp
adb logcat -d -s Mosque:* | grep -qE "The hall (is ready|stays)" || { echo "::error::the sharp hall was never finished"; FAIL=1; }
adb shell dumpsys gfxinfo $PKG | grep -m3 -E 'Total frames|Janky' ; adb shell dumpsys meminfo $PKG | grep -E 'TOTAL PSS|EGL|GL mtrack|Graphics'
adb shell input keyevent KEYCODE_BACK; sleep 2; adb shell input keyevent KEYCODE_MEDIA_STOP; alive mosque_closed
fi
# Both tags in one message: the mosque, then the Haram.
[ "$ONLY" = mosque ] && case "$MESSAGE" in *"[device: haram]"*) ONLY=haram;; *) crashes;; esac

echo "== the sheets of the mushaf =="
if [ -z "$ONLY" ] || [ "$ONLY" = book ]; then
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 0
fresh; open mushaf 5; shot p0_page
# A slow finger, photographed while it still holds the sheet: from the lower corner, then the upper one.
held() { adb shell input swipe $2 $3 $4 $5 6000 & sleep "$6"; shot "$1"; wait $!; sleep 2; }
held p1_lifted 150 1500 900 1350 1.5; held p2_rolling 150 1500 1000 1300 4; shot p3_turned; held p4_upper 150 850 900 950 3; held p5_back 900 1400 150 1400 3
adb shell settings put system user_rotation 1; sleep 7; shot p6_open_book; alive open_book
SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); LW=${SIZE#*x}; LH=${SIZE%x*}
held p7_book_rolling $((LW * 24 / 100)) $((LH * 75 / 100)) $((LW * 75 / 100)) $((LH * 65 / 100)) 3; shot p8_book_turned
held p9_book_landing $((LW * 24 / 100)) $((LH * 25 / 100)) $((LW * 85 / 100)) $((LH * 35 / 100)) 5
held pa_book_back $((LW * 75 / 100)) $((LH * 70 / 100)) $((LW * 25 / 100)) $((LH * 60 / 100)) 3; alive book_turned
adb shell input tap $((LW / 2 + LW * 12 / 100)) $((LH * 4 / 100)); sleep 2; shot pb_book_bar
adb shell settings put system user_rotation 0; sleep 5; shot pc_upright; alive book_closed
adb logcat -d -s Mushaf:* | tail -4
adb logcat -d -s Mushaf:* | grep -q "mushaf bend" || { echo "::error::the sheets of the mushaf stay flat"; FAIL=1; }
fi
[ "$ONLY" = book ] && crashes

if [ -z "$ONLY" ] || [ "$ONLY" = haram ]; then
echo "== the Haram =="
way() { adb logcat -d -s Haram:* | grep -c "On the way: $1"; }
until_() { for i in $(seq 1 "$2"); do [ "$(way "$1")" -ge 1 ] && return; sleep 3; done; echo "::error::never happened in the Haram: $1"; FAIL=1; }
fresh; shot g0_today; open haram 12; for i in $(seq 1 20); do adb logcat -d -s Haram:* | grep -q "can be seen" && break; sleep 3; done
adb logcat -d -s Haram:* | tail -8
adb logcat -d -s Haram:* | grep -q "can be seen" || { echo "::error::the Haram was not drawn"; FAIL=1; }
sleep 6; shot g1_arrive; alive haram
adb shell uiautomator dump /sdcard/w.xml >/dev/null 2>&1
OPT=$(adb shell cat /sdcard/w.xml | grep -o 'content-desc="الاختيارات"[^>]*bounds="[^"]*"' | grep -oE '[0-9]+' | tail -4 | tr '\n' ' '); set -- $OPT
[ $# = 4 ] && adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 2; shot g2_options; tap "سريع جداً"; tap "الليل"; adb shell input tap 540 900; sleep 2
tap "امشي"; until_ STONE 40; shot g3_stone; sleep 5; shot g4_tawaf; until_ CORNER 60; shot g5_corner; until_ LAP 40; shot g6_second
tap "تخطّي"; sleep 3; shot g7_maqam; tap "صلّيت"; sleep 4; shot g8_safa; tap "ابدأ السعي"; sleep 4; shot g9_sai; until_ GREEN 40; shot ga_green; until_ HILL 60; shot gb_marwa
adb logcat -d -s Haram:* | tail -12; alive haram_walk
adb shell input keyevent KEYCODE_BACK; sleep 2; alive haram_closed
fi
[ "$ONLY" = haram ] && crashes

if [ -z "$ONLY" ] || [ "$ONLY" = live ]; then
echo "== the call with Noor =="
adb shell pm grant $PKG android.permission.RECORD_AUDIO
open live 5; shot q0_live; alive live; adb shell input keyevent KEYCODE_BACK; sleep 2; alive live_closed
fi
[ "$ONLY" = live ] && crashes

if [ -z "$ONLY" ] || [ "$ONLY" = seerah ] || [ "$ONLY" = alarms ]; then
echo "== the seerah journey =="
open seerah 14; shot x1_seerah_road; alive seerah
tap "كمّل الطريق"; sleep 8; shot x2_seerah_thawr
for i in 1 2 3 4; do tap "كمّل الطريق"; sleep 2; done; sleep 8; shot x3_seerah_madinah
for i in 1 2 3; do tap "كمّل الطريق"; sleep 2; done; tap "ادخل المسجد"; sleep 9; shot x4_seerah_mosque
for i in 1 2; do tap "كمّل الطريق"; sleep 7; done; shot x5_seerah_minbar; alive seerah_mosque
tap "عن الرحلة ومصادرها"; sleep 1; shot x6_seerah_sources
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 2; alive seerah_closed
fi
[ "$ONLY" = seerah ] && crashes

if [ -z "$ONLY" ] || [ "$ONLY" = teacher ] || [ "$ONLY" = alarms ]; then
echo "== the teacher =="
open teacher 5; tap "ابدأ مع معلّمي"; sleep 2; shot w1_teacher; alive teacher
adb shell cat /data/data/$PKG/shared_prefs/noor_teacher.xml | tr -d "\n" | grep -q 'name="on" value="true"' || { echo "::error::the teacher did not begin"; FAIL=1; }
adb shell dumpsys alarm | grep -A3 "$PKG" | grep -c "noor.ALARM" | sed 's/^/alarms set: /'
open today 4; shot w2_today
fi
[ "$ONLY" = teacher ] && crashes

if [ -z "$ONLY" ] || [ "$ONLY" = english ] || [ "$ONLY" = alarms ]; then
echo "== the app in English, with a translation of the meanings =="
open language 4; shot z0_language; tap "English"; sleep 2; shot z1_language_en
tap "Saheeh International"; sleep 12; shot z2_translation
adb shell "ls -l /data/data/$PKG/files/meanings/20.txt" || { echo "::error::the translation did not come"; FAIL=1; }
for s in today hub mushaf prayer salah hifzplan teacher settings stories hisn umrah hajj reciters stats zakat ramadan qiyam routines privacy seerah; do open "$s" 4; shot "en_$s"; alive "en_$s"; done
adb shell input keyevent KEYCODE_BACK
open today 2; adb shell input swipe 540 1700 540 500 300; sleep 1; shot en_today_2
open mushaf 4; tap "Ayah by ayah"; sleep 2; shot en_ayat
adb shell am force-stop $PKG; open today 6; shot en_again
open language 4; tap "العربية"; sleep 2; shot z3_back
grep_pref() { adb shell cat /data/data/$PKG/shared_prefs/noor_language.xml | tr -d "\n"; }; grep_pref; echo
fi
[ "$ONLY" = english ] && crashes

if [ -z "$ONLY" ] || [ "$ONLY" = check ]; then
echo "== the app checks the phone =="
# Unplugged, as the check asks; the battery of the emulator gives a steady current.
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 80; adb shell settings put global animator_duration_scale 1
fresh; open phonecheck 4; shot i0_check; before() { adb shell cat /data/data/$PKG/shared_prefs/noor_settings.xml | grep -E 'last_(page|surah|ayah)' | sort | md5sum; }; B=$(before)
S=$(adb shell cat /data/data/$PKG/shared_prefs/noor_stats.xml | md5sum)
# The whole of it once; in the long run a few pages of each kind.
ASK=phonecheck:go; [ "$ONLY" = check ] || ASK=phonecheck:go,still,hub,MUSHAF,seerah
adb logcat -c; adb shell am start -W -n $PKG/com.example.MainActivity --es open_tab "$ASK" | grep Error
sleep 12; shot i1_strip; for i in $(seq 1 180); do adb logcat -d -s PhoneCheck:* | grep -q "The check ended" && break; adb shell pidof $PKG >/dev/null || break; [ $i = 25 ] && shot i2_strip; sleep 5; done
adb logcat -d -s PhoneCheck:* | cut -c1-420
adb logcat -d -s PhoneCheck:* | grep -q "The check ended: DONE" || { echo "::error::the check did not finish"; FAIL=1; }
sleep 3; shot i3_report; alive check
adb shell input swipe 540 1700 540 700 300; sleep 1; shot i4_report; adb shell input swipe 540 1700 540 700 300; sleep 1; shot i5_report
[ "$B" = "$(before)" ] || { echo "::error::the check moved the place in the mushaf"; FAIL=1; }
[ "$S" = "$(adb shell cat /data/data/$PKG/shared_prefs/noor_stats.xml | md5sum)" ] || { echo "::error::the check was counted as reading"; FAIL=1; }
tap "ابعت التقرير"; sleep 2; shot i6_share; adb shell input keyevent KEYCODE_BACK; sleep 1
echo "-- stopped by its button --"
adb logcat -c; adb shell am start -W -n $PKG/com.example.MainActivity --es open_tab "phonecheck:go" | grep Error; sleep 5; tap "وقّف الفحص"; sleep 3
adb logcat -d -s PhoneCheck:* | grep -q "The check ended: STOPPED" || { echo "::error::the button did not stop the check"; FAIL=1; }
echo "-- closed in the middle --"
adb shell am start -W -n $PKG/com.example.MainActivity --es open_tab "phonecheck:go" | grep Error; sleep 5; adb shell am force-stop $PKG; open phonecheck 5; shot i7_closed; on "البرنامج اتقفل في نص الفحص" || { echo "::error::a check that was cut is not told"; FAIL=1; }
adb shell dumpsys battery reset; adb shell settings put global animator_duration_scale 0
fi
[ "$ONLY" = check ] && crashes

if [ "$ONLY" != alarms ]; then # every screen, then straight to what rings by itself
echo "== qiyam prayer page =="
open qiyam 3; for i in 1 2; do adb shell input swipe 540 1700 540 500 300; sleep 1; done
tap "ابدأ الصلاة"; shot y1_qiyam_prayer; tap "الركعة التالية"; shot y2_qiyam_next; tap "كفاية كده"; sleep 1; shot y3_qiyam_done
adb shell cat /data/data/$PKG/shared_prefs/noor_qiyam.xml | tr -d "\n"; echo

echo "== Ramadan tabs =="
open ramadan 3; tap "الإمساكية"; shot v1_imsakiyah; tap "الصيام والقضاء"; shot v2_fasts

echo "== one search for everything =="
open search 3; tap "البقرة ٢٥٥"; shot s1_search_ayah; open today 2; open search 3; tap "المنشاوي"; shot s2_search_reciter
open today 2; open search 3; tap "الصبر"; sleep 2; shot s3_search_word; alive search

echo "== hisn al-muslim =="
open hisn 4; shot h1_hisn; open adhkar 4; shot h2_reader; adb shell input tap 540 700; sleep 2; adb shell input tap 540 900; sleep 2; shot h3_counted
adb shell cat /data/data/$PKG/shared_prefs/noor_settings.xml | grep -q 'hisn.h' && echo "adhkar are counted" || { echo "::error::the adhkar counter was not saved"; FAIL=1; }
alive hisn

echo "== the sky: another hour, the wallpaper, the screen saver =="
open sky 4; adb shell input swipe 540 1516 330 1516 500; sleep 1; shot n1_sky_later
WP=$PKG/com.example.sky.SkyWallpaper
adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $WP | grep -E 'Error|Starting'
sleep 6; shot n2_wallpaper_preview
for word in "Set wallpaper" "SET WALLPAPER" "Set on" "Apply" "Set"; do
  adb shell uiautomator dump /sdcard/w.xml >/dev/null 2>&1
  adb shell cat /sdcard/w.xml | grep -q "text=\"$word" && { tap "$word"; sleep 2; }
  adb shell dumpsys wallpaper | grep -q SkyWallpaper && break
done
sleep 2; shot n3_wallpaper_where
for word in "Home and lock" "Home screen and lock" "Home & lock" "Home screen"; do
  adb shell uiautomator dump /sdcard/w.xml >/dev/null 2>&1
  adb shell cat /sdcard/w.xml | grep -q "text=\"$word" && { tap "$word"; break; }
done
sleep 4; adb shell input keyevent KEYCODE_HOME; sleep 4; shot n4_home
adb shell dumpsys wallpaper | grep -m1 SkyWallpaper && echo "the sky is the wallpaper" || echo "::warning::the wallpaper could not be set by the script"
adb shell settings put secure screensaver_enabled 1; adb shell settings put secure screensaver_components $PKG/com.example.sky.SkyDream
adb shell settings put secure screensaver_default_component $PKG/com.example.sky.SkyDream
adb shell service call dreams 1 # IDreamManager.dream()
sleep 8; shot n5_dream; adb shell dumpsys dreams | grep -iE 'mCurrentDream|name=|isDreaming' | head -4
adb shell dumpsys activity services $PKG | grep -q SkyDream && echo "the screen saver runs" || echo "::warning::the screen saver did not start"
adb shell input keyevent KEYCODE_WAKEUP; sleep 1; adb shell input keyevent KEYCODE_MENU; adb shell wm dismiss-keyguard; sleep 1
adb shell dumpsys activity exit-info $PKG | grep -E "reason|description" | head -4
fresh; alive sky

story_page

echo "== hajj counter =="
open hajj 3; for k in 1 2 3; do adb shell input swipe 540 1700 540 1000 300; sleep 1; done; shot j0_hajj_steps
open today 2; open hajj 3; tap "ابدأ الحج"; shot j1_hajj; adb shell cat /data/data/$PKG/shared_prefs/noor_hajj.xml | tr -d "\n"; echo; alive hajj

echo "== umrah counter =="
open umrah 3; tap "ابدأ العمرة"; shot u1_ihram
for i in 1 2; do for k in 1 2 3 4 5; do adb shell input swipe 540 1700 540 400 200; done; sleep 1; tap "الخطوة التالية"; done
sleep 1; shot u2_tawaf
tap "٠"; tap "١"; shot u3_laps
# A lap must survive the app being closed.
adb shell cat /data/data/$PKG/shared_prefs/noor_umrah.xml | tr -d "\n" | grep -q 'name="tawaf" value="2"' && echo "2 laps kept" || { echo "::error::the laps were not saved"; FAIL=1; }
alive umrah

echo "== kids lesson: the sheikh recites, then waits for the child =="
open kids 3; tap "يلا نتعلم"; shot k1_lesson; tap "🎤"; sleep 22; shot k2_repeat
adb shell uiautomator dump /sdcard/w.xml >/dev/null 2>&1; adb shell cat /sdcard/w.xml | grep -q "دورك يا بطل" && echo "waiting for the child" || { echo "::error::the lesson did not wait for the child"; FAIL=1; }
adb shell input keyevent KEYCODE_BACK; sleep 1; alive kids

echo "== one of the new reciters =="
adb shell am start -W -a android.media.action.MEDIA_PLAY_FROM_SEARCH -n $PKG/com.example.MainActivity --es query "'سورة الملك بصوت أحمد نعينع'" | grep -E 'Error|Status'
sleep 15; open mushaf 3; shot r1_new_reciter
R=$(adb shell dumpsys media_session | grep -A25 "$PKG" | grep -m2 -E 'state=PlaybackState|description='); echo "$R"
echo "$R" | grep -q PLAYING && echo "$R" | grep -q "نعينع" || { echo "::error::the new reciter is not playing"; FAIL=1; }
adb shell input keyevent KEYCODE_MEDIA_STOP; sleep 1

ayat_video

echo "== cinema =="
# Leave the page first, so that its video is not cut off while it plays.
adb shell input keyevent KEYCODE_BACK; sleep 2; fresh; open cinema 15; shot v7_cinema; sleep 5; shot v8_cinema; alive cinema
adb shell input tap 540 1000; sleep 1; shot v9_cinema_controls
# Paused, the buttons stay on screen.
adb shell input keyevent KEYCODE_MEDIA_PAUSE; SC=0
for e in 🌙 🌅 🏜 🌧 ✨; do tap "$e"; SC=$((SC + 1)); shot "va_scene_$SC"; done
adb shell input keyevent KEYCODE_BACK; adb shell input keyevent KEYCODE_MEDIA_STOP; sleep 2

echo "== the assistant does what it is asked, without a key =="
fresh; open voice 4; shot w0_voice; tap "صحيني للقيام"; sleep 2; shot w1_ask; tap "نفّذ"; shot w2_done
adb shell cat /data/data/$PKG/shared_prefs/noor_daily.xml | tr -d "\n" | grep -q LAST_THIRD && echo "qiyam alarm is on" || { echo "::error::the assistant did not set the alarm"; FAIL=1; }
open voice 4; tap "كل يوم بعد الفجر"; sleep 2; shot w4_routine; tap "نفّذ"; sleep 1
adb shell cat /data/data/$PKG/shared_prefs/noor_routines.xml | tr -d "\n" | grep -q 'FAJR' && echo "the routine is saved" || { echo "::error::the assistant did not make the routine"; FAIL=1; }
open voice 4; tap "فاضلي إيه النهارده"; shot w3_brief; alive assistant_actions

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

fi

echo "== a routine starts by itself, with the app closed =="
adb shell am force-stop $PKG
read RH RM < <(adb shell "date -d @$(( $(adb shell date +%s | tr -d '\r') + 150 )) '+%H %M'" | tr -d '\r')
python3 - "$RH" "$RM" > /tmp/noor_routines.xml <<'PY'
import json, sys
from xml.sax.saxutils import escape
r = [{"id": "t1", "s": [36, 67], "p": "", "o": 0, "h": int(sys.argv[1]), "m": int(sys.argv[2]), "w": [], "r": "", "x": 10, "on": True}]
print("<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name=\"list\">" + escape(json.dumps(r)) + "</string></map>")
PY
adb push /tmp/noor_routines.xml /data/local/tmp/ >/dev/null
adb shell "cp /data/local/tmp/noor_routines.xml /data/data/$PKG/shared_prefs/ && chown $UID_:$UID_ /data/data/$PKG/shared_prefs/noor_routines.xml && restorecon /data/data/$PKG/shared_prefs/noor_routines.xml"
open routines 5; shot t1_routines; adb shell input keyevent KEYCODE_HOME; sleep 1; adb shell am kill $PKG
echo "now $(adb shell date '+%H:%M:%S' | tr -d '\r'), the routine is at $RH:$RM"
ON=; for i in $(seq 1 24); do sleep 10; adb shell dumpsys media_session | grep -A25 "$PKG" | grep -q 'PLAYING' && { ON=1; break; }; done
R=$(adb shell dumpsys media_session | grep -A25 "$PKG" | grep -m2 -E 'state=PlaybackState|description='); echo "$R"; adb shell date '+%H:%M:%S'
[ -n "$ON" ] && echo "$R" | grep -q "يس" && echo "the routine plays" || { echo "::error::the routine did not start"; FAIL=1; adb logcat -d | grep -iE 'RecitationStart|ForegroundService' | tail -10; }
# "would be muted" is only a notice about the stricter rule for apps that target API 37.
if adb shell dumpsys audio | grep AudioHardening | grep -v "would be" | grep -q "$PKG"; then echo "::error::Android silenced the routine"; FAIL=1; fi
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
if { adb logcat -d; adb shell dumpsys audio; } | grep -E 'AudioHardening' | grep -v "would be" | grep -q "$PKG"; then echo "::error::Android silenced the salawat reminder"; FAIL=1; fi

echo "== inside Ramadan (20 Feb 2027, before maghrib) =="
adb shell am force-stop $PKG; adb shell cmd alarm set-time 1803135600000; sleep 2; fresh
open today 5; shot x1_today_ramadan; open ramadan 3; shot x2_ramadan; adb shell input swipe 540 1700 540 500 300; sleep 1; shot x3_ramadan; alive ramadan_day

crashes
