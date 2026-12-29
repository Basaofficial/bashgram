#!/bin/sh
# Dimni test: instaliraj, pokreni, provjeri da proces zivi, slikaj.
APP=com.basa.bashgram
mkdir -p shots
adb install -r app/build/outputs/apk/x86/release/*.apk || exit 1
adb shell svc power stayon true
adb shell settings put system screen_off_timeout 1800000
adb shell input keyevent KEYCODE_WAKEUP
adb shell curl -sI -m 10 https://www.instagram.com/ | head -1
adb logcat -c
adb shell am start -W -n $APP/.MainActivity
sleep 8
adb exec-out screencap -p > shots/1-start.png
sleep 22
adb exec-out screencap -p > shots/2-stranica.png
sleep 25
adb exec-out screencap -p > shots/3-kasnije.png
adb shell input keyevent KEYCODE_BACK
sleep 3
adb exec-out screencap -p > shots/4-meni.png
adb shell input swipe 227 350 227 100 300
sleep 2
adb exec-out screencap -p > shots/5-meni-dolje.png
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
