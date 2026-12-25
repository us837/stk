# STK2 — WiFi FTP Server for Android + Verified Phone Backup

**Execution Plan (separate from `stk.txt`)**

| Field | Value |
|---|---|
| Version | 1.0 |
| Date | 2026-12-21 |
| Owner | You |
| Status | Ready to execute |
| Companion document | `stk.txt` (concepts, protocol theory, lessons from today) |
| Cost | ₹0 |
| Primary outcome | An Android app that serves phone storage over FTP on Wi‑Fi, plus a laptop-side script that produces a verified zip backup |

---

## 0. The pitch (one paragraph)

Build a small Android app that starts an FTP server on the phone, shows `ftp://<phone-ip>:<port>` on screen, and lets any FTP client on the same Wi‑Fi browse, download, and upload files. Then run a laptop-side client that walks the whole FTP tree, verifies every file against the server's reported size, resumes partial transfers, excludes corrupt files, and packs the result into a single zip. This is the exact chain we exercised today with commercial apps: network discovery → port discovery → FTP login → recursive listing → download → verification → zip. Your app replaces the commercial app; the script replaces the manual commands I ran.

**Why this project is excellent for learning:** it touches sockets, a real text protocol, Android permissions, scoped storage, foreground services, OEM battery behaviour, concurrency, file integrity, and compression — with no cloud, no paid APIs, and no server to rent.

---

## 1. Definition of Done (final deliverables)

The project is complete when all of the following exist and pass:

- [ ] Android Studio project `WifiFtpServer` that builds and installs on your Xiaomi phone
- [ ] App starts an FTP server on a non-root port (default `2221`) and shows `ftp://10.122.229.183:2221`
- [ ] Laptop can connect with `curl`, File Manager, or FileZilla using `admin` / `secret`
- [ ] `LIST`, `CWD`, `RETR` (download) and `STOR` (upload) all verified
- [ ] Server survives screen lock for at least 15 minutes (foreground service + notification)
- [ ] Settings: username, password, port, root folder, anonymous toggle
- [ ] `backup_phone.py` on the laptop produces `~/PhoneBackup/demo/phone-backup.zip`
- [ ] Every file in the zip matches the phone's reported size; `7z t` reports "Everything is Ok"
- [ ] A short `README.md` in the project root with build + run + test instructions
- [ ] FTP server turned OFF on the phone after final verification

**Explicit non-goals for v1:** FTPS/SFTP, web UI, cloud sync, background auto-start on boot, restoring WhatsApp chats from encrypted `.crypt14` files.

---

## 2. Repository / folder layout

```
WifiFtpServer/
├── app/
│   ├── build.gradle
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/example/wifitftpserver/
│       │   ├── MainActivity.java
│       │   ├── FtpServerWrapper.java
│       │   ├── FtpForegroundService.java
│       │   ├── SettingsActivity.java
│       │   └── NetworkUtils.java
│       └── res/layout/
│           ├── activity_main.xml
│           └── activity_settings.xml
├── gradle/
├── settings.gradle
├── README.md
└── tools/
    └── backup_phone.py          # copy this to the laptop to run
```

Keep the laptop script in `tools/` inside the project so the client and server versions stay together.

---

## 3. Prerequisites (one-time, 30 minutes)

- [ ] Android Studio (latest stable, free)
- [ ] JDK 17 (bundled with Android Studio)
- [ ] Android SDK 34 installed
- [ ] A USB cable for the first install (or sideload the APK)
- [ ] Your phone and laptop on the **same non-guest Wi‑Fi**
- [ ] Python 3 on the laptop (already present: Python 3.13)
- [ ] `curl` and `7z` on the laptop (both already present)
- [ ] On the phone: Settings → Battery → disable optimization for the app; enable auto-start (MIUI)

Baseline network facts from today (re-verify, do not assume):

