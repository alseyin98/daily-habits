// Adds our native code (backup file + home screen widget) to the Android project made by `npx cap add android`.
const fs = require('fs');
const path = require('path');

const main = 'android/app/src/main';
const pkg = path.join(main, 'java/com/ali/dailyhabits');

fs.cpSync('native/res', path.join(main, 'res'), { recursive: true });
for (const file of fs.readdirSync('native/java')) fs.copyFileSync(path.join('native/java', file), path.join(pkg, file));

function patch(file, find, replace) {
  const text = fs.readFileSync(file, 'utf8');
  if (!text.includes(find)) throw new Error(`setup.js: "${find}" not found in ${file}`);
  fs.writeFileSync(file, text.replace(find, () => replace));
}

patch(path.join(pkg, 'MainActivity.java'), 'super.onCreate(savedInstanceState);',
  'registerPlugin(DailyNativePlugin.class);\n        registerPlugin(DailyLocationPlugin.class);\n        super.onCreate(savedInstanceState);');

patch(path.join(main, 'AndroidManifest.xml'), '</application>', `    <receiver android:name=".HabitsWidget" android:exported="false" android:label="@string/app_name">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data android:name="android.appwidget.provider" android:resource="@xml/habits_widget_info" />
        </receiver>
        <receiver android:name=".PrayerWidget" android:exported="false" android:label="@string/prayer_widget_name">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data android:name="android.appwidget.provider" android:resource="@xml/prayer_widget_info" />
        </receiver>
        <receiver android:name=".CombinedWidget" android:exported="false" android:label="@string/combined_widget_name">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data android:name="android.appwidget.provider" android:resource="@xml/combined_widget_info" />
        </receiver>
        <receiver android:name=".ReminderReceiver" android:exported="false">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
                <action android:name="android.intent.action.TIME_SET" />
                <action android:name="android.intent.action.TIMEZONE_CHANGED" />
            </intent-filter>
        </receiver>
        <service android:name=".HabitsWidgetService" android:exported="false" android:permission="android.permission.BIND_REMOTEVIEWS" />
    </application>`);
/* prayer times follow the phone's location; reminders are notifications and are set again after a restart */
patch(path.join(main, 'AndroidManifest.xml'), '<application', `<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <application`);
/* the name shown under the icon and on the habits widget (Android needs the apostrophe escaped) */
const strings = path.join(main, 'res/values/strings.xml');
for (const id of ['app_name', 'title_activity_main']) {
  const before = fs.readFileSync(strings, 'utf8');
  const after = before.replace(new RegExp(`(<string name="${id}">)[^<]*(</string>)`), (m, a, b) => a + "Ali\\'m" + b);
  if (after === before) throw new Error(`setup.js: ${id} not found in strings.xml`);
  fs.writeFileSync(strings, after);
}
console.log('Native code added');
