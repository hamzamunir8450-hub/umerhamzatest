#!/usr/bin/env bash
# Fatima edition: password + photo in front of social apps. Uses the helpers of deep-tests.sh.
sed '/^# Warm-up: the first start/,$d' .github/scripts/deep-tests.sh | sed 's/^PKG=.*/PKG=com.umeros.app.fatimalock/' > /tmp/helpers.sh
set -- ""
source /tmp/helpers.sh
adb logcat -c
GATE=FatimaGateActivity
photos() { adb shell "ls -l /data/data/$PKG/files/fatima_photos 2>/dev/null" | tr -d '\r' | grep jpg; }
is_top() { sleep "${2:-5}"; local t; t=$(top); echo "$t" | grep -q "$1" && echo OK || echo "TOP:$(echo "$t" | sed 's/.* u0 //;s/,/ /g')"; }
typepw() { adb shell input text "$1"; sleep 1; adb shell input keyevent 66; }
tap() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; local b; b=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -i "text=\"$1" | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]*' | tr '\n' ' '); set -- $b; [ $# = 4 ] && adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 2; }
SERVICE_DEAD=0
export LOCK=1
reset "$INSTA=100" "$FB=100" "$TT=0"
adb shell pm grant $PKG android.permission.CAMERA
adb shell am start -n $PKG/com.selfblock.whatsappblocker.MainActivity >/dev/null 2>&1
check F22 "app asks for Hamza's face when none is saved" "$(is_top FatimaPhotosActivity 6)"; adb shell input keyevent 4
check F26 "Back from that page shows the main screen" "$(is_top MainActivity 4)"; shot F26-main
check F1 "Instagram: password screen comes" "$(open $INSTA; is_top $GATE 7)"; shot F1-gate
adb shell input keyevent 223; sleep 3; adb shell input keyevent 224; sleep 1; adb shell wm dismiss-keyguard; check F1b "screen off and on: still locked" "$(is_top $GATE 4)"
N=$(photos | awk '$5>2000' | wc -l); check F2 "photo saved when opened" "$([ "$N" -ge 1 ] && echo OK || echo "NONE:$(photos | tr '\n' ' ' | tr , ' ')")"
tap "Wait"; tap "Password"; shot F2-focus; typepw wrongpass1; check F3 "wrong password: stays locked" "$(is_top $GATE 6)"; shot F3-wrong
check F4 "photo saved on wrong password" "$(photos | grep _wrong_ | awk '$5>2000' | grep -q . && echo OK || echo NONE)"
adb shell input keyevent 4; sleep 3
check F5 "Back does not open Instagram" "$(top | grep -q "$INSTA/" && echo OPENED || echo OK)"
check F6 "asks again next time" "$(open $INSTA; is_top $GATE 7)"
adb shell input keyevent 4; sleep 3
# v2.68: a made-up saved face (1 print of 128 numbers). The emulator camera shows no face, so this runs the real
# OpenCV library and both models, and must end in "no clear face = password".
python3 -c "import struct,sys; sys.stdout.buffer.write(struct.pack('>ii128f',1,128,*[0.1]*128))" > /tmp/face.bin
D=/data/data/$PKG/files; adb push /tmp/face.bin /data/local/tmp/face.bin >/dev/null
adb shell "cp /data/local/tmp/face.bin $D/hamza_face.bin; chown \$(stat -c %u:%g $D) $D/hamza_face.bin; chmod 600 $D/hamza_face.bin; restorecon $D/hamza_face.bin"
B=$(photos | wc -l); open $INSTA; sleep 14; tap "Wait"
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -o 'text="[^"]*"' | tr '\n' ' '; echo; shot F23-face
check F23 "face check, no face seen: password needed" "$(adb shell cat /sdcard/u.xml | grep -q 'No clear face' && is_top $GATE 1 || echo NOTEXT)"
check F24 "photo kept after the face check" "$([ "$(photos | wc -l)" -gt "$B" ] && echo OK || echo NONE)"
E=$(adb shell "grep -rhaiE 'OpenCV did not load|camera: ' $D /data/data/$PKG/shared_prefs 2>/dev/null" | tr -d '\r' | head -3 | tr '\n,' '  ')
check F25 "face library and models work (no camera/face errors)" "$([ -z "$E" ] && echo OK || echo "ERR:$E")"
typepw 1234abcd; T0=$(date +%s); check F7 "right password opens Instagram" "$(is_top "$INSTA/" 7)"; shot F7-open
check F8 "Facebook also open in the 12 minutes" "$(open $FB; is_top "$FB/" 8)"
check F9 "app set to 0 is still blocked" "$(open $TT; is_top "$TT/" 6 | grep -q OK && echo OPENED || echo OK)"
check F10 "foodpanda: no password" "$(open $FOOD; is_top "$FOOD/" 7)"
check F11 "WhatsApp: no password" "$(open $WA; is_top "$WA/" 7)"
open $INSTA; check F12 "Instagram still open" "$(is_top "$INSTA/" 5)"
if [ "${LONG:-no}" = yes ]; then
while ! top | grep -q $GATE; do [ $(( $(date +%s) - T0 )) -gt 840 ] && break; sleep 3; done
record F13 "asks again after 12 minutes (while in the app)" 720 $(( $(date +%s) - T0 )) 25; shot F13-again
fi
adb shell input keyevent 4; sleep 2
adb shell input keyevent 3; sleep 3
for t in 1 2; do
  adb shell am start -W -n $PKG/com.selfblock.whatsappblocker.MainActivity; sleep 5
  top; tap "Wait"
done
check F20 "main screen opens" "$(is_top MainActivity 1)"
shot F14-main
tap "Photos and setup"
check F21 "its button opens the photos page" "$(is_top FatimaPhotosActivity 2)"
adb logcat -d | grep -E "AndroidRuntime|FATAL" | tail -30
adb shell am start -n $PKG/com.selfblock.whatsappblocker.FatimaPhotosActivity >/dev/null 2>&1; sleep 3
tap "Wait"; tap "See the photos"; adb shell input text wrongpass1; tap "Confirm"; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
check F18 "photos: wrong password refused" "$(adb shell cat /sdcard/u.xml | grep -q 'are kept' && echo SHOWN || echo OK)"
adb shell input text 1234abcd; tap "Confirm"; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
check F19 "photos: Fatima's password shows them" "$(adb shell cat /sdcard/u.xml | grep -q 'are kept' && echo OK || echo "$(adb shell cat /sdcard/u.xml | grep -o 'text="[^"]*"' | head -8 | tr '\n,' '  ')")"
adb shell input keyevent 3; sleep 2
adb shell pm revoke $PKG android.permission.CAMERA; sleep 8
start_umer; open $INSTA; check F14 "camera permission off: still locked" "$(is_top $GATE 7)"; shot F15-nocamera
check F15 "uninstall refused" "$(adb uninstall $PKG 2>&1 | grep -qi success && echo REMOVED || echo OK)"
crashcheck F16
[ -s "$OUT/crash-F16.txt" ] || check F16 "no crash" OK
photos
F=$(photos | awk '$5>2000{print $NF}' | head -1); [ -n "$F" ] && adb exec-out cat "/data/data/$PKG/files/fatima_photos/$F" > "$OUT/shots/photo.jpg"
[ $FAILED = 1 ] && touch "$OUT/FAILED"
cat "$OUT/results.csv"
exit 0
