# Homedroid for Linux

The Homedroid server (dashboard, app installer, supervisor, SSH/SFTP, files, web hosting)
running natively on a Linux PC instead of an Android phone. It compiles the **unchanged**
upstream server code from `app/src/main/java/dev/homedroid/` against small Linux stand-ins
for the Android APIs it uses, so `git merge upstream/main` keeps working.

Status: phase 1 of [docs/linux-port.md](../docs/linux-port.md). Tested on Ubuntu 24.04 (x86_64).

## Run in Docker

Needs only Docker (with Compose and buildx). From the repository root:

```sh
git clone https://github.com/niloy32/homedroid && cd homedroid
docker compose -f server-linux/docker-compose.yml up -d --build
docker compose -f server-linux/docker-compose.yml logs -f    # first start prints the password
docker exec homedroid homedroid-server --show-password       # print it again
echo 'new-password' | docker exec -i homedroid homedroid-server --set-password
docker compose -f server-linux/docker-compose.yml down       # stop (data is kept)
```

The image builds everything inside Docker (server, sshd, proot, Caddy), so the host needs no
JDK, Go or `/system/bin` links. Data lives in the `homedroid-data` volume at `/data`. The
container uses host networking so apps installed from the dashboard can open their own
ports; see the comments in [docker-compose.yml](docker-compose.yml) for fixed port mappings
and for mounting extra folders for **Files**.

### On another machine over SSH

From a checkout of this fork, with SSH key login to a Linux machine that has git and Docker:

```sh
server-linux/deploy-ssh.sh user@laptop            # clone or update, build, start
server-linux/deploy-ssh.sh user@laptop --status   # container state, password, addresses
```

`--ship` builds the image on this machine and sends it, so the remote needs no buildx and no
RAM for a Gradle build. `--ports` uses [docker-compose.ports.yml](docker-compose.ports.yml)
(mapped ports instead of host networking) for when a port is taken there, e.g. qBittorrent on
8080: `HOMEDROID_WEB_PORT=8088 server-linux/deploy-ssh.sh user@laptop --ship --ports`.

## Install without Docker

Needs a JDK 21, Go 1.26+, gcc, make, libtalloc-dev, mksh and curl. On Debian/Ubuntu:

```sh
sudo apt install openjdk-21-jdk-headless gcc make libtalloc-dev mksh curl
# Go 1.26+ from https://go.dev/dl/ if your distro's is older
git clone https://github.com/niloy32/homedroid && cd homedroid
server-linux/install.sh              # for your user; run with: homedroid-server
server-linux/install.sh --system     # or as a systemd service (data in /var/lib/homedroid)
```

On first start the dashboard password is printed. Open `http://<this machine>:8800`.

```sh
homedroid-server --show-password     # print it again
homedroid-server --set-password      # read a new one from stdin
```

Data lives in `$HOMEDROID_HOME` (default `~/.local/share/homedroid`): `files/` is the
phone's app storage (Alpine, apps, home folder, `www/`), `native/<abi>/` the daemons.

To show extra disks in **Files** (like a phone's SD card), list them in
`$HOMEDROID_HOME/volumes.conf`, one `Label=/path` per line.

## What works

| Works | Notes |
|---|---|
| Web dashboard and login on :8800 | the same `dashboard.html` the APK serves |
| Apps from the catalogue (Alpine packages, scripts) | in Alpine 3.24 under proot, as on the phone |
| Supervisor: start, stop, restart with backoff, logs | |
| SSH and SFTP on :8022, dashboard terminal, `alpine` | public-key login; shell is mksh |
| Web hosting (Caddy) on :8080 | official Caddy release; `HOMEDROID_WEB_PORT=8088` moves it when 8080 is taken |
| Files, Domains, Dynamic DNS, Firewall, network tools, Wake on LAN, MCP, Mail | |
| Databases page | upstream `Databases.kt` on sqlite-jdbc |
| Tailscale and Cloudflare Tunnel | built from the APK's pinned versions |
| Cluster (:8801) and network scan | mDNS discovery through JmDNS (Docker: host networking) |
| Encrypted secrets | AES-GCM, keys in `$HOMEDROID_HOME/keystore` (back that folder up with the data) |
| Live vitals | CPU, RAM, disk, network, CPU temperature and battery from /proc and /sys |
| Upstream `*CoreTest` unit tests | 220 run in this build: `gw -p server-linux test` |

The dashboard is the APK's, with a small script appended at build time
(`src/main/dashboard-linux.js`): "this computer" instead of "this phone", no Android label, and
no battery card on machines without a battery.

**Not on Linux** (phone hardware or Android-only APIs): IPCam, desktop webcam, Dock mode,
Wi-Fi repeater, Cloudflare solver (WebView), MediaCodec FFmpeg, text-to-speech, self-update
(use `git pull` and `install.sh`), widgets, app lock.

**Not yet**: local AI runtime (upstream downloads an Android llama.cpp; cloud AI providers
work), OCI-image apps tested end to end (Immich, images through proot), PT-BR wording in the
Linux overlay.

## How it works

- `build.gradle.kts` compiles upstream sources minus [excluded-upstream.txt](excluded-upstream.txt)
  (phone UI and hardware). It needs only a JDK, not the Android SDK.
- `src/main/kotlin/android/...` are minimal Linux versions of the Android classes upstream
  imports: `Context` (folders, assets, preferences as JSON files), `Service`/`Intent` (run
  in-process by `ServiceHost`), `Os` (java.nio), `Handler`/`Looper`, `ConnectivityManager`
  (/proc/net), notifications (log lines), and so on.
- `src/main/kotlin/dev/homedroid/LinuxStandIns.kt` replaces the excluded classes the server
  still calls (camera, Wi-Fi repeater, updater...) with "not available on Linux" versions.
- `scripts/build-native.sh` builds `sshd` (native/sshd), the same termux proot version as the
  APK, and fetches Caddy, under the APK's `lib<name>.so` names.
- Upstream runs `/system/bin/sh`, `rm`, `env`, `setsid`, `true` by absolute path and puts
  `/system/bin:/system/xbin` on PATH. `install.sh` links those to the host's tools (`sh` to
  mksh, `/system/xbin` to `/usr/bin`).

Development: `gw -p server-linux installDist` builds into `server-linux/build/install`, where
`gw` is `java -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain`
run from the repo root (or `./gradlew` on a checkout with LF line endings).
