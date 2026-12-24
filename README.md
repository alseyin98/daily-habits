# Ali'm: daily habits, tasks and prayer times (Android)

Personal habits and tasks tracker with prayer times, packaged as an Android app with Capacitor.

## Download

**[Download the latest APK](https://github.com/alseyin98/daily-habits/releases/latest/download/ali-m.apk)** (this link always gives the newest version)

Older versions are on the [Releases](https://github.com/alseyin98/daily-habits/releases) page.

## Features
- **Habits and tasks:** lists, categories, repeats, streaks, milestones, challenges, pause and freeze, missed list, daily notes
- **Stats:** overview, charts, progress table (copy or save for Google Sheets), streaks, per-habit pages
- **Prayer times:** next-prayer clock, today's times and a monthly table, Gregorian and Hijri calendar, Sunnah fasting days
- **Location:** updates the prayer times while the app is open. The app never opens or changes the phone's location setting
- **Home screen widgets:** habits, prayer times, and a combined one
- English and Arabic, light and dark, app colour choice
- Update notice: on opening, the app asks GitHub for the latest release and shows an **Update** button when there is a newer one (with Later and Don't show again); it is also under Options → Updates
- No reminders or notifications yet

## Prayer time methods
Times are calculated on the phone. Inside Turkey: Diyanet. Elsewhere the method follows the phone's time zone (for example Umm al-Qura, Egyptian Survey Authority, ISNA, Karachi), otherwise Muslim World League. The method in use is shown under the times. Times can differ by a few minutes from your mosque.

## Install on the phone
1. Download the APK with the link above and open it. If Android asks, allow installing apps from this source.
2. Updates from 0.54.0 on install over the old app and keep your data: tap **Update** in the app, then confirm the install.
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

## License
MIT, see [LICENSE](LICENSE).
