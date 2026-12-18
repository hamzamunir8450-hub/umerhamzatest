"""Uses WakeWalk on a virtual phone and tries to escape it. Fails if any check fails."""
import re, subprocess, sys, time, os
PK = 'com.hamza.wakewalk'; OUT = 'out'; os.makedirs(OUT, exist_ok=True); fails = []
def sh(c): r = subprocess.run(['adb', 'shell', c], capture_output=True, text=True); return r.stdout + r.stderr
def dump():
    for _ in range(6):
        sh('uiautomator dump /sdcard/u.xml'); x = sh('cat /sdcard/u.xml')
        if 'responding' in x and 'Wait' in x: sh('am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS'); time.sleep(5); continue
        if '<hierarchy' in x: return x
        time.sleep(1)
    return ''
def find(t):
    x = dump()
    for n in re.findall(r'<node [^>]*>', x):
        if re.search(r'(text|content-desc)="[^"]*' + re.escape(t), n, re.I):
            a = list(map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups()))
            if a[3] > a[1]: return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2
def tap(t):
    for _ in range(6):
        p = find(t)
        if p: sh('input tap %d %d' % p); time.sleep(1.5); return True
        sh('input swipe 540 1500 540 900 300'); time.sleep(1)
    print('could not find', t); return False
def shot(n): open(f'{OUT}/{n}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
def top(): return sh("dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'")
def ok(name, c):
    print(('PASS ' if c else 'FAIL ') + name, flush=True)
    if not c: fails.append(name); shot('fail-' + re.sub(r'\W+', '-', name)[:40])
def ringing(sec=10):
    for _ in range(sec):
        if 'AlarmActivity' in top(): return True
        time.sleep(1)
    return False
def closed(name, cmd, word):
    sh(cmd); time.sleep(5); t = top().lower(); ok(name, word not in t)
    if word in t: print(t)

subprocess.run(['adb', 'root']); time.sleep(4); subprocess.run(['adb', 'wait-for-device'])
sh('settings put global hide_error_dialogs 1'); time.sleep(40)
subprocess.run(['adb', 'install', '-r', 'app.apk'], check=True)
for p in ('POST_NOTIFICATIONS', 'CAMERA', 'ACCESS_FINE_LOCATION', 'ACCESS_COARSE_LOCATION', 'ACTIVITY_RECOGNITION'): sh(f'pm grant {PK} android.permission.{p}')
for o in ('SYSTEM_ALERT_WINDOW', 'USE_FULL_SCREEN_INTENT'): sh(f'appops set {PK} {o} allow')
sh(f'dumpsys deviceidle whitelist +{PK}'); print(sh(f'dpm set-active-admin {PK}/.Admin'))
sh(f'settings put secure enabled_accessibility_services {PK}/{PK}.PowerBlock; settings put secure accessibility_enabled 1')
sh(f'am start -n {PK}/.MainActivity'); time.sleep(5); x = dump(); shot('1-main')
ok('alarm shows 8:00 AM', '8:00 AM' in x)
ok('setup is complete', '❌ Allow' not in x and 'Turn on power-off' not in x.split('✅ Turn on power-off')[0][-5:])
closed('app info page is closed', f'am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:{PK}', 'settings')
closed('uninstall page is closed', f'am start -a android.intent.action.DELETE -d package:{PK}', 'installer')
closed('clock page is closed', 'am start -a android.settings.DATE_SETTINGS', 'settings')
sh('am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:com.android.chrome'); time.sleep(4); ok('other settings still open', 'settings' in top().lower())
print(sh(f'pm uninstall {PK}')); ok('uninstall is refused', PK in sh('pm list packages'))
sh(f'am start -n {PK}/.MainActivity'); time.sleep(3)
tap('Ask to turn off'); tap('Ask'); x = dump(); shot('2-turn-off'); ok('turning off needs a day', 'You can turn it off at' in x)
tap('Cancel, keep it on')
# ring
sh(f'am broadcast -n {PK}/.AlarmReceiver -a {PK}.FIRE'); ok('alarm rings', ringing(15)); time.sleep(2); shot('3-ringing')
ok('700 steps shown', bool(find('700 steps')))
sh('input keyevent HOME'); time.sleep(4); ok('home button brings it back', ringing())
sh('am start -a android.settings.SETTINGS'); time.sleep(4); ok('settings bring it back', ringing())
sh('input keyevent BACK'); time.sleep(2); ok('back button does not close it', ringing())
tap('Phone / emergency'); time.sleep(5); t = top(); ok('phone app stays open for a call', 'AlarmActivity' not in t); print(t); shot('4-call')
sh('am start -a android.settings.SETTINGS'); time.sleep(5); ok('call button cannot open other apps', ringing())
subprocess.run(['adb', 'reboot']); time.sleep(10); subprocess.run(['adb', 'wait-for-device'])
for _ in range(90):
    if sh('getprop sys.boot_completed').strip() == '1': break
    time.sleep(2)
time.sleep(5); sh('input keyevent 82'); ok('rings again after a restart', ringing(60)); shot('5-restart')
c = subprocess.run(['adb', 'logcat', '-d', '-b', 'crash'], capture_output=True, text=True).stdout
ok('no crashes', PK not in c); print(c[-3000:] if PK in c else '')
print('RESULT:', 'FAILED ' + str(fails) if fails else 'ALL PASSED'); sys.exit(bool(fails))
