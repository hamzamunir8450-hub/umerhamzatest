"""Uses the app on a virtual phone like a person would. Fails if any check fails."""
import re, subprocess, sys, time, os
PK = 'com.hamza.hourcheck'; OUT = 'out'; os.makedirs(OUT, exist_ok=True)
fails = []
def sh(c, check=False):
    r = subprocess.run(['adb', 'shell', c], capture_output=True, text=True); return r.stdout + r.stderr
def dump():
    for _ in range(6):
        sh('uiautomator dump /sdcard/u.xml')
        x = sh('cat /sdcard/u.xml')
        if "responding" in x and 'Wait' in x:   # the virtual phone's own apps froze, not ours
            print('virtual phone is slow, waiting'); sh('am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS'); time.sleep(5); continue
        if '<hierarchy' in x: return x
        time.sleep(1)
    return ''
def find(t, x=None):
    x = x or dump()
    for pat in (r'(text|content-desc)="' + re.escape(t) + '"', r'(text|content-desc)="[^"]*' + re.escape(t)):  # exact text first
        for n in re.findall(r'<node [^>]*>', x):
            if re.search(pat, n, re.I):
                a = list(map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups()))
                if a[3] > a[1]: return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2
def tap(t, scroll=True):
    for i in range(6):
        p = find(t)
        if p: sh('input tap %d %d' % p); time.sleep(1); return True
        if scroll: sh('input swipe 540 1500 540 900 300'); time.sleep(1)
    print('could not find', t); return False
def shot(n): open(f'{OUT}/{n}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
def ok(name, c):
    print(('PASS ' if c else 'FAIL ') + name, flush=True)
    if not c: fails.append(name); shot('fail-' + re.sub(r'\W+', '-', name)[:40])
def top(): 
    return sh("dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'")
def waiting(sec=8):
    for _ in range(sec):
        if 'CheckActivity' in top(): return True
        time.sleep(1)
    return False
def fire(): sh(f'am broadcast -n {PK}/.AlarmReceiver -a {PK}.FIRE')
def field(q):
    """The answer box under a question."""
    for i in range(9):
        ns = re.findall(r'<node [^>]*>', dump()); hit = False
        for n in ns:
            if not hit: hit = f'text="{q}' in n; continue
            if 'class="android.widget.EditText"' in n:
                a = list(map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups()))
                if a[3] - a[1] > 60 and a[3] < 2250: return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2
                break
        sh('input swipe 540 700 540 1900 250' if i < 3 else 'input swipe 540 1500 540 1000 300'); time.sleep(1)
def up():
    for _ in range(3): sh('input swipe 540 700 540 1900 250'); time.sleep(.5)
def seen(t):
    for i in range(7):
        if find(t): return True
        sh('input swipe 540 1500 540 900 300' if i < 4 else 'input swipe 540 700 540 1900 250'); time.sleep(1)
    return False