```
Laptop : 10.122.229.178/24 on wlp1s0
Gateway: 10.122.229.61
Phone  : 10.122.229.183   (MAC ba:82:59:4b:07:d0 — randomized, normal)
Old server ports observed: 2221 (Medha app), 8304 (EX File Explorer), 43609 (HTTP 403)
```

---

## 4. Phase 0 — Reproduce the baseline (30 min)

**Gate:** you can discover the phone and open its existing FTP server before writing any code.

```bash
# 1. Confirm subnet
ip -br addr show

# 2. Ping sweep
seq 1 254 | xargs -P 64 -I{} sh -c 'ping -c 1 -W 1 10.122.229.{} >/dev/null 2>&1'
ip neigh show dev wlp1s0 | grep -E 'REACHABLE|DELAY|STALE'

# 3. Port discovery on the phone IP
IP=10.122.229.183
for p in 21 22 80 443 2121 2221 8021 8304 43609; do
  timeout 1 bash -c "echo > /dev/tcp/$IP/$p" 2>/dev/null && echo "OPEN $p"
done

# 4. Confirm FTP access
curl -sS ftp://$IP:8304/
```

- [ ] Phone found by ping
- [ ] FTP port identified
- [ ] Root listing received via curl

If this fails, fix the network before starting Phase 1. Most failures are guest Wi‑Fi / AP isolation.

---

## 5. Phase 1 — Project skeleton + dependency (1 hour)

```bash
# Create project in Android Studio: Empty Views Activity
# Package: com.example.wififtpserver
# Language: Java
# Min SDK: 24
```

`app/build.gradle`:

```gradle
dependencies {
    implementation 'org.apache.ftpserver:ftpserver-core:1.2.0'
    implementation 'androidx.appcompat:appcompat:1.7.0'
    // Optional SLF4J binding (pick ONE if you see "no provider" warnings):
    // implementation 'org.slf4j:slf4j-android:1.7.36'
}
```

- [ ] Project builds with `./gradlew assembleDebug`
- [ ] APK installs and launches on the phone
- [ ] App shows a "Hello" screen

**Gate:** MINA dependency resolves without duplicate-class errors.

---

## 6. Phase 2 — FTP engine wrapper (2 hours)

Create `FtpServerWrapper.java`. This is the only class that talks to MINA.

```java
package com.example.wififtpserver;

import org.apache.ftpserver.FtpServer;
import org.apache.ftpserver.FtpServerFactory;
import org.apache.ftpserver.Authority;
import org.apache.ftpserver.listener.ListenerFactory;
import org.apache.ftpserver.usermanager.UserManager;
import org.apache.ftpserver.usermanager.PropertiesUserManagerFactory;
import org.apache.ftpserver.usermanager.impl.BaseUser;
import org.apache.ftpserver.usermanager.impl.WritePermission;
import org.apache.ftpserver.usermanager.impl.ConcurrentLoginPermission;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class FtpServerWrapper {
    private FtpServer server;
    private boolean running;
    private final int port;
    private final File filesDir;

    public FtpServerWrapper(int port, File filesDir) {
        this.port = port;
        this.filesDir = filesDir;
    }

    public void start(String rootPath) throws Exception {
        if (running) return;

        PropertiesUserManagerFactory umf = new PropertiesUserManagerFactory();
        umf.setFile(new File(filesDir, "ftp-users.properties"));
        UserManager users = umf.createUserManager();

        BaseUser user = new BaseUser();
        user.setName("admin");
        user.setPassword("secret");
        user.setHomeDirectory(rootPath);
        user.setEnabled(true);

        List<Authority> authorities = new ArrayList<>();
        authorities.add(new WritePermission());
        authorities.add(new ConcurrentLoginPermission(3, 0));
        user.setAuthorities(authorities);
        users.save(user);

        FtpServerFactory factory = new FtpServerFactory();
        factory.setUserManager(users);

        ListenerFactory listener = new ListenerFactory();
        listener.setPort(port);
        listener.setBindAddress("0.0.0.0");
        factory.addListener("default", listener.createListener());

        server = factory.createServer();
        server.start();
        running = true;
    }

    public void stop() {
        if (server != null) { server.stop(); server = null; }
        running = false;
    }

    public boolean isRunning() { return running; }
    public int getPort() { return port; }
}
```

