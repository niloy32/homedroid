#!/usr/bin/env bash
# Builds and installs Homedroid for Linux.
#
#   server-linux/install.sh            build, install for this user, run with: homedroid-server
#   server-linux/install.sh --system   also install a systemd service (data in /var/lib/homedroid)
#
# Needs: JDK 21, go 1.26+, gcc, make, libtalloc-dev, mksh, curl, sudo (for /system links).
#   Debian/Ubuntu: sudo apt install openjdk-21-jdk-headless golang gcc make libtalloc-dev mksh curl
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/.." && pwd)"
system=false
[[ "${1:-}" == "--system" ]] && system=true

if $system; then
  data=/var/lib/homedroid
  prefix=/opt/homedroid
else
  data="${HOMEDROID_HOME:-$HOME/.local/share/homedroid}"
  prefix="$HOME/.local/opt/homedroid"
fi

echo "==> Building the server"
# java + the wrapper jar directly: works even when gradlew was checked out with CRLF endings.
(cd "$repo" && java -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain \
  -p server-linux installDist --console=plain -q)

echo "==> Building sshd and proot"
bash "$here/scripts/build-native.sh" "$repo/server-linux/build/native"

echo "==> Installing to $prefix (data in $data)"
sudo_if() { if $system; then sudo "$@"; else "$@"; fi; }
sudo_if mkdir -p "$prefix" "$data/native"
sudo_if rm -rf "$prefix/lib" "$prefix/bin"
sudo_if cp -r "$repo/server-linux/build/install/homedroid-server/." "$prefix/"
sudo_if cp -r "$repo/server-linux/build/native/." "$data/native/"

# Upstream runs a few Android system tools by absolute path, and gives daemons and SSH shells
# PATH=<bin>:/system/bin:/system/xbin. Recreate that layout from the host's tools:
#   /system/bin/sh -> mksh (Android's shell; the SSH startup file uses its syntax)
#   /system/bin/{rm,env,setsid,true} -> host tools
#   /system/xbin -> /usr/bin, so SSH shells find the usual commands
echo "==> Linking /system/bin and /system/xbin to the host tools"
command -v mksh >/dev/null || { echo "mksh is missing: install it (apt install mksh)" >&2; exit 1; }
sudo mkdir -p /system/bin
sudo ln -sfn "$(type -P mksh)" /system/bin/sh
for t in rm env setsid true; do
  src="$(type -P "$t" || true)"
  [[ -n "$src" ]] && sudo ln -sfn "$src" "/system/bin/$t"
done
[[ -e /system/xbin ]] || sudo ln -s /usr/bin /system/xbin

if $system; then
  id homedroid >/dev/null 2>&1 || sudo useradd --system --home-dir "$data" --shell /usr/sbin/nologin homedroid
  sudo chown -R homedroid:homedroid "$data"
  sudo install -m644 "$here/homedroid.service" /etc/systemd/system/homedroid.service
  sudo systemctl daemon-reload
  sudo systemctl enable --now homedroid
  echo "Started: systemctl status homedroid   (logs: journalctl -u homedroid -f)"
else
  mkdir -p "$HOME/.local/bin"
  cat > "$HOME/.local/bin/homedroid-server" <<SH
#!/bin/sh
export HOMEDROID_HOME="$data"
exec "$prefix/bin/homedroid-server" "\$@"
SH
  chmod 755 "$HOME/.local/bin/homedroid-server"
  echo "Installed. Run: homedroid-server   (make sure ~/.local/bin is on your PATH)"
fi
echo "Dashboard: http://<this machine>:8800  — the login password is printed on first start."
