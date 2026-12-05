#!/usr/bin/env bash
# Builds the daemons Homedroid for Linux runs, for this machine's CPU, into
#   ${1:-server-linux/build/native}/<abi>/lib<name>.so
# (the same lib<name>.so names the APK uses, so upstream code finds them unchanged).
#
#   libsshd.so           native/sshd (SSH, SFTP, dashboard terminal)
#   libproot.so          termux proot, same version as the APK, built for glibc
#   libproot-loader.so   its loader, which upstream points PROOT_LOADER at
#   libcaddy.so          official Caddy release (web hosting), checksum-verified
#
# Needs: go (1.26+), gcc, make, libtalloc-dev, curl.
set -euo pipefail

PROOT_VERSION="${PROOT_VERSION:-5.1.107.95}"
PROOT_SHA256="${PROOT_SHA256:-f76716a9531c25be6f0bf7eb21003f0ebec3f832085a7fc233c3f475e75e4bf5}"
# Same Caddy as native/build.sh; the APK builds it with a patch for Android, Linux uses the release.
CADDY_VERSION="$(grep -oP 'CADDY_VERSION:-v\K[0-9.]+' "$(dirname "$0")/../../native/build.sh")"

here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/../.." && pwd)"
case "$(uname -m)" in
  x86_64) abi=x86_64 ;;
  aarch64|arm64) abi=arm64 ;;
  *) echo "unsupported CPU: $(uname -m)" >&2; exit 1 ;;
esac
out="${1:-$repo/server-linux/build/native}/$abi"
work="${WORK:-$HOME/.cache/homedroid-native}"
mkdir -p "$out" "$work"

echo "==> sshd"
(cd "$repo/native/sshd" && CGO_ENABLED=0 go build -trimpath -buildvcs=false -ldflags="-s -w" -o "$out/libsshd.so" .)

echo "==> proot $PROOT_VERSION"
cd "$work"
tgz="proot-$PROOT_VERSION.tar.gz"
if [[ ! -f "$tgz" ]] || ! echo "$PROOT_SHA256  $tgz" | sha256sum -c --quiet 2>/dev/null; then
  curl -fsSL --retry 2 -o "$tgz" "https://github.com/termux/proot/archive/v$PROOT_VERSION.tar.gz"
fi
echo "$PROOT_SHA256  $tgz" | sha256sum -c --quiet
rm -rf "proot-build" && mkdir proot-build && tar -xzf "$tgz" -C proot-build --strip-components=1
(
  cd proot-build/src
  # The Android patches in native/patches target bionic and Android's seccomp policy; a
  # glibc host runs stock proot. The loader is kept separate, as on the phone.
  export PROOT_UNBUNDLE_LOADER=/nonexistent
  export CPPFLAGS="-DVERSION=\\\"$PROOT_VERSION\\\""
  make -j"$(nproc)" proot >/dev/null
  strip proot -o "$out/libproot.so"
  cp loader/loader "$out/libproot-loader.so"
  [[ -f loader/loader-m32 ]] && cp loader/loader-m32 "$out/libproot-loader32.so" || true
)
echo "==> caddy $CADDY_VERSION"
case $abi in x86_64) carch=amd64 ;; arm64) carch=arm64 ;; esac
cbase="https://github.com/caddyserver/caddy/releases/download/v$CADDY_VERSION"
ctgz="caddy_${CADDY_VERSION}_linux_${carch}.tar.gz"
curl -fsSL --retry 2 -o "$ctgz" "$cbase/$ctgz"
curl -fsSL --retry 2 -o caddy-checksums.txt "$cbase/caddy_${CADDY_VERSION}_checksums.txt"
grep " $ctgz\$" caddy-checksums.txt | sha512sum -c --quiet
tar -xzf "$ctgz" caddy && mv caddy "$out/libcaddy-bin.so" && rm "$ctgz"
# libcaddy.so is a small wrapper that can move the default :8080 site (HOMEDROID_WEB_PORT).
cp "$here/caddy-wrapper.sh" "$out/libcaddy.so"

# Tailscale and Cloudflare Tunnel: the same versions and Tailscale port-map patch as the APK
# (native/build.sh), built for Linux. SKIP_TUNNELS=1 leaves them out (faster builds).
if [[ "${SKIP_TUNNELS:-}" != 1 ]]; then
  nb="$repo/native/build.sh"
  CLOUDFLARED_VERSION="$(grep -oP 'CLOUDFLARED_VERSION:-\K[^}]+' "$nb")"
  TAILSCALE_VERSION="$(grep -oP 'TAILSCALE_VERSION:-\K[^}]+' "$nb")"
  TAILSCALE_TAGS="$(grep -oP '^TAILSCALE_TAGS\+?="\K[^"]+' "$nb" | tr -d '\n')"
  case $abi in x86_64) goarch=amd64 ;; arm64) goarch=arm64 ;; esac
  fetch() { # url tag dir
    [[ -d "$3/.git" ]] || git clone -q --depth 1 -b "$2" "$1" "$3"
  }
  pins() { # service dir: the security pins upstream applies (native/go-security-deps.txt)
    local deps=()
    while read -r svc dep; do [[ "$svc" == "$1" ]] && deps+=("$dep"); done < "$repo/native/go-security-deps.txt"
    (( ${#deps[@]} )) && (cd "$2" && go get "${deps[@]}") || true
  }
  gob() { # dir pkg name ldflags tags
    echo "==> $3"
    (cd "$1" && GOOS=linux GOARCH=$goarch CGO_ENABLED=0 go build -mod=mod -trimpath -buildvcs=false \
      -tags="${5:-}" -ldflags="-s -w ${4:-}" -o "$out/lib$3.so" "$2")
  }
  fetch https://github.com/cloudflare/cloudflared.git "$CLOUDFLARED_VERSION" "cloudflared-$CLOUDFLARED_VERSION"
  fetch https://github.com/tailscale/tailscale.git "$TAILSCALE_VERSION" "tailscale-$TAILSCALE_VERSION"
  pins cloudflared "$work/cloudflared-$CLOUDFLARED_VERSION"
  pins tailscaled "$work/tailscale-$TAILSCALE_VERSION"
  (cd "tailscale-$TAILSCALE_VERSION" && { git apply --reverse --check "$repo/native/patches/tailscale-local-port-map.patch" 2>/dev/null \
    || git apply "$repo/native/patches/tailscale-local-port-map.patch"; })
  gob "$work/cloudflared-$CLOUDFLARED_VERSION" ./cmd/cloudflared cloudflared "-X main.Version=$CLOUDFLARED_VERSION"
  ts="${TAILSCALE_VERSION#v}"
  gob "$work/tailscale-$TAILSCALE_VERSION" ./cmd/tailscaled tailscaled \
    "-X tailscale.com/version.longStamp=$ts -X tailscale.com/version.shortStamp=$ts" "$TAILSCALE_TAGS"
fi

chmod 755 "$out"/lib*.so
ls -l "$out"
