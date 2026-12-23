#!/usr/bin/env bash
# Temporary: what happens with location off / on when the app opens.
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
"$A" shell am start -n $P/.MainActivity; sleep 25; shot 1-off-first-open
tap 'permission_allow_foreground_only_button'; sleep 20; shot 2-off-after-allow
"$A" shell am force-stop $P; "$A" shell am start -n $P/.MainActivity; sleep 25; shot 3-off-reopen
"$A" shell am force-stop $P; "$A" shell cmd location set-location-enabled true
"$A" emu geo fix 32.8597 39.9334
"$A" shell am start -n $P/.MainActivity; sleep 5; for i in 1 2 3 4 5 6; do "$A" emu geo fix 32.8597 39.9334; sleep 5; done; shot 4-on-reopen
timeout 30 "$A" emu kill; pkill -9 -f qemu-system
exit 0
