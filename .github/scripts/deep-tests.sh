#!/usr/bin/env bash
# Deep time-limit tests for Umer OS on one emulator.  Usage: deep-tests.sh "T1 T5 T8 ..."
# Writes test-output/results.csv: test,what,expected_s,actual_s,diff_s,result
set -u
TESTS=" $1 "
OUT=test-output; mkdir -p "$OUT/shots"
PKG=com.umeros.app
SVC=$PKG/com.selfblock.whatsappblocker.WhatsAppTabBlockerService
FOOD=com.global.foodpanda.android
SHOP=com.amazon.mShop.android.shopping
INSTA=com.instagram.android
NEW=com.example.newapp
WA=com.whatsapp
BANK=com.ubldigital
RIDE=com.careem.acma
YT=com.google.android.youtube
FB=com.facebook.katana
TT=com.zhiliaoapp.musically
SC=com.snapchat.android
GPT=com.openai.chatgpt
echo "test,what,expected_s,actual_s,diff_s,result" > "$OUT/results.csv"
FAILED=0
log() { echo "[$(date +%H:%M:%S)] $*"; }
ADB_BIN=$(command -v adb)
adb() { local t=30; [ "$1" = install ] && t=120; [ "$1" = wait-for-device ] && t=120; timeout $t "$ADB_BIN" "$@"; local r=$?; [ $r = 124 ] && echo "  (adb timed out: $*)" >&2; return $r; }

adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
ls -la "$APK"; adb install -r "$APK" || { echo "INSTALL FAILED ($APK)"; touch "$OUT/FAILED"; exit 0; }
for a in dummy-apks/*.apk; do case "$a" in *escape*) continue;; esac; adb install -r "$a" >/dev/null 2>&1 || echo "kept the phone's own $(basename "$a" .apk)"; done
# YouTube on Android 13+ asks for notification permission on first open; answer it up front.
adb shell pm grant com.google.android.youtube android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
# Like a real customer: Umer OS is the phone's home screen (no "Select a Home app" pop-up).
adb shell cmd package set-home-activity $PKG/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1
adb shell svc wifi disable; adb shell svc data disable          # nothing fake reaches the real sign-up sheet
adb shell svc power stayon true
adb shell settings put system screen_off_timeout 2147483647
adb shell settings put global auto_time 0

top() { adb shell dumpsys activity activities | grep -E -m1 "topResumedActivity|mResumedActivity" | tr -d '\r'; }
shot() { adb exec-out screencap -p > "$OUT/shots/$1.png" 2>/dev/null; }
open() {   # fake test app, or a real one (like YouTube) through its launcher icon
  if adb shell am start -W -n "$1/dummy.Main" 2>&1 | grep -q "Error"; then
    adb shell monkey -p "$1" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 3
  fi
}
calm() { adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1; }


# Sets the phone clock to today HH:MM (phone's own time zone).
set_clock() {
  local now off t
  now=$(adb shell date +%s | tr -d '\r'); off=$(adb shell date +%z | tr -d '\r')
  t=$(python3 -c "
import datetime,sys
now,off,h,m=int(sys.argv[1]),sys.argv[2],int(sys.argv[3]),int(sys.argv[4])
tz=datetime.timezone(datetime.timedelta(hours=int(off[:3]),minutes=int(off[0]+off[3:])))
d=datetime.datetime.fromtimestamp(now,tz).replace(hour=h,minute=m,second=0,microsecond=0)
print(int(d.timestamp()))" "$now" "$off" "$1" "$2")
  adb shell "date -s @$t" >/dev/null 2>&1
  # Older Android (10) does not take "@seconds": use MMDDhhmmYYYY.ss in the phone's own time.
  if [ "$(adb shell date +%H:%M | tr -d '\r')" != "$(printf '%02d:%02d' "$1" "$2")" ]; then
    local f; f=$(python3 -c "
import datetime,sys
off=sys.argv[2]; tz=datetime.timezone(datetime.timedelta(hours=int(off[:3]),minutes=int(off[0]+off[3:])))
print(datetime.datetime.fromtimestamp(int(sys.argv[1]),tz).strftime('%m%d%H%M%Y.%S'))" "$t" "$off")
    adb shell date "$f" >/dev/null 2>&1
  fi
  adb shell am broadcast -a android.intent.action.TIME_SET >/dev/null 2>&1
  log "  phone clock set to $(adb shell date +%H:%M | tr -d '\r')"
}

# Moves the phone clock by $1 seconds (works on old and new Android).
shift_clock() {
  local now t off f; now=$(adb shell date +%s | tr -d '\r'); t=$((now + $1)); off=$(adb shell date +%z | tr -d '\r')
  adb shell "date -s @$t" >/dev/null 2>&1
  if [ $(( $(adb shell date +%s | tr -d '\r') - t )) -gt 60 ] || [ $(( t - $(adb shell date +%s | tr -d '\r') )) -gt 60 ]; then
    f=$(python3 -c "
import datetime,sys
off=sys.argv[2]; tz=datetime.timezone(datetime.timedelta(hours=int(off[:3]),minutes=int(off[0]+off[3:])))
print(datetime.datetime.fromtimestamp(int(sys.argv[1]),tz).strftime('%m%d%H%M%Y.%S'))" "$t" "$off")
    adb shell date "$f" >/dev/null 2>&1
  fi
  adb shell am broadcast -a android.intent.action.TIME_SET >/dev/null 2>&1
}
mins_now() { adb shell date +%H:%M | tr -d '\r' | awk -F: '{print $1*60+$2}'; }
secs_to() { # seconds from now until today's minute $1
  local n; n=$(adb shell date +%H:%M:%S | tr -d '\r' | awk -F: '{print $1*3600+$2*60+$3}'); echo $(( $1*60 - n )); }

prefs_xml() { # name then lines
  local f=/tmp/$1.xml; shift
  { echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>"; echo "<map>"; for l in "$@"; do echo "    $l"; done; echo "</map>"; } > "$f"
  adb push "$f" /data/local/tmp/ >/dev/null
}

# Fresh Umer OS with the given per-app minutes, e.g.  reset "$FOOD=3" "$SHOP=10"
reset() {
  adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1   # emulator "isn't responding" pop-ups hide the screen we check
  adb shell settings put secure enabled_accessibility_services "''" >/dev/null
  # Daytime unless a test asks for a time (night rest blocks social apps 12-6 AM, and the
  # test computers run on UTC, which can be night). Set the clock BEFORE clearing the app:
  # Umer OS's tamper-proof clock ignores a clock change made while it is running.
  if [ -n "${CLOCK:-}" ]; then set_clock $CLOCK; else set_clock 12 00; fi
  adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null
  adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
  local lines=()
  for kv in "$@"; do lines+=("<int name=\"min_${kv%%=*}\" value=\"${kv##*=}\" />"); done
  prefs_xml welcome '<boolean name="done" value="true" />'
  prefs_xml signup '<string name="email">ci-test@umeros.invalid</string>' '<string name="method">email</string>'
  prefs_xml custom_mode "${lines[@]}"
  local files="/data/local/tmp/welcome.xml /data/local/tmp/signup.xml /data/local/tmp/custom_mode.xml"
  if [ -n "${PMODE:-}" ]; then prefs_xml phone_mode "<string name=\"mode\">$PMODE</string>" '<int name="browse_min" value="30" />'; files="$files /data/local/tmp/phone_mode.xml"; fi
  local x; for x in ${EXTRA:-}; do files="$files /data/local/tmp/$x.xml"; done   # extra prefs made with prefs_xml first
  if [ -n "${SCHED:-}" ]; then prefs_xml schedules "<string name=\"list\">$SCHED</string>"; files="$files /data/local/tmp/schedules.xml"; fi
  if [ "${LOCK:-0}" = 1 ]; then   # test password 1234abcd, Hard mode on
    local salt hash
    salt=$(python3 -c "import os;print(os.urandom(16).hex())")
    hash=$(python3 -c "import hashlib,sys;print(hashlib.pbkdf2_hmac('sha256',b'1234abcd',bytes.fromhex(sys.argv[1]),120000,32).hex())" "$salt")
    prefs_xml admin_prefs "<string name=\"password_salt\">$salt</string>" "<string name=\"password_hash\">$hash</string>" \
      '<boolean name="hard_mode_on" value="true" />' "<long name=\"hard_mode_since\" value=\"$(( $(date +%s) * 1000 ))\" />"
    files="$files /data/local/tmp/admin_prefs.xml"
  fi
  local U; U=$(adb shell "stat -c %u /data/data/$PKG" | tr -d '\r')
  adb shell "mkdir -p /data/data/$PKG/shared_prefs && cp $files /data/data/$PKG/shared_prefs/ && chown -R $U:$U /data/data/$PKG/shared_prefs && chmod 660 /data/data/$PKG/shared_prefs/*.xml && restorecon -R /data/data/$PKG/shared_prefs" 2>/dev/null
  if [ "${LOCK:-0}" = 1 ]; then
    adb shell pm grant $PKG android.permission.WRITE_SECURE_SETTINGS   # = "make my lock unbreakable" done
    log "  device admin: $(adb shell dpm set-active-admin $PKG/com.selfblock.whatsappblocker.AppAdminReceiver 2>&1 | tr -d '\r' | head -2)"
  fi
  start_umer
}

# Opens Umer OS and makes sure its blocker service is running (also after a force stop).
start_umer() {
  adb shell am start -W -n $PKG/com.selfblock.whatsappblocker.MainActivity >/dev/null   # starts the 7-day trial
  sleep 6
  local try
  for try in 1 2 3 4; do
    adb shell settings put secure enabled_accessibility_services $SVC
    adb shell settings put secure accessibility_enabled 1
    sleep 6
    adb shell am start -W -n com.android.settings/.Settings >/dev/null 2>&1; sleep 3   # neutral screen (always free)
    if adb shell dumpsys activity services $PKG/com.selfblock.whatsappblocker.WhatsAppTabBlockerService | grep -q ServiceRecord; then
      if [ "${LOCK:-0}" = 1 ]; then sleep 25; fi   # Umer OS waits 20 s after start before guarding Settings
      return; fi
    log "  Umer OS service not reacting yet (try $try), switching it off and on"
    adb shell settings put secure enabled_accessibility_services "''"; sleep 20
  done
  adb shell settings put secure enabled_accessibility_services $SVC
  log "  WARNING: Umer OS service never reacted"
  SERVICE_DEAD=1
}

# Opens app $1 and waits until Umer OS closes it (max $2 s). Prints seconds it stayed open, or NOT_CLOSED.
time_until_closed() {
  local pkg=$1 max=$2 t0 now gone=0
  open "$pkg"; t0=$(date +%s)
  while :; do
    sleep 1; now=$(date +%s)
    local tp; tp=$(top)
    if [ -z "$tp" ]; then continue; fi          # no answer from the phone: don't count it as closed
    if echo "$tp" | grep -q "$pkg/"; then gone=0; else gone=$((gone+1)); fi
    if [ $gone -ge 2 ]; then
      [ $((now - t0)) -le 8 ] && { echo "  [early close of $pkg] top=$(top)"; adb logcat -d | grep -E "WATabBlocker|ActivityTaskManager: START|$pkg" | tail -25; } >&2
      echo $((now - t0 - 2)); return; fi
    if [ $((now - t0)) -ge "$max" ]; then adb logcat -d -s WATabBlocker | tail -15 >&2; echo NOT_CLOSED; return; fi
    if [ $(( (now - t0) % 30 )) -eq 0 ]; then calm
      echo "  [diag $((now-t0))s] top=$(top | sed 's/.* u0 //') usage=$(adb shell cat /data/data/$PKG/shared_prefs/app_usage.xml 2>/dev/null | grep -o "name=\"$pkg\" value=\"[0-9]*\"" | tr -d '\r')" >&2
    fi
  done
}

# Keeps app $1 on screen for $2 s; prints OK if it stayed open the whole time, else the second it closed.
stays_open() {
  local pkg=$1 secs=$2 t0 now
  open "$pkg"; t0=$(date +%s)
  while :; do
    sleep 2; now=$(date +%s)
    if ! top | grep -q "$pkg/"; then sleep 1; top | grep -q "$pkg/" || { echo "CLOSED_AT_$((now - t0))"; return; }; fi
    [ $((now - t0)) -ge "$secs" ] && { echo OK; return; }
  done
}

record() { # test what expected actual tolerance
  local t=$1 w=$2 e=$3 a=$4 tol=$5 d r
  if [[ "$a" =~ ^-?[0-9]+$ ]]; then d=$((a - e)); [ ${d#-} -le "$tol" ] && r=PASS || r=FAIL; else d=; r=FAIL; fi
  [ "$r" = FAIL ] && { FAILED=1; echo "  --- Umer OS log for failed check ($w) ---"; adb logcat -d -s WATabBlocker | tail -25; }
  echo "$t,$w,$e,$a,$d,$r" >> "$OUT/results.csv"
  log "$t | $w | expected ${e}s | actual ${a}s | $r"
}
check() { # test what OK-or-other
  local r=PASS; [ "$3" = OK ] || { r=FAIL; FAILED=1; }
  echo "$1,$2,,$3,,$r" >> "$OUT/results.csv"; log "$1 | $2 | $3 | $r"
}
blocked_now() { local s; s=$(time_until_closed "$1" 20); [ "$s" != NOT_CLOSED ] && [ "$s" -le 10 ] && echo OK || echo "OPENED($s)"; }
crashcheck() { if timeout 15 "$ADB_BIN" logcat -d | grep -A3 "FATAL EXCEPTION" | grep -q "$PKG"; then timeout 15 "$ADB_BIN" logcat -d | grep -A40 "FATAL EXCEPTION" > "$OUT/crash-$1.txt"; check "$1" "Umer OS did not crash" CRASHED; fi; adb logcat -c; }
want() { [[ "$TESTS" == *" $1 "* ]]; }
adb logcat -c
# Warm-up: the first start after install is sometimes slow on the emulator.
SERVICE_DEAD=0; reset; open $NEW; sleep 5
if [ $SERVICE_DEAD = 1 ]; then SERVICE_DEAD=0; reset; fi
adb logcat -c

if want T1; then log "T1 foodpanda 3 min exact cutoff"
  reset "$FOOD=3"; record T1 "foodpanda 3 min: closes on time" 180 "$(time_until_closed $FOOD 300)" 10; shot T1-closed
  check T1 "foodpanda blocked when opened again" "$(blocked_now $FOOD)"; crashcheck T1
  if want T11; then log "T11 clock moved to tomorrow"
    shift_clock 86400; sleep 3
    check T11 "fake tomorrow: foodpanda still blocked" "$(blocked_now $FOOD)"; shot T11
    shift_clock -86400; crashcheck T11
  fi
fi
if want T2; then for m in 1 5 10; do log "T2 foodpanda $m min"
  reset "$FOOD=$m"; record T2 "foodpanda $m min" $((m*60)) "$(time_until_closed $FOOD $((m*60+120)))" 10; crashcheck T2; done; fi
if want T3; then log "T3 different minutes per app"
  reset "$FOOD=5" "$SHOP=10" "$INSTA=15"
  record T3 "foodpanda 5 min (with others set)" 300 "$(time_until_closed $FOOD 420)" 10
  record T3 "Amazon 10 min" 600 "$(time_until_closed $SHOP 720)" 10
  record T3 "Instagram 15 min" 900 "$(time_until_closed $INSTA 1020)" 10
  check T3 "all 3 blocked afterwards" "$( [ "$(blocked_now $FOOD)$(blocked_now $SHOP)$(blocked_now $INSTA)" = OKOKOK ] && echo OK || echo SOME_OPENED)"; crashcheck T3; fi
if want T4; then log "T4 new app, no time set = 10 min"
  reset; record T4 "app with no time set (default 10 min)" 600 "$(time_until_closed $NEW 720)" 10; crashcheck T4; fi
if want T5; then log "T5 app set to 0"
  reset "$FOOD=0"; check T5 "foodpanda set to 0: blocked at once" "$(blocked_now $FOOD)"; shot T5; crashcheck T5; fi
if want T6; then log "T6 split use"
  reset "$FOOD=4"; stays_open $FOOD 120 >/dev/null
  adb shell am start -W -n com.android.settings/.Settings >/dev/null 2>&1; sleep 60
  record T6 "used 2 min, left, came back: 2 min left" 120 "$(time_until_closed $FOOD 300)" 10; crashcheck T6; fi
if want T7; then log "T7 screen off does not count"
  reset "$FOOD=4"; open $FOOD; sleep 60
  adb shell input keyevent 26; sleep 120; adb shell input keyevent 224; sleep 1; adb shell wm dismiss-keyguard; sleep 2
  r=$(time_until_closed $FOOD 300)
  record T7 "1 min used + 2 min screen off: 3 min left" 180 "$r" 15; crashcheck T7; fi
if want T10; then log "T10 free apps don't use time"
  reset "$FOOD=2"
  check T10 "WhatsApp open 10 min (never closed)" "$(stays_open $WA 600)"
  record T10 "foodpanda still has its full 2 min" 120 "$(time_until_closed $FOOD 240)" 10; crashcheck T10; fi
if want T8; then log "T8 full 1.5 hour daily total"
  reset "$FOOD=40" "$SHOP=40" "$INSTA=40" "$NEW=40"
  record T8 "foodpanda 40 min" 2400 "$(time_until_closed $FOOD 2520)" 10
  record T8 "Amazon 40 min (80 min total)" 2400 "$(time_until_closed $SHOP 2520)" 10
  record T8 "Instagram stops when 1.5 h total is reached (10 min)" 600 "$(time_until_closed $INSTA 1500)" 20
  check T8 "4th app blocked after 1.5 h total" "$(blocked_now $NEW)"; shot T8; crashcheck T8
  if want T9; then log "T9 free apps after 1.5 h used"
    check T9 "WhatsApp works after 1.5 h used" "$(stays_open $WA 60)"
    check T9 "Bank app works after 1.5 h used" "$(stays_open $BANK 60)"
    check T9 "Careem (rides/maps) works after 1.5 h used" "$(stays_open $RIDE 60)"
    adb shell am start -W -a android.intent.action.DIAL >/dev/null 2>&1; sleep 20
    check T9 "Phone dialer works after 1.5 h used" "$(top | grep -qi dialer && echo OK || echo "NOT_ON_SCREEN")"; shot T9; crashcheck T9
  fi
fi
if want T12; then log "T12 social, video and AI apps, each with its own minutes"
  reset "$YT=2" "$FB=3" "$TT=1" "$SC=2" "$GPT=1"
  record T12 "YouTube 2 min" 120 "$(time_until_closed $YT 240)" 10
  record T12 "Facebook 3 min" 180 "$(time_until_closed $FB 300)" 10
  record T12 "TikTok 1 min" 60 "$(time_until_closed $TT 180)" 10
  record T12 "Snapchat 2 min" 120 "$(time_until_closed $SC 240)" 10
  record T12 "ChatGPT 1 min" 60 "$(time_until_closed $GPT 180)" 10
  check T12 "all 5 blocked when opened again" "$( [ "$(blocked_now $YT)$(blocked_now $FB)$(blocked_now $TT)$(blocked_now $SC)$(blocked_now $GPT)" = OKOKOKOKOK ] && echo OK || echo SOME_OPENED)"
  shot T12; crashcheck T12
fi

# ---------- Lock and escape tests (password 1234abcd, Hard mode, uninstall protection, self-repair) ----------
umer_on_top() {   # OK if Umer OS covered the screen (password box / block page) or sent the user away from $1
  local i f
  for i in 1 2 3 4 5 6 7 8; do
    sleep 1
    f=$(adb shell dumpsys window | grep -E -m1 "mCurrentFocus" | tr -d '\r')
    if echo "$f" | grep -q "com.umeros.app"; then echo OK; return; fi
    # The password box window is named UmerOSPasswordGate. (No UI Automator here: it restarts
    # every accessibility service, Umer OS included, which removed the password box.)
    if adb shell dumpsys window windows | grep -q "UmerOSPasswordGate"; then echo OK; return; fi
    if adb shell dumpsys window windows | tr -d '\r' | awk '/Window\{/{w=$0} /isOnScreen=true|isVisible=true/{print w}' | grep -q "com.umeros.app"; then echo OK; return; fi
    local tp; tp=$(top); [ -z "$tp" ] && continue
    if ! echo "$tp" | grep -q "$1"; then echo OK; return; fi
  done
  echo "OPEN: $(echo "$f" | sed 's/.*u0 //')"
}
guard_check() { # test what screenshot-name  am-start-args...
  local t=$1 w=$2 n=$3; shift 3
  adb shell am start "$@" >/dev/null 2>&1
  local r; r=$(umer_on_top com.android.settings); shot "$n"
  check "$t" "$w" "$r"
  adb shell am start -W -n com.umeros.app/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1; sleep 2
}
service_on() { adb shell dumpsys activity services $PKG/com.selfblock.whatsappblocker.WhatsAppTabBlockerService | grep -q ServiceRecord && echo yes || echo no; }


if want N; then log "N night rest (no social, video or AI apps 12-6 AM)"
  CLOCK="23 57" reset "$FB=30" "$FOOD=30"
  check N1 "11:5x PM: Facebook opens before midnight" "$(stays_open $FB 15)"
  adb shell am start -W -n com.android.settings/.Settings >/dev/null 2>&1
  e=$(secs_to 1440); record N2 "Facebook open at midnight: closes when night rest starts" "$e" "$(time_until_closed $FB $((e+120)))" 20
  check N3 "after midnight: Facebook blocked" "$(blocked_now $FB)"
  check N4 "after midnight: WhatsApp still works" "$(stays_open $WA 20)"
  check N5 "after midnight: food app (not social) still works" "$(stays_open $FOOD 20)"
  shot N-night
  CLOCK="5 58" reset "$FB=30"
  check N6 "5:58 AM: Facebook still blocked" "$(blocked_now $FB)"
  w=$(secs_to 360); [ "$w" -gt 0 ] && sleep $((w+20))
  check N7 "after 6 AM: Facebook opens again" "$(stays_open $FB 20)"
  crashcheck N
fi
if want SC; then log "SC my schedules (e.g. Gym time blocks social + food)"
  st=$(( 12*60 + 3 )); en=$(( st + 4 ))   # reset sets the phone clock to 12:00
  SCHED="[{&quot;id&quot;:&quot;t1&quot;,&quot;name&quot;:&quot;Gym&quot;,&quot;days&quot;:127,&quot;start&quot;:$st,&quot;end&quot;:$en,&quot;groups&quot;:[&quot;FUN&quot;,&quot;FOOD&quot;]}]" reset "$FB=30" "$FOOD=30"
  e=$(secs_to $st); record SC1 "Facebook open when Gym schedule starts: closes on time" "$e" "$(time_until_closed $FB $((e+120)))" 20
  check SC2 "during Gym: Facebook blocked" "$(blocked_now $FB)"
  check SC3 "during Gym: food app blocked" "$(blocked_now $FOOD)"
  check SC4 "during Gym: WhatsApp still works" "$(stays_open $WA 20)"
  shot SC-during
  w=$(secs_to $en); [ "$w" -gt 0 ] && sleep $((w+20))
  check SC5 "after Gym ends: Facebook opens again" "$(stays_open $FB 20)"
  crashcheck SC
fi

if want B; then log "B Umer OS browser: blocked sites and safe search"
  PMODE=RULES reset
  ub() { adb shell am force-stop com.google.android.apps.nexuslauncher >/dev/null 2>&1   # its emulator "isn't responding" pop-up covers the page
         adb shell am start -W -a android.intent.action.VIEW -d "$1" -n $PKG/com.selfblock.whatsappblocker.SafeBrowserActivity >/dev/null 2>&1; sleep 1; shot "B-early-$(echo "$1" | tr -c 'a-z0-9' '_' | cut -c9-30)"; sleep 4
         adb shell cmd statusbar collapse >/dev/null 2>&1; sleep 1   # a pop-up notification can take the place of the page in the dump
         adb shell uiautomator dump /sdcard/b.xml >/dev/null 2>&1
         if adb shell cat /sdcard/b.xml | grep -q "isn't responding"; then adb shell input keyevent 4; sleep 2; adb shell uiautomator dump /sdcard/b.xml >/dev/null 2>&1; fi
         adb shell cat /sdcard/b.xml | tr -d '\r'; }
  for site in https://www.instagram.com/ https://www.youtube.com/ https://www.tiktok.com/ https://www.pornhub.com/ https://m.facebook.com/; do
    x=$(ub "$site"); n=$(echo "$site" | sed 's#https://##; s#/##g'); shot "B-$n"
    check B "Umer OS browser blocks $n" "$(echo "$x" | grep -q "This site is blocked" && echo OK || echo NOT_BLOCKED)"
  done
  x=$(ub "https://en.wikipedia.org/wiki/Focus"); shot B-wikipedia
  check B "Umer OS browser allows wikipedia.org" "$(echo "$x" | grep -q "This site is blocked" && echo WRONGLY_BLOCKED || echo OK)"
  x=$(ub "https://www.google.com/search?q=test"); shot B-google
  check B "Google search forced to SafeSearch" "$(echo "$x" | grep -q "safe=active" && echo OK || echo NO_SAFESEARCH)"
  crashcheck B
fi

if want K; then log "K Android kills Umer OS (low memory): protection comes back"
  reset "$FOOD=0"
  P=$(adb shell pidof $PKG | tr -d '\r'); adb shell kill -9 $P; T0=$(date +%s); back=NO
  for i in $(seq 1 12); do sleep 5; [ "$(blocked_now $FOOD)" = OK ] && { back=OK; break; }; done
  check K1 "Umer OS killed by Android: blocking back (took $(( $(date +%s) - T0 )) s)" "$back"
  crashcheck K
fi
if want R; then log "R phone restart: lock and used minutes survive"
  LOCK=1 reset "$FOOD=3"
  stays_open $FOOD 60 >/dev/null
  adb shell am start -W -n com.android.settings/.Settings >/dev/null 2>&1; sleep 20   # let Umer OS save the minute
  echo "  [before restart] $(adb shell cat /data/data/$PKG/shared_prefs/app_usage.xml | tr -d '\r\n' | cut -c1-300)"
  echo "  [before restart] $(adb shell cat /data/data/$PKG/shared_prefs/trusted_clock.xml | tr -d '\r\n' | cut -c1-300) tz=$(adb shell getprop persist.sys.timezone)"
  adb reboot; sleep 20; adb wait-for-device
  for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done
  adb root >/dev/null 2>&1; sleep 5; adb wait-for-device
  adb shell input keyevent 82; adb shell wm dismiss-keyguard; sleep 30
  echo "  [after restart] $(adb shell cat /data/data/$PKG/shared_prefs/app_usage.xml | tr -d '\r\n' | cut -c1-300)"
  echo "  [after restart] $(adb shell cat /data/data/$PKG/shared_prefs/trusted_clock.xml | tr -d '\r\n' | cut -c1-300) tz=$(adb shell getprop persist.sys.timezone) date=$(adb shell date)"
  check R1 "after restart: Umer OS protection is on by itself" "$( [ "$(service_on)" = yes ] && echo OK || echo SERVICE_OFF)"
  record R2 "after restart: foodpanda has 2 of its 3 min left" 120 "$(time_until_closed $FOOD 300)" 20
  check R3 "after restart: foodpanda blocked when used up" "$(blocked_now $FOOD)"
  adb logcat -c
  r=$(adb shell am start -a android.settings.USER_SETTINGS >/dev/null 2>&1; umer_on_top com.android.settings); shot R4-users
  echo "  --- notes R4 ---"; adb logcat -d | grep -iE "WATabBlocker|AccessibilityManagerService|A11yManager|AccessibilityServiceConnection|unbind|ActivityManager: .*umeros" | cut -c19-260 | tail -40
  check R4 "after restart: lock still guards the Users page" "$r"
  crashcheck R
fi
if want L; then log "L lock and escape tests"
  LOCK=1 reset "$FOOD=0"
  log "  diag: adb_enabled=$(adb shell settings get global adb_enabled | tr -d '\r') logcat_lines=$(timeout 10 "$ADB_BIN" logcat -d 2>/dev/null | wc -l) service=$(adb shell dumpsys activity services $PKG/com.selfblock.whatsappblocker.WhatsAppTabBlockerService | grep -c ServiceRecord) admin=$(adb shell dumpsys device_policy | grep -c umeros)"
  check L0 "lock is set up (service on)" "$( [ "$(service_on)" = yes ] && echo OK || echo SERVICE_OFF)"
  # Turn Accessibility off behind its back (what a computer or a trick app could do): self-repair must turn it back on.
  log "  step: adb shell settings put secure "; adb shell settings put secure enabled_accessibility_services "''"; T0=$(date +%s); back=NO
  for i in $(seq 1 45); do sleep 2; [ "$(service_on)" = yes ] && { back=OK; break; }; done
  check L5 "Accessibility switched off: Umer OS turns it back on (took $(( $(date +%s) - T0 )) s)" "$back"
  sleep 10
  check L6 "after that, foodpanda (0 min) is still blocked" "$(blocked_now $FOOD)"
  adb shell am start -a android.settings.ACCESSIBILITY_SETTINGS >/dev/null 2>&1; sleep 4
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; sleep 6   # let Umer OS reconnect after UI Automator
  B=$(adb shell cat /sdcard/u.xml | tr -d '\r' | grep -o 'text="Umer OS"[^>]*bounds="[^"]*"' | grep -o 'bounds="[^"]*"' | head -1 | tr -cs '0-9' ' ')
  if [ -n "$B" ]; then
    set -- $B; X=$(( ($1 + $3) / 2 )); Y=$(( ($2 + $4) / 2 ))
    adb shell input tap $X $Y; r=$(umer_on_top com.android.settings); shot L1b-umer-switch-page
    check L1b "Umer OS's own on/off page needs the password" "$r"
  else
    shot L1b-umer-switch-page; check L1b "Umer OS's own on/off page needs the password" "PAGE_HIDDEN_ALREADY"
  fi
  adb shell am start -W -n com.umeros.app/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1; sleep 2
  adb logcat -c
  # L1c: the right password must open Umer OS's switch page (typing must reach the box)
  adb shell am start -W -n com.umeros.app/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1; sleep 3
  adb shell am start -a android.settings.ACCESSIBILITY_SETTINGS >/dev/null 2>&1; sleep 4
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; sleep 6   # let Umer OS reconnect after UI Automator
  B=$(adb shell cat /sdcard/u.xml | tr -d '\r' | grep -o 'text="Umer OS"[^>]*bounds="[^"]*"' | grep -o 'bounds="[^"]*"' | head -1 | tr -cs '0-9' ' ')
  [ -n "$B" ] && { set -- $B; adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); }
  sleep 4; shot L1c-gate
  # The password check is slow on emulators (120000 rounds), so wait for each answer instead of a fixed sleep.
  gate_up() { adb shell dumpsys window windows | grep -q UmerOSPasswordGate && echo yes || echo no; }
  # Tap the password box first, like a person does (then the typing surely lands in it).
  WH=$(adb shell wm size | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1); GW=${WH%x*}; GH=${WH#*x}
  tap_box() { adb shell input tap $(( GW / 2 )) $(( GH * 443 / 1000 )); sleep 1; }
  tap_box; adb shell input text wrongpass1; adb shell input keyevent 66
  for i in $(seq 1 10); do sleep 2; adb logcat -d -s WATabBlocker:W | grep -q "ci gate wrong" && break; done; sleep 2
  shot L1d-wrong-password
  check L1d "wrong password keeps Umer OS's switch page locked" "$( [ "$(gate_up)" = yes ] && echo OK || echo NO_PASSWORD_BOX)"
  tap_box; adb shell input text 1234abcd; sleep 1; adb shell input keyevent 66
  for i in $(seq 1 15); do sleep 2; [ "$(gate_up)" = no ] && break; done
  shot L1c-after-password
  echo "  --- notes L1c ---"; adb logcat -d -s WATabBlocker:W | grep -E "ci (settings|gate|service|repair)" | grep -v "at " | cut -c19-200 | tail -40
  check L1c "right password opens Umer OS's switch page" "$(adb shell dumpsys window windows | grep -q UmerOSPasswordGate && echo STILL_LOCKED || echo OK)"
  adb shell am start -W -n com.umeros.app/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1; sleep 3
  log "  step: guard_check L2"; guard_check L2 "Umer OS App info (Force stop / Clear storage) needs the password" L2-appinfo -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:$PKG
  adb shell am start -n com.android.settings/.DeviceAdminSettings >/dev/null 2>&1; sleep 4
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; sleep 6   # let Umer OS reconnect after UI Automator
  B=$(adb shell cat /sdcard/u.xml | tr -d '\r' | grep -o 'text="Umer OS"[^>]*bounds="[^"]*"' | grep -o 'bounds="[^"]*"' | head -1 | tr -cs '0-9' ' ')
  [ -n "$B" ] && { set -- $B; adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); }
  r=$(umer_on_top com.android.settings); shot L3-admin; check L3 "Device admin: switching off Umer OS's protection needs the password" "$r"
  adb shell am start -W -n com.umeros.app/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1; sleep 2
  echo "  --- Umer OS notes about Settings ---"; adb logcat -d -s WATabBlocker:W | grep -v "ci settings" | tail -40
  echo "  --- Umer OS error log (last 30 lines) ---"; adb shell "tail -30 /data/data/$PKG/files/error_log.txt" 2>/dev/null
  adb shell am start -a android.settings.ACCESSIBILITY_SETTINGS >/dev/null 2>&1; sleep 4
  echo "  --- windows on screen ---"; adb shell dumpsys window windows | grep -E "Window #|isOnScreen=true" | head -40
  echo "  --- accessibility ---"; adb shell dumpsys accessibility | grep -iE "umeros|whatsappblocker" | head -10
  adb shell am start -W -n com.umeros.app/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1; sleep 2
  log "  step: uninstall"; adb shell am start -a android.intent.action.DELETE -d package:$PKG >/dev/null 2>&1; sleep 5; shot L4-uninstall
  adb shell input keyevent 66; sleep 3
  shot L4b-after-ok
  P=""; for k in 1 2 3; do P=$(adb shell pm list packages $PKG | tr -d '\r'); [ -n "$P" ] && break; sleep 3; done
  check L4 "Uninstall from the phone: Umer OS stays installed" "$(echo "$P" | grep -q "package:$PKG" && echo OK || echo "UNINSTALLED($(adb get-state 2>&1))")"
  adb shell am start -W -n com.umeros.app/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1; sleep 2
  # Install a brand-new app after the lock started: must not open (InstallGuard).
  log "  step: adb install -r dummy-apks/com."; adb install -r dummy-apks/com.example.escape.apk >/dev/null 2>&1; sleep 3
  check L7 "new app installed after the lock: blocked" "$(blocked_now com.example.escape)"
  # Another home screen app (a common way around launchers).
  adb shell cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | grep -o "packageName=[^ ]*" | sort -u > "$OUT/homes.txt"
  OTHER=$(grep -v umeros "$OUT/homes.txt" | grep -v settings | head -1 | cut -d= -f2)
  if [ -n "$OTHER" ]; then
    adb shell monkey -p "$OTHER" -c android.intent.category.HOME 1 >/dev/null 2>&1 || adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -p "$OTHER" >/dev/null 2>&1
    r=$(umer_on_top "$OTHER"); shot L9-other-home; check L9 "other home screen ($OTHER) is not allowed" "$r"
  fi
fi


# ---------- DY: fake days (each "day": Umer OS stopped, clock +1 day, started again) ----------
next_day() {
  # Umer OS is the home screen, so Android restarts it the moment it is stopped. Stop it, wipe its
  # tamper-proof time and move the clock in ONE quick command, then stop it once more, so it starts
  # fresh on the new day (on a real phone the day simply passes).
  adb shell settings put secure enabled_accessibility_services "''"; sleep 3
  local t; t=$(( $(adb shell date +%s | tr -d '\r') + 86400 ))
  adb shell "am force-stop $PKG; rm -f /data/data/$PKG/shared_prefs/trusted_clock.xml; date -s @$t >/dev/null 2>&1; am force-stop $PKG; rm -f /data/data/$PKG/shared_prefs/trusted_clock.xml"
  local dd=$(( $(adb shell date +%s | tr -d '\r') - t )); [ ${dd#-} -gt 60 ] && { shift_clock 86400; adb shell "am force-stop $PKG; rm -f /data/data/$PKG/shared_prefs/trusted_clock.xml"; }
  log "  new day: date=$(adb shell date | tr -d '\r')"
  start_umer
  log "  after start: usage day=$(adb shell cat /data/data/$PKG/shared_prefs/app_usage.xml 2>/dev/null | grep -o '__day\" value=\"[0-9]*' | tr -d '\r')"
}
if want DY; then log "DY 4 fake days: daily reset, history, streak, 'make it stricter?' pop-up"
  reset "$TT=5"
  for d in 1 2 3; do
    record DY "day $d: new app gets its 10 min again" 600 "$(time_until_closed $NEW 720)" 15
    [ $d = 1 ] && check DY "day 1: TikTok 5 min still closes on time" "$(r=$(time_until_closed $TT 420); [[ "$r" =~ ^[0-9]+$ ]] && [ $((r-300)) -le 15 ] && [ $((300-r)) -le 15 ] && echo OK || echo "$r")"
    next_day
    stays_open $WA 8 >/dev/null   # any use makes Umer OS notice the new day
    n=$(adb shell "cat /data/data/$PKG/shared_prefs/usage_history.xml 2>/dev/null" | grep -c 'name="d_')
    check DY "day $((d+1)) started: $d finished day(s) saved for stats" "$( [ "$n" = "$d" ] && echo OK || echo "SAVED_$n")"
  done
  check DY "day 4: new app opens again (minutes reset at midnight)" "$(stays_open $NEW 20)"
  check DY "day 4: 'Make it stricter?' pop-up after 3 full days of the new app" "$(adb shell dumpsys notification --noredact | grep -q focus_nudges && echo OK || echo NO_POPUP)"
  adb shell am start -W -n $PKG/com.selfblock.whatsappblocker.PhoneModeActivity >/dev/null 2>&1; sleep 4; shot DY-stats
  adb shell uiautomator dump /sdcard/dy.xml >/dev/null 2>&1; x=$(adb shell cat /sdcard/dy.xml | tr -d '\r'); sleep 6
  check DY "day 4: streak shows 4 days (3 + today)" "$(echo "$x" | grep -q '4 days in a row' && echo OK || echo "$(echo "$x" | grep -o '[0-9]* days in a row' | head -1)")"
  crashcheck DY
fi

# ---------- SK: real-time soak (hours of use, sleep, wake) ----------
if want SK; then
  mins=${SOAK_MIN:-180}; log "SK soak for $mins min: every ~6 min use apps, sleep the phone, check Umer OS"
  reset "$FB=1"; time_until_closed $FB 200 >/dev/null
  end=$(( $(date +%s) + mins*60 )); i=0; dead=0; fbopen=0; wabad=0; kbad=0; m0=0; mmax=0
  while [ $(date +%s) -lt $end ]; do
    i=$((i+1))
    adb shell dumpsys activity services $PKG/com.selfblock.whatsappblocker.WhatsAppTabBlockerService | grep -q ServiceRecord || { dead=$((dead+1)); log "  cycle $i: service NOT running"; }
    [ "$(blocked_now $FB)" = OK ] || { fbopen=$((fbopen+1)); log "  cycle $i: Facebook stayed open"; }
    # one retry: after waking, the first app start can be lost behind the lock screen (no block by Umer OS)
    [ "$(stays_open $WA 15)" = OK ] || [ "$(stays_open $WA 15)" = OK ] || { wabad=$((wabad+1)); log "  cycle $i: WhatsApp closed"; }
    [ "$(stays_open com.amazon.kindle 15)" = OK ] || [ "$(stays_open com.amazon.kindle 15)" = OK ] || { kbad=$((kbad+1)); log "  cycle $i: Kindle closed"; }
    m=$(adb shell dumpsys meminfo $PKG | tr -d '\r' | grep -m1 -E "TOTAL PSS:|^ *TOTAL " | grep -o '[0-9]\+' | head -1); m=${m:-0}
    [ $m0 = 0 ] && m0=$m; [ "$m" -gt $mmax ] && mmax=$m
    log "  cycle $i ok-so-far (memory ${m} KB)"
    adb shell input keyevent 223; adb shell dumpsys deviceidle force-idle >/dev/null 2>&1; sleep 240
    adb shell dumpsys deviceidle unforce >/dev/null 2>&1; adb shell input keyevent 224; sleep 2; adb shell input keyevent 82; sleep 2
  done
  check SK1 "Umer OS kept running in all $i cycles (~$mins min, with phone sleep)" "$( [ $dead = 0 ] && echo OK || echo "STOPPED_$dead")"
  check SK2 "Facebook (time used up) closed in every cycle" "$( [ $fbopen = 0 ] && echo OK || echo "OPEN_$fbopen")"
  check SK3 "WhatsApp worked in every cycle" "$( [ $wabad = 0 ] && echo OK || echo "CLOSED_$wabad")"
  check SK4 "Kindle worked in every cycle" "$( [ $kbad = 0 ] && echo OK || echo "CLOSED_$kbad")"
  check SK5 "memory did not keep growing (start ${m0} KB, max ${mmax} KB)" "$( [ $m0 -gt 0 ] && [ $mmax -le $((m0*2 + 40000)) ] && echo OK || echo GROWING)"
  crashcheck SK
fi

if want ST; then log "ST v2.64 stats, score, streaks, 'make it stricter?' and reading apps free"
  td=$(( $(adb shell date +%s | tr -d '\r') / 86400 ))
  # 3 earlier days: Facebook 20/10/5 min, TikTok 9 min each day on its default 10 min (-> nudge)
  prefs_xml usage_history \
    "<string name=\"d_$((td-1))\">1740000|$FB:1200000,$TT:540000</string>" \
    "<string name=\"d_$((td-2))\">1140000|$FB:600000,$TT:540000</string>" \
    "<string name=\"d_$((td-3))\">840000|$FB:300000,$TT:540000</string>"
  # today: 1.5 h pool already used up (Facebook 95 min)
  prefs_xml app_usage "<long name=\"__day\" value=\"$td\" />" "<long name=\"$FB\" value=\"5700000\" />"
  EXTRA="usage_history app_usage" reset "$FB=30"
  check ST1 "pool used up: Facebook blocked" "$(blocked_now $FB)"
  check ST2 "pool used up: Kindle (reading) still works" "$(stays_open com.amazon.kindle 40)"
  check ST3 "pool used up: Quran app still works" "$(stays_open com.quran.labs.androidquran 30)"
  adb shell am start -W -n $PKG/com.selfblock.whatsappblocker.PhoneModeActivity >/dev/null 2>&1; sleep 4; shot ST-stats
  adb shell uiautomator dump /sdcard/st.xml >/dev/null 2>&1; x=$(adb shell cat /sdcard/st.xml | tr -d '\r'); sleep 6
  check ST4 "stats card shows the focus score (0/100 today: pool used up)" "$(echo "$x" | grep -q 'Focus score today: 0/100' && echo OK || echo NOT_SHOWN)"
  check ST5 "streak: 3 good days before today, today is bad -> 3 days in a row" "$(echo "$x" | grep -q '3 days in a row' && echo OK || echo "$(echo "$x" | grep -o '[0-9]* days in a row' | head -1)")"
  check ST6 "TikTok used 9 of 10 min 3 days in a row -> 'Make it stricter?'" "$(echo "$x" | grep -q 'Make it stricter' && echo OK || echo NOT_SHOWN)"
  crashcheck ST
fi

if want S; then log "S open every Umer OS screen, look for crashes"
  reset
  for A in $(grep -o 'android:name="\.[A-Za-z0-9]*Activity"' app-src/UmerOS-App/app/src/main/AndroidManifest.xml | sed 's/.*"\.\(.*\)"/\1/' | sort -u); do
    adb logcat -c
    adb shell am start -W -n "$PKG/com.selfblock.whatsappblocker.$A" >/dev/null 2>&1; sleep 4; shot "S-$A"
    if adb logcat -d | grep -A3 "FATAL EXCEPTION" | grep -q "$PKG"; then
      adb logcat -d | grep -A40 "FATAL EXCEPTION" > "$OUT/crash-S-$A.txt"; check S "screen $A opens" CRASHED
    else check S "screen $A opens" OK; fi
    adb shell am start -W -n $PKG/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1; sleep 1
  done
fi
if want E; then log "E more escape tricks"
  LOCK=1 reset "$FOOD=0" "$YT=0"
  adb logcat -c
  adb shell am start -a android.settings.USER_SETTINGS >/dev/null 2>&1
  for t in 1 3 6; do sleep $([ $t = 1 ] && echo 1 || echo 2); shot E1-t$t; echo "  [E1 t=$t] $(adb shell dumpsys window windows | grep -E 'Window\{' | grep -iE 'umeros|AccessibilityOverlay|password' | tr -d '\r' | head -3)"; done
  adb logcat -d | grep -iE "WindowManager.*(umeros|Accessib)|BadToken|WATabBlocker.*gate" | tail -10 | cut -c1-250
  adb shell am start -W -n com.umeros.app/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1; sleep 3
  # Passes if the password box covers the Users page OR Umer OS already took the user off that page.
  adb shell am start -a android.settings.USER_SETTINGS >/dev/null 2>&1; r=$(umer_on_top com.android.settings); shot E1-users
  if [ "$r" != OK ] && ! adb shell dumpsys window | grep mCurrentFocus | grep -qiE "User(Settings|s)"; then r=OK; fi
  check E1 "Users / Guest page (a second user would have no Umer OS) needs the password" "$r"
  adb shell am start -W -n com.umeros.app/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1; sleep 2
  echo "  --- notes (Users page) ---"; adb logcat -d -s WATabBlocker:W | grep -E "ci settings|gate" | tail -12 | cut -c1-400
  r=$(time_until_closed com.android.chrome 20); shot E2-chrome
  check E2 "Chrome (other browser) is blocked" "$( [ "$r" != NOT_CLOSED ] && echo OK || echo OPENED)"
  adb shell am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=dQw4w9WgXcQ" >/dev/null 2>&1; sleep 8; shot E3-link
  check E3 "YouTube link from another app is blocked" "$(top | grep -qE "youtube|chrome" && echo "OPEN: $(top | sed 's/.* u0 //')" || echo OK)"
  adb shell am start --windowingMode 3 -n $FOOD/dummy.Main >/dev/null 2>&1; sleep 8; shot E4-split
  check E4 "split screen trick: foodpanda (0 min) still blocked" "$(adb shell dumpsys window | grep -E "mCurrentFocus" | grep -q "$FOOD" && echo OPEN || echo OK)"   # what is really on screen (old records can linger)
  adb shell am start --windowingMode 5 -n $FOOD/dummy.Main >/dev/null 2>&1; sleep 8; shot E5-freeform
  check E5 "floating window trick: foodpanda still blocked" "$(adb shell dumpsys window | grep -E "mCurrentFocus" | grep -q "$FOOD" && echo OPEN || echo OK)"   # what is really on screen (old records can linger)
  adb shell input keyevent KEYCODE_APP_SWITCH; sleep 3; shot E6-recents
  adb shell am start -W -n $PKG/com.selfblock.whatsappblocker.SearchLauncherActivity >/dev/null 2>&1
  crashcheck E
fi
# Last, because moving the clock 100 days upsets the phone's log tool.
if want L; then LOCK=1 reset "$FOOD=0"
  # Clock trick on the lock: move the date 100 days ahead.
  log "  step: adb shell date -s @\(( \(da"; shift_clock 8640000; sleep 5
  guard_check L8 "clock +100 days: Accessibility page still needs the password" L8-clock -a android.settings.ACCESSIBILITY_SETTINGS
  check L8 "clock +100 days: foodpanda still blocked" "$(blocked_now $FOOD)"
  shift_clock -8640000
fi
if want L; then
  # Force stop (only possible with a computer, App info is locked): does protection come back?
  log "  step: adb shell am force-stop PKG; "; adb shell am force-stop $PKG; T0=$(date +%s); back=NO
  for i in $(seq 1 8); do sleep 15; if [ "$(blocked_now $FOOD)" = OK ]; then back=OK; break; fi; done
  check L10 "force stop from a computer: blocking comes back (took $(( $(date +%s) - T0 )) s)" "$back"
fi
adb logcat -d > "$OUT/logcat.txt"
cat "$OUT/results.csv"
[ $FAILED = 1 ] && touch "$OUT/FAILED"
exit 0