- [ ] Class compiles
- [ ] `isRunning()` exists (the pasted draft omitted it)
- [ ] User properties file path is inside `getFilesDir()`

**Gate:** MINA starts without exception when called from a test Activity.

---

## 7. Phase 3 — Permissions + storage root (2 hours)

`AndroidManifest.xml`:

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE"
    android:maxSdkVersion="32" />
<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE"
    android:maxSdkVersion="32" />
<uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE"
    tools:ignore="ScopedStorage" />

<application ...>
    <service android:name=".FtpForegroundService"
        android:exported="false"
        android:foregroundServiceType="dataSync" />
</application>
```

**Storage strategy decision:**

| Android version | Strategy |
|---|---|
| ≤ 10 | `READ/WRITE_EXTERNAL_STORAGE` runtime permission, root = `Environment.getExternalStorageDirectory()` |
| 11+ | `MANAGE_EXTERNAL_STORAGE` — send user to `ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`, then same root path |
| Alternative (advanced) | `ACTION_OPEN_DOCUMENT_TREE` + SAF virtual filesystem (later phase, not v1) |

- [ ] Permission flow tested on your actual Android version
- [ ] Root path resolves to a readable directory
- [ ] Denied-permission path shows a clear message, does not crash

**Gate:** app can list `/sdcard` from Java before MINA starts.

---

## 8. Phase 4 — Foreground service (2 hours)

Create `FtpForegroundService.java`:

- Extends `Service`
- Actions: `start`, `stop`
- `onCreate`/`onStartCommand`: create `NotificationChannel` (`ftp_channel`, `IMPORTANCE_LOW`) on API 26+
- Show notification: "FTP Server running — tap to stop"
- `startForeground(1, notification)` **before** starting MINA
- Hold one static `FtpServerWrapper`
- `onDestroy()` → `ftp.stop()`
- Return `START_STICKY`

- [ ] Notification appears
- [ ] Server starts from service, not Activity
- [ ] App can be backgrounded without server dying
- [ ] Stop action kills server and removes notification

**Gate:** 15-minute screen-lock survival test passes (Phase 10).

---

## 9. Phase 5 — UI + URL display (1 hour)

`activity_main.xml`: status TextView, URL TextView, Start/Stop Button, Settings Button.

`MainActivity.java` responsibilities:

1. On click → check `MANAGE_EXTERNAL_STORAGE` (API 30+) or request legacy storage permissions.
2. In `onRequestPermissionsResult` / after settings return → `startForegroundService(...)`.
3. Display `ftp://<getLocalIpAddress()>:2221`.
4. Copy-to-clipboard on long-press of URL.
5. Settings screen writes port/user/password to `SharedPreferences`; service reads them.

`NetworkUtils.getLocalIpAddress()`: iterate `NetworkInterface.getNetworkInterfaces()`, skip loopback/down, return first `Inet4Address`.

**Critical fix vs. the pasted draft:** do **not** start the server immediately after `requestPermissions()`; it is asynchronous. Start it in the callback or after the settings activity returns.

- [ ] URL shows a real `10.x.x.x` / `192.168.x.x` address, not `127.0.0.1`
- [ ] Button text toggles START / STOP correctly
- [ ] Settings persist across app restart

---

## 10. Phase 6 — Connectivity tests (1 hour)

From the laptop, in this order:

