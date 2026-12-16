# Daily habits (Android)

Personal habits and tasks tracker, packaged as an Android app with Capacitor.

- `www/index.html` is the whole app (same file as the web prototype).
- Every push to `main` builds a new APK on GitHub (see **Actions**) and attaches it to a **Release** named after the version in `package.json`.

## Install on the phone
1. Open this repo's **Releases** page on the phone and download `daily-habits-vX.Y.Z.apk`.
2. Open the file. If Android asks, allow installing apps from this source.
3. To update, install the newer APK over the old one; your data stays.

## Moving data from the web app
The phone app saves on the phone. In the web app: **Stats → Copy my data (JSON)**. In the phone app: **Stats → Import data**, paste, **Import**.

## Google Sheet sync
In the phone app: **Stats → Google Sheet sync → Set up**. It walks you through pasting `google-sheet/Code.gs` (the app copies it with your private token already inside) into your sheet's **Extensions → Apps Script** and deploying it as a **Web app** (Execute as: Me, Who has access: Anyone). Every change is then sent to your sheet, and the app loads from it when it opens. Readable tabs: **Habits & tasks** and **Progress**.

## New version
1. Replace `www/index.html` with the new app file.
2. Change `"version"` in `package.json` (MAJOR.MINOR.PATCH, see the changelog).
3. Push to `main`; the APK appears under Releases a few minutes later.

## License
MIT, see [LICENSE](LICENSE).