def fields(): return [((int(a)+int(c))//2, (int(b)+int(d))//2) for a,b,c,d in re.findall(r'class="android.widget.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', dump())]

subprocess.run(['adb', 'root']); time.sleep(4); subprocess.run(['adb', 'wait-for-device'])
sh('settings put global auto_time 0; settings put global auto_time_zone 0; setprop persist.sys.timezone Asia/Karachi')
sh('date 121810302026.00'); time.sleep(1); print(sh('date'))
sh('settings put global hide_error_dialogs 1'); time.sleep(45)
LOCK = f'settings put secure enabled_accessibility_services {PK}/{PK}.KeepOpen; settings put secure accessibility_enabled 1'
def events(): return ''.join(re.findall(r'label=Hour Check lock.*?eventTypes=(.*?), notificationTimeout', sh('dumpsys accessibility'), re.S)[:1])
def cpu():
    s = sh(f'cat /proc/$(pidof {PK})/stat').rsplit(')', 1)[1].split(); return (int(s[11]) + int(s[12])) * 10
def allow():
    for p in ('POST_NOTIFICATIONS', 'RECORD_AUDIO'): sh(f'pm grant {PK} android.permission.{p}')
    for o in ('SYSTEM_ALERT_WINDOW', 'USE_FULL_SCREEN_INTENT'): sh(f'appops set {PK} {o} allow')
    sh(f'dumpsys deviceidle whitelist +{PK}')
def held(): return 'hourcheck:ring' in sh('dumpsys power | grep -A40 "Wake Locks: size"')
def asleep(): return 'mWakefulness=Awake' not in sh('dumpsys power | grep mWakefulness=')
def battery():
    """A check-in nobody answers for 5 minutes: how long is the screen on, and may the phone sleep?"""
    subprocess.run(['adb', 'install', '-r', f'{OUT}/unsigned-source.apk'], check=True); allow(); sh(f'am start -n {PK}/.MainActivity'); time.sleep(4); sh('input keyevent HOME'); sh(f'am force-stop {PK}')
    d = f'/data/data/{PK}/shared_prefs'; now = int(sh('date +%s')) * 1000
    sh(f"""mkdir -p {d}; echo '<map><boolean name="on" value="true" /><int name="start" value="8" /><int name="end" value="22" /><long name="settled" value="{now}" /></map>' > {d}/hc.xml; chown -R $(stat -c %u:%g /data/data/{PK}) {d}; chmod 771 {d}; chmod 660 {d}/hc.xml; restorecon -R {d}""")
    sh(LOCK); time.sleep(5); sh('input keyevent HOME')
    sh('settings put system screen_off_timeout 30000; settings put global stay_on_while_plugged_in 0; dumpsys battery unplug'); sh('input keyevent SLEEP'); time.sleep(4)
    fire(); time.sleep(3); early = held(); on = n = 0; end = time.time() + 300; c0 = None
    while time.time() < end:
        on += not asleep(); n += 1; time.sleep(2)
        if c0 is None and end - time.time() < 150: c0 = cpu()
    pct = round(100 * on / n); rest = cpu() - c0
    ok('holds the phone awake only while it rings', early and not held())
    ok(f'screen is on for little of 5 unanswered minutes ({pct}%)', pct <= 30)
    print('BATTERY', dict(screen_on_pct=pct, cpu_ms_in_last_150s=rest)); ok(f'does almost nothing while it waits ({rest} ms)', rest < 1500)
    ok('a reminder is set', f'{PK}.REMIND' in sh('dumpsys alarm'))
    sh(f'am broadcast -n {PK}/.AlarmReceiver -a {PK}.REMIND'); time.sleep(4); ok('reminder sounds with the screen off', held() and asleep())
    time.sleep(20); ok('then the phone sleeps again', not held() and asleep())
    sh('input keyevent WAKEUP'); time.sleep(4); ok('questions are in front when it is picked up', 'CheckActivity' in top()); shot('battery-ring')
    sh('dumpsys battery reset; settings put system screen_off_timeout 1800000; input keyevent WAKEUP; wm dismiss-keyguard')
    subprocess.run(['adb', 'uninstall', PK], check=True); time.sleep(2); sh('input keyevent HOME')
sh('locksettings set-disabled true'); battery(); sh('date 121810302026.00')
subprocess.run(['adb', 'install', '-r', f'{OUT}/unsigned-source.apk'], check=True)
for p in ('POST_NOTIFICATIONS', 'RECORD_AUDIO'): sh(f'pm grant {PK} android.permission.{p}')
for o in ('SYSTEM_ALERT_WINDOW', 'USE_FULL_SCREEN_INTENT'): sh(f'appops set {PK} {o} allow')
print(sh(f'dpm set-active-admin {PK}/.Admin'))
sh(f'dumpsys deviceidle whitelist +{PK}')
sh(LOCK)
sh(f'am start -n {PK}/.MainActivity'); time.sleep(4)
for _ in range(10):
    x = dump()
    if 'Write a note' in x: break
    time.sleep(2)
shot('1-today'); ok('setup is complete after permissions', 'Finish setup' not in x and 'Today' in x)
tap('Food', False); tap('Oats'); tap('Chicken'); shot('2-food')
tap('Market', False); x = dump(); shot('3-market'); ok('market list hides food at home', 'Fish' in x and 'Oats' not in x)
tap('Today', False); tap('Start check-ins'); tap('Start', False); time.sleep(1)
ok('next check-in is 12:00, not 11:00', '12:00 PM' in dump())
ok('system alarm is registered', PK in sh('dumpsys alarm | grep -A3 "Next alarm clock"') or PK in sh('dumpsys alarm | grep ' + PK))
def gone(name, cmd, page):
    sh(cmd); time.sleep(4); t = top(); ok(name, page not in t.lower())
    if page in t.lower(): print(t)
gone('app info page is closed', f'am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:{PK}', 'settings')
gone('uninstall page is closed', f'am start -a android.intent.action.DELETE -d package:{PK}', 'installer')
gone('clock page is closed', 'am start -a android.settings.DATE_SETTINGS', 'settings')
sh('am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:com.android.chrome'); time.sleep(4); ok('other apps settings still open', 'settings' in top().lower())
ok('watches page changes while Settings is open', 'CONTENT_CHANGED' in events())
sh('input keyevent HOME'); time.sleep(3); sh('input swipe 540 1800 540 500 250'); time.sleep(3); sh('input keyevent HOME'); time.sleep(2)
e = events(); print(e); ok('stops watching after Settings', 'STATE_CHANGED' in e and 'CONTENT_CHANGED' not in e)
print(sh(f'pm uninstall {PK}')); ok('uninstall is refused', PK in sh('pm list packages'))
sh(f'am start -n {PK}/.MainActivity'); time.sleep(3)
tap('Ask to turn off'); tap('Ask', False); ok('turning off needs a day', 'You can turn it off at' in dump()); shot('11-turn-off')
tap('Cancel, keep'); sh('cmd media_session volume --stream 4 --set 1'); sh('media volume --stream 4 --set 1')
sh('input keyevent HOME')
# real alarm at the real hour, not a shortcut
sh('date 121810592026.50'); time.sleep(25); ok('does not ring at 11:00', 'CheckActivity' not in top())
sh('date 121811592026.45')
ok('rings by itself at 12:00', waiting(40))
time.sleep(1); shot('4-check')
ok('it is playing the chime', 'RingService' in sh(f'dumpsys activity services {PK}'))
sh('input keyevent HOME'); time.sleep(4); ok('home button brings it back', waiting())
sh('am start -a android.settings.SETTINGS'); time.sleep(4); ok('another app brings it back', waiting())
sh('input keyevent BACK'); time.sleep(2); sh('input keyevent BACK'); time.sleep(2); ok('back button does not close it', waiting())
time.sleep(6); x = dump(); shot('4b-check'); ok('nothing covers the questions', 'Pause. Your last 2' in x)
ok('four answer boxes', len(fields()) >= 4)
tap('Oats')
def typ(q, t):
    p = field(q)
    if not p: ok('found the box for ' + q, False); return
    sh('input tap %d %d' % p); time.sleep(1); sh('input keyevent KEYCODE_MOVE_END'); sh('input text "' + t.replace(' ', '%s') + '"'); time.sleep(1)
    if 'mInputShown=true' in sh('dumpsys input_method'): sh('input keyevent BACK'); time.sleep(1)
typ('2. How', 'calm and light'); typ('3. What', 'finished client'); tap('Energy 4')
ok('must say if time was wasted', seen('Tap if you wasted time')); shot('5-too-short')
tap('Wasted: A lot'); typ('5. How', 'less'); ok('short answer is refused', seen('more word'))
tap('Save and unlock'); ok('still locked after a short answer', 'CheckActivity' in top())
typ('3. What', ' report and replied to three emails'); ok('wasted time needs a real improvement', seen('Say a little more about what to change'))
typ('5. How', ' phone tomorrow'); ok('long answer is ready', seen('Ready')); shot('6-ready')
tap('Save and unlock'); time.sleep(3); ok('unlocked after saving', 'CheckActivity' not in top())
ok('chime stopped', 'RingService' not in sh(f'dumpsys activity services {PK}'))
sh('am start -a android.settings.SETTINGS'); time.sleep(3); ok('phone is free again', 'ettings' in top())
sh(f'am start -n {PK}/.MainActivity'); time.sleep(3); x = dump(); shot('7-answer'); ok('answer is saved', 'calm and light' in x and 'Wasted time: a lot' in x and 'Better: less phone tomorrow' in x)
ok('next food is chicken (at home, not oats)', 'next: Chicken' in x)
sh(f'am force-stop com.android.settings')
tap('Review', False); time.sleep(1); x = dump(); shot('8-review'); ok('weekly numbers', '1 answers' in x and 'Wasted time: a lot 1' in x)
# free notes: any time, any length, not counted as an answer or a miss
tap('Today', False); tap('Write a note'); sh('input text new%sidea'); time.sleep(1); shot('8a-note'); tap('Save note', False); time.sleep(1)
x = dump(); shot('8b-note-saved'); ok('short note is saved', 'new idea' in x and 'Note' in x)
tap('Review', False); time.sleep(1); ok('note is not counted as a miss', '1 answers, 0 skipped' in dump())
# test button: a real alarm after a minute with the screen locked
tap('Today', False); tap('Test the alarm'); shot('8c-test'); sh('input keyevent SLEEP'); time.sleep(3); ok('test does not ring at once', 'CheckActivity' not in top())
w = waiting(90); sh('input keyevent WAKEUP'); ok('test alarm rings with the screen off', w); shot('8d-test-rings')
# no delay or free skip any more
fire(); ok('rings again', waiting()); x = dump(); shot('9-check')
ok('no 15 minute delay button', '15 min' not in x and 'skip this hour' not in x)
# incoming call: the phone is free during the call, the questions come back after
subprocess.run(['adb', 'emu', 'gsm', 'call', '03001234567']); time.sleep(8); t = top(); print(t); shot('9b-incoming')
ok('incoming call is not blocked', 'CheckActivity' not in t)
subprocess.run(['adb', 'emu', 'gsm', 'accept', '03001234567']); time.sleep(6); ok('call stays open while talking', 'CheckActivity' not in top())
subprocess.run(['adb', 'emu', 'gsm', 'cancel', '03001234567']); time.sleep(4); sh('input keyevent HOME'); ok('questions come back after the call', waiting(15))
# emergency call button
tap('Emergency call'); time.sleep(6); x = dump(); ok('dialer opens with 1122', 'CheckActivity' not in top() and '1122' in x); shot('9c-emergency')
sh('am start -a android.settings.SETTINGS'); time.sleep(4); ok('call button cannot open other apps', waiting())
# the same answer twice
up(); tap('Oats'); typ('2. How', 'calm and light'); typ('3. What', 'finished client report and replied to three emails'); tap('Wasted: No'); typ('5. How', 'nothing'); tap('Energy 4')
ok('same answer twice is refused', seen('same last time')); tap('Save and unlock'); ok('still locked after a copied answer', 'CheckActivity' in top())
# 10 PM while still writing: nothing typed is lost, then the whole-day review follows
typ('3. What', ' then a call'); ok('changed answer is ready', seen('Ready'))
sh('date 121821592026.50'); time.sleep(25); ok('typed answers are kept at 10 PM', seen('Ready')); tap('Save and unlock'); time.sleep(4)
ok('day review comes at 10 PM', seen('Your day review') and 'CheckActivity' in top()); up(); shot('12-day-review')
ok('it shows the day so far', seen('finished client report'))
typ('1. What did you eat since', 'chicken and salad'); typ('2. Describe', 'client work'); ok('short day is refused', seen('more word'))
typ('2. Describe', ' until two then a call and family time'); typ('3. Your final', 'less phone tomorrow'); tap('Energy 4')
ok('day review is ready', seen('Ready')); shot('13-day-ready'); tap('Save and unlock'); time.sleep(3); ok('unlocked after the day review', 'CheckActivity' not in top())
sh(f'am start -n {PK}/.MainActivity'); time.sleep(3); x = dump(); shot('14-day-saved')
ok('whole day is saved', 'Whole day' in x and 'Final comments: less phone tomorrow' in x); ok('next is 10 AM tomorrow', '10:00 AM' in x)
sh('input keyevent HOME'); sh('date 121910002026.20'); time.sleep(5); ok('rings at 10 AM the next day', waiting(20)); shot('15-morning')
ok('a new day asks the 2-hour questions', seen('Pause. Your last 2'))
# restart while waiting
subprocess.run(['adb', 'reboot']); time.sleep(10); subprocess.run(['adb', 'wait-for-device'])
for _ in range(90):
    if sh('getprop sys.boot_completed').strip() == '1': break
    time.sleep(2)
subprocess.run(['adb', 'root']); time.sleep(5); subprocess.run(['adb', 'wait-for-device'])
if not 10 <= int(sh('date +%H')) <= 19: print('test runs at night, moving the clock to daytime'); sh('date ' + sh('date +%m%d').strip() + '1310' + sh('date +%Y').strip() + '.00')
time.sleep(5); sh('input keyevent 82'); ok('comes back after a restart', waiting(60)); shot('10-restart')
subprocess.run(['adb', 'root']); time.sleep(5); subprocess.run(['adb', 'wait-for-device']); print(sh('id; date'))
# driving: only a 20 second hold
p = None
for _ in range(6):
    p = find('hold 20 seconds')
    if p: break
    sh('input swipe 540 1500 540 700 300'); time.sleep(1)
p = find('hold 20 seconds'); ok('driving needs a 20 second hold', bool(p))
if p: sh('input swipe %d %d %d %d 5000' % (p + p)); time.sleep(1); ok('short hold does not skip', 'CheckActivity' in top()); sh('input swipe %d %d %d %d 21500' % (p + p)); time.sleep(2)
ok('long hold skips', 'CheckActivity' not in top())
# killed app and a missed hour: opening the phone later still asks
sh(f'am force-stop {PK}'); print('before:', sh('date')); import datetime as _d
n = _d.datetime.strptime(sh('date +%Y%m%d%H%M%S').strip(), '%Y%m%d%H%M%S') + _d.timedelta(minutes=130)
if n.hour >= 22 or n.hour < 10: n = n.replace(hour=13, minute=10) + _d.timedelta(days=1)   # stay inside the check-in hours
sh('date ' + n.strftime('%m%d%H%M%Y.%S')); print('after:', sh('date'))
print(sh(f"cat /data/data/{PK}/shared_prefs/hc.xml | grep -E 'settled|snooze|ringStart|\"on\"|first|review'"))
sh(f'am start -n {PK}/.MainActivity'); w = waiting(15)
if not w: print(top(), sh('dumpsys audio | grep -m3 -i mode'))
ok('missed hour is asked later', w)
c = subprocess.run(['adb', 'logcat', '-d', '-b', 'crash'], capture_output=True, text=True).stdout
ok('no crashes', PK not in c); print(c[-3000:] if PK in c else '')
open(f'{OUT}/result.txt', 'w').write('FAILED: ' + ', '.join(fails) if fails else 'ALL PASSED')
print('RESULT:', 'FAILED ' + str(fails) if fails else 'ALL PASSED'); sys.exit(bool(fails))
