#!/bin/bash
# Caddy for Homedroid on Linux, installed as libcaddy.so beside the real binary
# (libcaddy-bin.so). Upstream serves the default site on :8080. When that port is taken on
# this machine (qBittorrent, say), HOMEDROID_WEB_PORT moves it: the config is copied with
# its :8080 site addresses replaced, next to the original so relative imports still resolve.
here="$(dirname "$(readlink -f "$0")")"
real="$here/libcaddy-bin.so"
port="${HOMEDROID_WEB_PORT:-8080}"
[[ "$port" == 8080 || ! "$port" =~ ^[0-9]+$ ]] && exec "$real" "$@"
args=("$@")
for i in "${!args[@]}"; do
  if [[ "${args[$i]}" == --config && -n "${args[$((i + 1))]:-}" ]]; then
    src="${args[$((i + 1))]}"
    dst="$(dirname "$src")/.$(basename "$src").port"
    sed -E "s/:8080([[:space:],{]|\$)/:$port\\1/g" "$src" > "$dst"
    args[$((i + 1))]="$dst"
  fi
done
exec "$real" "${args[@]}"
