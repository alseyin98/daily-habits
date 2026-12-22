# Daily habits (Android)

Personal habits and tasks tracker, packaged as an Android app with Capacitor.

- `www/index.html` is the whole app (same file as the web prototype).
- Every push to `main` builds a new APK on GitHub (see **Actions**) and attaches it to a **Release** named after the version in `package.json`.

## Install on the phone
1. Open this repo's **Releases** page on the phone and download `daily-habits-vX.Y.Z.apk`.
2. Open the file. If Android asks, allow installing apps from this source.
3. These are test builds, each signed with a new key: **download your data file first**, uninstall the old app, install the new one, then import the file.

## Backup and moving data
**Stats → Download data file (.json)** saves a uniquely named backup (on the phone: in Downloads). To bring it back, or to move data from the web app: **Stats → Import old data → Choose a file**.

## Home screen widget
Shows today's habits and streaks; tap it to open the app. Add it from **Stats → Add widget to home screen**, or long-press the home screen → Widgets → Daily habits. The native code is in `native/` and is added at build time by `native/setup.js`.

## New version
1. Replace `www/index.html` with the new app file.
2. Change `"version"` in `package.json` (MAJOR.MINOR.PATCH, see the changelog).
3. Push to `main`; the APK appears under Releases a few minutes later.

## License
MIT, see [LICENSE](LICENSE).

## Updating without losing data

The APK is signed with a fixed key held in the repository secret `SIGNING_KEYSTORE` (base64 of a keystore with alias `androiddebugkey`, password `android`). Keep a private copy of that key and never commit it. Without the secret, each build gets a new key and Android requires uninstalling first.