```bash
IP=<phone-ip-from-app>
PORT=2221

# 1. Reachability
ping -c 2 $IP

# 2. TCP connect
timeout 1 bash -c "echo > /dev/tcp/$IP/$PORT" && echo OPEN

# 3. FTP login + listing
curl -sS ftp://$IP:$PORT/

# 4. Directory with spaces (URL-encode the space)
curl -sS "ftp://$IP:$PORT/WhatsApp%20Business/"

# 5. Download one file, verify size
curl -sS -O ftp://$IP:$PORT/DCIM/Camera/IMG_20261214_005459.jpg
ls -l IMG_20261214_005459.jpg
```

- [ ] `USER admin` / `PASS secret` accepted (check MINA logs via logcat)
- [ ] Listing matches phone contents
- [ ] Upload works: `curl -T test.txt ftp://$IP:$PORT/Download/`
- [ ] Size of downloaded file matches listing

**Gate:** all five commands pass.

---

## 11. Phase 7 — Laptop backup automation (2 hours)

Copy `tools/backup_phone.py` (full source in `stk.txt`, section 9) to the laptop.

```bash
python3 tools/backup_phone.py 10.122.229.183 2221
# produces ~/PhoneBackup/demo/phone-backup.zip
```

Requirements:

- [ ] Recursive walk using `nlst`
- [ ] `SIZE` captured for every remote file
- [ ] Serial downloads with max 4 retries and exponential backoff
- [ ] `REST` resume for partial files, with fallback to full restart
- [ ] Files whose final size ≠ remote size are quarantined, never zipped
- [ ] Zip written with `ZIP_DEFLATED, compresslevel=1`
- [ ] Final print: total files, zipped files, failed list

Verification:

```bash
7z t ~/PhoneBackup/demo/phone-backup.zip
7z l -ba ~/PhoneBackup/demo/phone-backup.zip | wc -l
```

**Gate:** integrity check passes and no file in the archive fails its size check.

**Lesson carried over:** parallel workers caused 666/2,848 failures today. Keep the script serial, or add a configurable `--workers` flag capped at 2 once you prove your own MINA server handles it.

---

## 12. Phase 8 — Hardening (half day, optional but recommended)

| Item | Action | Acceptance |
|---|---|---|
| FTPS | Configure MINA `SslConfiguration` with a self-signed cert in app keystore | `ftps://` connection works |
| Auth | Replace hardcoded `admin/secret` with SharedPreferences + hashed password | No plaintext password in source |
| Anonymous | Add toggle; use `anonymous` user only when explicitly enabled | Off by default |
| Connection limits | Tune `ConcurrentLoginPermission` and idle timeout | No crash with 3 clients |
| Passive ports | Configure listener passive port range | Transfers work on strict LAN |
| Logging | Log start/stop, client IP, errors to a file in `filesDir` | Log readable from UI |
| URL sharing | Clipboard + QR code | QR scans to correct URL |

---

## 13. Phase 9 — Polish (2 hours)

- Copy URL button
- QR code of URL
- Transfer speed indicator (bytes/second in the service)
- Dark theme
- "About" screen explaining FTP is unencrypted
- README with screenshots and test commands

---

## 14. Test plan (execute in order)

| # | Case | Steps | Expected |
|---|---|---|---|
| T1 | Fresh install | Install APK, open app | Permission prompt, no crash |
| T2 | Permission denied | Deny storage | Clear error message, server not started |
| T3 | Permission granted | Grant all-files access | Server starts, URL shown |
| T4 | curl listing | `curl -sS ftp://IP:PORT/` | Root listing returned |
| T5 | Browse nested | `curl .../WhatsApp%20Business/` | Listing works with spaces |
| T6 | Download | `curl -O .../file.jpg` | Size matches listing |
| T7 | Upload | `curl -T file ftp://.../Download/` | File appears on phone |
| T8 | Wrong password | Connect with bad password | 530 login incorrect |
| T9 | Screen lock | Lock 15 min, then connect | Server still alive |
| T10 | App killed by OEM | MIUI battery settings off | Still alive |
| T11 | Port change | Change port in settings, restart | New URL, new port open |
| T12 | Two clients | Connect laptop + second device | Both work (or graceful limit) |
| T13 | Backup script | Run `backup_phone.py` | Zip produced |
| T14 | Zip integrity | `7z t` | "Everything is Ok" |
| T15 | Server off | Press Stop | Port closed |

