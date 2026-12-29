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
# Nadji dugme po natpisu i dodirni ga; ako se ne vidi, skrolaj.
dodirni() {
  for n in 1 2 3 4 5; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
    t=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -F "text=\"$1" | head -1 | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/')
    if [ -n "$t" ]; then set -- "$1" $t; adb shell input tap $((($2 + $4) / 2)) $((($3 + $5) / 2)); sleep 1; return; fi
    adb shell input swipe 227 330 227 130 400; sleep 1
  done
  echo "Nije nadjeno: $1"
}
dodirni "Pokušaj ponovo" ; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1
slikaj 3-meni
dodirni "Postavke"; slikaj 4-postavke
dodirni "PIN za poruke"; slikaj 5-pin
for n in 1 2 3 4; do dodirni "$n"; done; sleep 1; slikaj 6-pin-ponovi
for n in 1 2 3 4; do dodirni "$n"; done; sleep 1; slikaj 7-pin-ukljucen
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
echo "== Instagram sa ovog servera =="
curl -s -o shots/ig.html -w "HTTP %{http_code}, %{size_download} bajta\n" -L -m 20 -A "Mozilla/5.0 (Android 14; Mobile; rv:140.0) Gecko/140.0 Firefox/140.0" https://www.instagram.com/accounts/login/
