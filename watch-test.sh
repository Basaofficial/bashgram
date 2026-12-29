#!/bin/sh
# Dimni test: instaliraj, pokreni, provjeri da proces zivi, slikaj.
APP=com.basa.bashgram
mkdir -p shots
adb install -r app/build/outputs/apk/x86/release/*.apk || exit 1
# Sat bi inace presao na brojcanik poslije par sekundi.
adb shell svc power stayon true
adb shell settings put global ambient_enabled 0
adb shell settings put secure doze_always_on 0
adb shell settings put system screen_off_timeout 1800000
cekaj() { n=0; while [ $n -lt "$1" ]; do adb shell input keyevent KEYCODE_WAKEUP; sleep 3; n=$((n + 3)); done; }
slikaj() { adb exec-out screencap -p > "shots/$1.png"; }
mreza() {
  echo "== mreza $1 =="
  adb shell ping -c 1 -W 5 www.instagram.com 2>&1 | head -2
  adb shell dumpsys connectivity | grep -E "Active default network|NetworkAgentInfo\{" | cut -c1-260 | head -6
}
cekaj 60 # sistem poslije paljenja sam otvori brojcanik
mreza prije
for i in 1 2 3 4; do for v in 0 3 4 5; do
  adb shell pm clear $APP >/dev/null; adb logcat -c
  adb shell am start -n $APP/.MainActivity --ei v $v >/dev/null
  sleep 7; adb shell input keyevent KEYCODE_WAKEUP; sleep 6
  adb exec-out screencap -p > shots/a.png
  adb shell input keyevent KEYCODE_WAKEUP; sleep 8
  adb exec-out screencap -p > shots/b.png
  echo "== PROBA v=$v i=$i prije=$(wc -c < shots/a.png) poslije=$(wc -c < shots/b.png) =="
  adb logcat -d | grep -v SysUI | grep -E "BashGram" | sed 's/^.*BashGram: //' | cut -c1-420
done; done