Record pass/fail in the README or a `TEST_LOG.md`.

---

## 15. Risk register

| Risk | Probability | Impact | Mitigation |
|---|---|---|---|
| AP isolation on Wi‑Fi | Medium | Blocks all testing | Use phone hotspot; verify with ping first |
| OEM kills service | High | Server stops | Foreground service + battery whitelist + auto-start |
| Scoped storage blocks root | High | No files visible | `MANAGE_EXTERNAL_STORAGE` on 11+ |
| Port changes between runs | Medium | Client cannot connect | Re-scan; show port in UI; settings default 2221 |
| Passive ports blocked | Medium | Listing works, transfers hang | Configure passive port range |
| Parallel downloads overwhelm server | High | Partial/corrupt files | Serial client + SIZE verification |
| Plaintext credentials | Medium | Security on shared Wi‑Fi | Home network only; FTPS in Phase 8; turn off when done |
| Encrypted WhatsApp DBs | Certain | Misleading "incomplete backup" | Document as non-goal in README |

---

## 16. Timeline

| Phase | Duration | Gate |
|---|---|---|
| 0 — Baseline discovery | 30 min | Phone + port found |
| 1 — Skeleton | 1 h | APK runs |
| 2 — MINA wrapper | 2 h | Server starts in test Activity |
| 3 — Permissions/root | 2 h | Can list /sdcard |
| 4 — Foreground service | 2 h | Notification + survives background |
| 5 — UI + settings | 1 h | URL displayed, settings persist |
| 6 — Connectivity tests | 1 h | T1–T8 pass |
| 7 — Backup script | 2 h | Verified zip produced |
| 8 — Hardening | 4 h | FTPS / auth / logging (optional) |
| 9 — Polish | 2 h | README + QR + clipboard |

**Total core (Phases 0–7): ~11.5 hours.** With hardening/polish: ~17.5 hours.

---

## 17. Command cheat sheet

```bash
# Network
ip -br addr show
seq 1 254 | xargs -P 64 -I{} sh -c 'ping -c 1 -W 1 10.122.229.{} >/dev/null 2>&1'
ip neigh show dev wlp1s0

# Port check
timeout 1 bash -c "echo > /dev/tcp/10.122.229.183/2221" && echo OPEN

# FTP
curl -sS ftp://10.122.229.183:2221/
curl -O ftp://10.122.229.183:2221/DCIM/Camera/IMG_20261214_005459.jpg
curl -T file.txt ftp://10.122.229.183:2221/Download/

# Backup + verify
python3 tools/backup_phone.py 10.122.229.183 2221
7z t ~/PhoneBackup/demo/phone-backup.zip

# Android build
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat | grep -i ftp
```

---

## 18. Final acceptance checklist

- [ ] Every gate in Phases 0–7 passed
- [ ] All 15 test cases passed and logged
- [ ] `phone-backup.zip` integrity verified
- [ ] README written
- [ ] FTP server stopped on the phone
- [ ] `stk.txt` kept as the theory reference; this file kept as the execution reference

---

## 19. Notes tying back to today's session

- Today's zip: `~/PhoneBackup/demo/phone-backup.zip`, 611 MiB, 2,181 files, 281 folders, `7z t` = OK.
- Phone total: 2,848 files. 667 were missing (WhatsApp internals, `.crypt14` databases, one 2.7 GB movie).
- Failures were caused by 3 parallel FTP connections, not by missing files. Serial access worked.
- The FTP port changed from `2221` to `8304` when a different app was used. Your app must display its port, and the client must accept it as an argument.
- No file was deleted from the phone at any point.

**End of execution plan.**
