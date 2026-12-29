#!/bin/sh
# Dimni test: instaliraj, pokreni, provjeri da proces zivi, slikaj.
mkdir -p shots
adb install -r app/build/outputs/apk/x86/release/*.apk || exit 1
adb logcat -c
adb shell am start -W -n com.basa.bashgram/.MainActivity
sleep 45
adb exec-out screencap -p > shots/1-start.png
adb shell input keyevent KEYCODE_BACK
sleep 3
adb exec-out screencap -p > shots/2-menu.png
adb logcat -d > shots/log.txt
adb shell dumpsys meminfo com.basa.bashgram > shots/memory.txt
adb shell pidof com.basa.bashgram || { echo "Aplikacija je pala"; exit 1; }
