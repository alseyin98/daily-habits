# Ali'm

A mobile app for daily habits, tasks, challenges and prayer times. Built with Capacitor. Available for Android now.

## Download

**[Download the latest APK](https://github.com/alseyin98/daily-habits/releases/latest/download/ali-m.apk)** (this link always gives the newest version)

Older versions are on the [Releases](https://github.com/alseyin98/daily-habits/releases) page.

## Features
- **Habits and tasks:** lists, categories, repeats, streaks, milestones, challenges, pause and freeze, missed list, daily notes (freezing and forgiving are **off by default**: Options → Streaks)
- **Stats:** overview, charts, progress table (copy or save for Google Sheets), streaks, per-habit pages
- **Prayer times:** next-prayer clock, today's times and a monthly table, Gregorian and Hijri calendar, Sunnah fasting days
- **Location:** updates the prayer times while the app is open. The app never opens or changes the phone's location setting
- **Home screen widgets:** habits, prayer times, and a combined one
- English and Arabic, light and dark, app colour choice
- Updates: on opening, the app asks GitHub for the latest release. When only the pages changed, **Update** replaces them inside the app (no install; the data is backed up first and the download is checked). When the app itself changed, it offers the APK. Never without a tap (also Later, Don't show again, Options → Updates, and a way back to the previous version)
- **Reminders:** a notification at a clock time or after a prayer, with a Done button. Only for items where a reminder is chosen

## Prayer time methods
Times are calculated on the phone. Inside Turkey: Diyanet. Elsewhere the method follows the phone's time zone (for example Umm al-Qura, Egyptian Survey Authority, ISNA, Karachi), otherwise Muslim World League. The method in use is shown under the times. Times can differ by a few minutes from your mosque.

## Install on the phone
1. Download the APK with the link above and open it. If Android asks, allow installing apps from this source.
2. Updates from 0.54.0 on install over the old app and keep your data. **0.58.0 must be installed by hand once** (tap **Update** in the app, then confirm the install); later page-only updates need no install.
3. Moving from a build made before the fixed key (once only): **download your data file**, uninstall, install the new one, import the file and add the widgets again.

The APK is signed with a fixed key held in the repository secret `SIGNING_KEYSTORE`. Keep a private copy of that key and never commit it.

## Backup and moving data
**Stats → Habits → Backup → Download data file (.json)** saves a uniquely named backup (on the phone: in Downloads). The Android app also keeps an automatic daily backup there (last 7). To bring data back, or to move it from the web app: **Import old data → Choose a file**.

## Widgets
Add them with the buttons in the app (habits: **Stats**; prayer and combined: **Prayers**), or long-press the home screen → Widgets → Ali'm.

## For development
- `www/index.html` is the whole app (same file as the web version).
- `native/` holds the Android code, added at build time by `native/setup.js`.
- New version: update `www/index.html`, bump `"version"` in `package.json` (MAJOR.MINOR.PATCH), push to `main`. GitHub Actions builds the APK and attaches it to a release a few minutes later.
- Every release also carries `web.zip` (the `www` pages) for the quick update. `minNative` in `package.json` is the oldest APK that can take it: leave it when only `www/` changed; **raise it to the new version when anything outside `www/` changes** (plugins, permissions, icon, widgets) **or when the data the widgets read changes**. Test: push to the branch `live-update-test`.

## License
MIT, see [LICENSE](LICENSE).
