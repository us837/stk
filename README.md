# Sim Tool Kit

An Android app with the supplied placeholder screen and a local Wi-Fi FTP file server behind **More → More Bookmarks**. The landing page is in `landing/`.

## Build the Android app

Open this folder in Android Studio and let Gradle sync. Install the Android SDK 35 and a compatible JDK (17 or newer), then build the debug APK with:

```sh
gradle assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. Rename a release build to `sim-tool-kit.apk` and place it at `landing/downloads/sim-tool-kit.apk` before hosting the landing folder. The repo does not include a prebuilt APK.

## App behavior

- Launcher name: **Sim Tool Kit**.
- The opening screen is the Airtel Alert 2 placeholder. Tap **More**, then **More Bookmarks**, to reach the server controls.
- **Start server** requests Android all-files access and then serves the accessible internal storage tree on the current Wi-Fi interface at port `2221`.
- FTP credentials are `stk3349` / `stk3349`. The account can read and write files.
- The foreground service has an ongoing notification and is configured to remain when the app task is dismissed. Android may still end it after Force stop, reboot, or manufacturer battery restrictions.
- **Stop server** is the normal way to end sharing.

FTP is unencrypted, including its credentials and transferred data. Use this only on a trusted Wi-Fi network. Android may still restrict protected directories such as some app-private folders even after all-files access is granted.

## Landing page

The `stage` branch automatically publishes `landing/` to GitHub Pages through `.github/workflows/pages.yml`. In the repository, open **Settings → Pages** and set **Build and deployment → Source** to **GitHub Actions**. The site URL will be `https://us837.github.io/stk/` after the first workflow succeeds.

The APK button downloads the asset named `sim-tool-kit.apk` from the latest GitHub Release. Create a signed release APK and attach it to a published release with that exact filename. The local debug APK is ignored by Git and should only be used for testing. A PWA install saves the landing page; it does not install the native FTP server.
