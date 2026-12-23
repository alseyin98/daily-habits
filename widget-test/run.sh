#!/usr/bin/env bash
# Temporary: instant update when location is switched on, and the Back button.
set -x
mkdir -p widget-test/out
exec > >(tee widget-test/out/run-$API.txt) 2>&1
SDK="$ANDROID_HOME"; export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
SM=$(ls -d "$SDK"/cmdline-tools/*/bin | sort -V | tail -1)
yes | timeout 600 "$SM/sdkmanager" "system-images;android-${API};google_apis;x86_64" emulator platform-tools > /dev/null
echo no | "$SM/avdmanager" create avd -n t -k "system-images;android-${API};google_apis;x86_64" -d pixel_6 --force
"$SDK/emulator/emulator" -avd t -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect > /tmp/emu.log 2>&1 &
A="$SDK/platform-tools/adb"
sleep 20; timeout 600 "$A" wait-for-device
timeout 600 sh -c "until [ \"\$($A shell getprop sys.boot_completed | tr -d '\r')\" = 1 ]; do sleep 5; done"
sleep 40
(cd android && timeout 900 ./gradlew installDebug --no-daemon)
P=com.ali.dailyhabits
shot(){ "$A" exec-out screencap -p > "widget-test/out/$1.png"; { echo "== $1"; "$A" shell dumpsys window | grep -E "mCurrentFocus"; echo "location_mode=$("$A" shell settings get secure location_mode)"; } >> widget-test/out/focus.txt; }
tap(){ "$A" shell uiautomator dump /sdcard/u.xml >/dev/null; "$A" shell cat /sdcard/u.xml > /tmp/u.xml; XY=$(python3 -I -c "
import re,sys
x=open('/tmp/u.xml').read()
for n in re.findall(r'<node [^>]*>',x):
    if re.search(sys.argv[1],n):
        a,b,c,d=map(int,re.search(r'bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n).groups()); print((a+c)//2,(b+d)//2); break
" "$1"); [ -n "$XY" ] && "$A" shell input tap $XY; }
: > widget-test/out/focus.txt
"$A" shell cmd location set-location-enabled false
"$A" shell am start -n $P/.MainActivity; sleep 25
tap 'permission_allow_foreground_only_button'; sleep 20; shot 1-start-off
"$A" shell cmd location set-location-enabled true; sleep 2
for i in 1 2 3; do "$A" emu geo fix 36.29 33.51; sleep 2; done; sleep 25; shot 2-turned-on
"$A" shell input tap 166 2262; sleep 6; shot 3-today
"$A" shell input tap 965 2065; sleep 8; shot 4-plus-open
"$A" shell input keyevent 4; sleep 6; shot 5-after-back
"$A" shell input keyevent 4; sleep 6; shot 6-after-back2
"$A" shell input keyevent 4; sleep 6; shot 7-after-back3
timeout 30 "$A" emu kill; pkill -9 -f qemu-system
exit 0
