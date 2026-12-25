# Sim Tool Kit — Project Context

This file records the product decisions, implementation shape, and current state of the Sim Tool Kit project so work can continue without relying on the chat history.

## Project goal

Sim Tool Kit is an Android app for sharing accessible phone storage with a computer on the same Wi-Fi network. The user opens a deliberately simple placeholder screen, navigates through **More → More Bookmarks**, then starts or stops a local file server with one tap.

The laptop backup automation described in `stk.txt` and `stk2.md` was supplied as an example of how a computer could use the server. It is not a feature that belongs in the Android app.

## Product decisions

- The launcher/app name is **Sim Tool Kit**.
- The opening screen should retain the supplied “Airtel Alert 2” placeholder content. Customer Care, VAS, Help, and similar entries are placeholders.
- The app users want to use is reached through the **More → More Bookmarks** path.
- Starting the server should expose the phone’s accessible shared internal-storage tree by default.
- The FTP account is fixed for now: user ID `stk3349`, password `stk3349`.
- The server listens on port `2221` on the phone’s Wi-Fi interface. A computer must use the address shown in the app and these credentials.
- The server runs in an Android foreground service so leaving the UI or dismissing the app task does not normally stop it. The in-app **Stop server** button is the intended normal stop action.
- Force stop, reboot, Android system limits, or manufacturer battery management can still stop a service. The app cannot promise otherwise.
- The website is a static download/marketing page. Installing that page as a PWA only saves the website; it does not install or run the native FTP server. The native app is installed from its APK.

## Repository structure

- `app/` — Android application module.
- `app/src/main/java/com/simtoolkit/MainActivity.java` — placeholder landing screen, bookmark sheet, server screen, storage permission flow, and start/stop UI.
- `app/src/main/java/com/simtoolkit/FtpServerWrapper.java` — Apache MINA FTPServer configuration, Wi-Fi bind address, port, user, shared root, and read/write authority.
- `app/src/main/java/com/simtoolkit/FtpForegroundService.java` — foreground notification, server lifecycle, sticky restart behavior, and stop action.
- `app/src/main/java/com/simtoolkit/NetworkUtils.java` — selects a non-loopback IPv4 address on a Wi-Fi interface.
- `app/src/main/AndroidManifest.xml` — app label, permissions, activity, and foreground service declaration.
- `landing/` — static landing page, styles, PWA manifest/service worker/icons, and the download button.
- `.github/workflows/pages.yml` — GitHub Actions workflow that deploys the contents of `landing/` to GitHub Pages on pushes to `stage` (and supports manual dispatch).
- `stk.txt`, `stk2.md` — reference notes about FTP and the example laptop backup process; they are not app requirements to implement wholesale.

## Android implementation details

The app is a Java Android project with `applicationId` / namespace `com.simtoolkit`, `minSdk 24`, `targetSdk 34`, and `compileSdk 35`. It uses AndroidX AppCompat and Apache MINA FTPServer 1.2.0.

The server root is `Environment.getExternalStorageDirectory()`. The app requests Android all-files access on Android 11+ before starting. Android can still restrict specific protected or app-private locations, so “all folders” means all folders Android makes available to this app.

The FTP account allows read and write operations. FTP is unencrypted: credentials and files are sent as plain FTP traffic. This should only be used on a trusted local network. The server binds to the current Wi-Fi IPv4 address rather than all network interfaces.

The foreground service has an ongoing notification and uses `START_STICKY`. This supports remaining alive when the app is backgrounded or removed from Recents, but cannot override Android Force stop, reboot, or every OEM battery policy.

## Landing page and GitHub Pages

The known repository is `https://github.com/us837/stk`. The expected GitHub Pages address is `https://us837.github.io/stk/`.

The workflow publishes `landing/` using GitHub Actions. GitHub Pages must be configured in **Settings → Pages → Build and deployment → Source → GitHub Actions**. The workflow deploys from branch `stage` and uses the `github-pages` environment. A previous run was rejected because the environment did not allow `stage`; allow `stage` in **Settings → Environments → github-pages → Deployment branches and tags**, then rerun the failed job.

The landing page includes:

- A **Download Android APK** button.
- An **Install landing page** button. Where supported, it invokes the browser PWA install prompt. Otherwise, it displays manual browser instructions.
- A PWA manifest with 192px and 512px PNG icons and a service worker. A PWA install is a shortcut/window for the landing page only.

### APK link contract

`landing/index.html` currently points to:

```text
https://github.com/us837/stk/releases/latest/download/sim-tool-kit.apk
```

For that URL to work, the latest applicable **published** GitHub Release must have an attached asset whose exact filename is `sim-tool-kit.apk`. A draft, a different filename, or an asset uploaded only as an ordinary repository file will not satisfy this URL. If using a tag-specific direct link, use:

```text
https://github.com/us837/stk/releases/download/<release-tag>/sim-tool-kit.apk
```

The APK in `landing/downloads/` is ignored by `.gitignore` (`landing/downloads/*.apk`). It is a local staging copy, not part of the Pages deployment unless explicitly added to Git. Prefer attaching the APK to a GitHub Release and keep the landing-page link matched to that release asset.

## Build and install

The debug build has succeeded. The current debug APK output is:

```text
app/build/outputs/apk/debug/app-debug.apk
```

The project has a Gradle wrapper. On the current laptop, Java was not on the shell PATH, so the successful CLI build used Android Studio’s bundled JDK directly:

```bash
/home/veer/android-studio/jbr/bin/java \
  -classpath gradle/wrapper/gradle-wrapper.jar \
  org.gradle.wrapper.GradleWrapperMain assembleDebug
```

The build log ended with `BUILD SUCCESSFUL`. Gradle emitted deprecation and Java native-access warnings; these did not prevent APK creation. The debug APK is appropriate for installation checks. Public distribution should use a signed release APK created with a persistent signing key; retain that key and its passwords for future app updates.

## Current status and open work

- Android project and landing page are implemented.
- A debug APK was built and copied locally to `landing/downloads/sim-tool-kit.apk`.
- User reports that GitHub Pages is live and an APK has been uploaded to a Release.
- User also reports the landing-page APK click still goes to GitHub 404 after renaming the APK. The remaining check is the published release’s exact tag and attached asset filename, and whether the release is the one selected by `/releases/latest/`. If the direct asset link opens from the Releases page but the landing button does not, use that release’s exact tag-specific URL in `landing/index.html`, push the change, and wait for Pages deployment.
- A previous Pages deployment was blocked by environment protection for branch `stage`; allow that branch in the `github-pages` environment if it blocks again.
- The user reported the `Install landing page` action was not working. The manifest now has correctly sized PNG icons and the button has a manual fallback. These changes need to be present in the deployed Pages version; after publishing, test in a supported browser and hard-refresh/clear site data if an old service-worker copy is being shown.
- No physical Android phone / computer FTP session has been reported as tested yet. Verify install, storage access, start/stop, and a real FTP listing and file transfer on trusted same-Wi-Fi devices.

## Safety and distribution notes

The server exposes writable phone storage to clients that have the fixed credentials and network reachability. Since FTP is unencrypted and credentials are identical on every install, communicate that the app is for trusted local Wi-Fi use. Do not describe the fixed credentials as strong authentication. The user explicitly chose this fixed credential behavior for the initial app.

