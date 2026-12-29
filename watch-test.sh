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
adb logcat -c
adb shell am start -W -n $APP/.MainActivity
cekaj 12
slikaj 1-start
cekaj 18
slikaj 2-stranica
adb shell input keyevent KEYCODE_BACK
sleep 2
slikaj 3-meni
adb shell input swipe 227 350 227 80 300
sleep 2
slikaj 4-meni-dolje
adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell input keyevent KEYCODE_HOME
sleep 5
adb shell am start -n $APP/.MainActivity
sleep 3
slikaj 5-povratak
mreza poslije
adb logcat -d > shots/log.txt
adb shell dumpsys meminfo $APP > shots/memory.txt

echo "== log =="
grep -v SysUI shots/log.txt | grep -E "BashGram|AndroidRuntime|FATAL|GeckoRuntime|JavaScript Error|GeckoConsole" | cut -c1-300 | tail -40
echo "== memorija =="
adb shell ps -A -o RSS,NAME | grep bashgram
for f in shots/*.png; do
  echo "== slika $f =="
  base64 -w 3000 "$f"
  echo "== kraj =="
done
adb shell pidof $APP || { echo "Aplikacija je pala"; exit 1; }
# Prazna bijela stranica je mala slika; prava prijava je preko 9 kB.
[ "$(wc -c < shots/2-stranica.png)" -gt 9000 ] || { echo "Stranica je prazna"; exit 1; }
