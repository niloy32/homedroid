# Homedroid on Linux: port plan

Goal: run the Homedroid server (dashboard, app installer, supervisor, SSH/SFTP, files) as a
normal Linux service on an x86_64 or ARM64 PC, from this fork, while staying easy to merge
from `upstream` (sudiptacmd/homedroid).

## What the server is made of

| Part | Where | Android coupling |
|---|---|---|
| HTTP server + REST API | `Http.kt`, `Dashboard.kt` | none in `Http.kt`; `Dashboard.kt` takes a `Context` |
| Dashboard UI | `assets/dashboard.html` (single file, no build) | none |
| App catalogue + installer | `Apps.kt`, `apps.json`, `media-stack.sh`, `Oci.kt`, `Tar.kt` | `Context` for assets; `android.system.Os` for symlink/lstat/chmod |
| Alpine userland | `Alpine.kt` (runs apps through `proot`) | bionic linker binds, `ConnectivityManager` for DNS, `ActivityManager` for meminfo |
| Supervisor | `Supervisor.kt`, `Services.kt` | `SystemClock`, `Os.kill`, `/system/bin/sh` |
| SSH/SFTP + terminal | `native/sshd` (Go) | none, builds for linux/amd64 as is |
| Settings, secrets | `Config.kt`, `SecretStore.kt` | `SharedPreferences`, Android Keystore |
| Paths | `Paths.kt` | binaries run from `nativeLibraryDir` as `lib<name>.so` |
| Background service | `ServerService.kt` | foreground `Service`, notifications, wake locks |

Across the server files there are only ~45 Android API call sites, mostly `filesDir`,
`assets.open`, `getSharedPreferences`, `Os.*` and a few `getSystemService` calls. UI files
(`*Activity.kt`, `Dock*`, `MacroPad*`, `MobileUi.kt`, camera) are out of scope.

## Approach: a JVM module plus a small Android shim

Add a Gradle module `:server-linux` (Kotlin/JVM, plain `main()`):

1. **Reuse upstream sources unchanged.** The module compiles a selected list of files straight
   from `app/src/main/java/dev/homedroid/` (sourceSet include list), not copies. Upstream fixes
   then flow in with `git merge upstream/main`.
2. **Shim the few Android types they import** in `server-linux/src/main/kotlin/android/...`:
   `content.Context` (filesDir = `$HOMEDROID_HOME`, assets from the APK `assets/` folder,
   `SharedPreferences` backed by a JSON file), `system.Os`/`ErrnoException`/`OsConstants`
   (java.nio + `ProcessHandle`/`kill`), `os.SystemClock`, and stubs for `PowerManager`,
   `ActivityManager` (from `/proc/meminfo`), `ConnectivityManager` (from `/etc/resolv.conf`).
3. **Linux replacements, chosen by a `Platform` seam** where behaviour really differs:
   - binaries: `Paths.exe(name)` resolves to `$HOMEDROID_HOME/bin/<name>` instead of `lib<name>.so`;
   - Alpine: drop the bionic/linker binds and fake `/proc` files; use the distro's `proot`
     (later optionally `bwrap` for speed); `/bin/sh` instead of `/system/bin/sh`;
   - service lifecycle: `main()` + a systemd unit replace `ServerService` / `BootReceiver`.
   Each upstream edit for the seam is a small, isolated hunk so merges stay cheap.
4. **Build `sshd` for Linux** from `native/sshd` with `GOOS=linux`.

## Phase 1 (core) — done, see [server-linux/README.md](../server-linux/README.md)

- [x] `server-linux` standalone Gradle build, Android shim, `main()`; compiles upstream unchanged
- [x] dashboard served on :8800 with login (password printed on first start)
- [x] Alpine bootstrap via proot; catalogue apps install, start and stop (tested: aria2)
- [x] supervisor restarts with backoff, logs per daemon
- [x] sshd (SSH, SFTP, dashboard terminal, `alpine`) on :8022; Caddy web hosting on :8080
- [x] Files page over `$HOMEDROID_HOME` plus folders listed in `volumes.conf`
- [x] `homedroid.service` systemd unit, `install.sh`
- [x] upstream `*CoreTest` JVM tests run in the new build (220 pass)
- [x] Docker image (`server-linux/Dockerfile`, `docker-compose.yml`): multi-stage build, runs
      as uid 1000, data in a volume, host networking

Deviation from the first plan: instead of a `Platform` seam inside upstream files, the
Android-only absolute paths are recreated on the host (`/system/bin/*`, `/system/xbin`) by
`install.sh`, so no upstream file is edited at all.

Dropped on Linux: IPCam, Desktop webcam, Dock mode, Wi-Fi repeater, Cloudflare solver
(WebView), MediaCodec FFmpeg, text-to-speech, self-update, widgets, app lock.

## Phase 2

- [x] Dashboard wording: `src/main/dashboard-linux.js` is appended to the upstream dashboard at
      build time ("this computer" instead of "this phone", no "Android" label, no battery card
      without a battery, the real web port)
- [x] Databases page: upstream `Databases.kt` unchanged, on an `android.database.sqlite` stand-in
      over sqlite-jdbc
- [x] Tailscale and Cloudflare Tunnel built in `build-native.sh` (same versions and port-map
      patch as the APK)
- [x] mDNS (cluster discovery, network scan): `android.net.nsd` on JmDNS (needs host networking)
- [x] Secrets encrypted: an "AndroidKeyStore" JCA provider with AES keys in `$HOMEDROID_HOME/keystore`
- [x] Addresses skip Docker/VM bridges; `HOMEDROID_HOST_IP` for mapped-port containers; CPU
      package temperature on PCs (`Device.kt` is a Linux copy of upstream's)
- [x] `HOMEDROID_WEB_PORT` moves the default web site off 8080 (libcaddy.so wrapper)
- [ ] Local AI: a Linux llama.cpp runtime bundle (upstream downloads an Android build)
- [ ] OCI image apps (Immich, Jellyfin images) tested through proot
- [ ] Test the systemd install and an ARM64 machine (Raspberry Pi)
- [ ] PT-BR wording in the overlay (it only rewrites English text)

## Dev environment (this PC)

- WSL distro `Ubuntu-Homedroid` (Ubuntu 24.04), disk at `S:\WSL\Ubuntu\ext4.vhdx`, user `dev`
  with passwordless sudo, systemd on. Docker Engine runs inside this distro, so images and
  volumes live in the same S: disk. Nothing installed on C:.
- Repo: `S:\code base\homedroid\src` (fork `niloy32/homedroid`, remote `upstream` = original).
