#!/bin/sh
# Dimni test: instaliraj, pokreni, provjeri da proces zivi, slikaj.
APP=com.basa.bashgram
mkdir -p shots
adb install -r app/build/outputs/apk/x86/release/*.apk || exit 1
adb logcat -c
adb shell am start -W -n $APP/.MainActivity
sleep 20
adb exec-out screencap -p > shots/1-start.png
sleep 25
adb exec-out screencap -p > shots/2-stranica.png
adb shell input keyevent KEYCODE_BACK
sleep 3
adb exec-out screencap -p > shots/3-meni.png
adb logcat -d > shots/log.txt
adb shell dumpsys meminfo $APP > shots/memory.txt

echo "== log =="
grep -E "BashGram|AndroidRuntime|FATAL|GeckoRuntime|JavaScript Error|GeckoConsole" shots/log.txt | cut -c1-300 | tail -40
echo "== memorija =="
adb shell ps -A -o RSS,NAME | grep bashgram
for f in shots/*.png; do
  echo "== slika $f =="
  base64 -w 3000 "$f"
  echo "== kraj =="
done
adb shell pidof $APP || { echo "Aplikacija je pala"; exit 1; }
