#!/usr/bin/env bash
# Runs inside GitHub Actions: boot an emulator, show the widget, keep the picture and the log.
set -x
mkdir -p widget-test/out
exec > >(tee widget-test/out/run-$API.txt) 2>&1
SDK="$ANDROID_HOME"
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
SM=$(ls -d "$SDK"/cmdline-tools/*/bin | sort -V | tail -1)
yes | timeout 600 "$SM/sdkmanager" "system-images;android-${API};google_apis;x86_64" emulator platform-tools > /dev/null
echo no | "$SM/avdmanager" create avd -n t -k "system-images;android-${API};google_apis;x86_64" -d pixel_6 --force
"$SDK/emulator/emulator" -avd t -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect > /tmp/emu.log 2>&1 &
ADB="$SDK/platform-tools/adb"
sleep 20; pgrep -f qemu-system || { cp /tmp/emu.log widget-test/out/emu-$API.txt; exit 1; }
timeout 600 "$ADB" wait-for-device
timeout 600 sh -c "until [ \"\$($ADB shell getprop sys.boot_completed | tr -d '\r')\" = 1 ]; do sleep 5; done"
sleep 30
cp /tmp/emu.log widget-test/out/emu-$API.txt; "$ADB" devices
"$ADB" root; sleep 5; "$ADB" shell cmd alarm set-timezone Europe/Istanbul
mkdir -p android/app/src/androidTest/java/com/ali/dailyhabits
cp widget-test/WidgetShot.java android/app/src/androidTest/java/com/ali/dailyhabits/
(cd android && timeout 900 ./gradlew installDebug installDebugAndroidTest --no-daemon)
"$ADB" logcat -c
timeout 300 "$ADB" shell am instrument -w -e class com.ali.dailyhabits.WidgetShot com.ali.dailyhabits.test/androidx.test.runner.AndroidJUnitRunner | tee "widget-test/out/instrument-$API.txt"
timeout 60 "$ADB" pull /sdcard/Android/data/com.ali.dailyhabits/files/widget.png "widget-test/out/widget-$API.png"
timeout 60 "$ADB" logcat -d | grep -E "WidgetShot|AppWidget|RemoteViews|HabitsWidget|AndroidRuntime|ActionException|InflateException|Caused by" | head -150 > "widget-test/out/log-$API.txt"
timeout 30 "$ADB" emu kill; pkill -9 -f qemu-system
exit 0
