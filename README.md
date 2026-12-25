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

Serve `landing/` over HTTPS to enable the optional install prompt for the page itself. The Android application is provided by the APK link; a PWA install does not install the native FTP server. The APK link remains a placeholder until a built APK is added at the path above.
