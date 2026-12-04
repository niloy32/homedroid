#!/bin/sh
# Copies the daemons from the image into the data volume (upstream runs them from
# $HOMEDROID_HOME/native/<abi>), then starts the server. Arguments pass through, so
#   docker exec -it homedroid homedroid-server --show-password
# and `docker run ... --set-password` work as on a normal install.
set -e
case "$(uname -m)" in
  x86_64) abi=x86_64 ;;
  aarch64|arm64) abi=arm64 ;;
  *) abi="$(uname -m)" ;;
esac
src=/opt/homedroid/native/$abi
dst=$HOMEDROID_HOME/native/$abi
mkdir -p "$dst"
for f in "$src"/*.so; do
  t="$dst/$(basename "$f")"
  cmp -s "$f" "$t" 2>/dev/null || cp -f "$f" "$t"
done
exec /opt/homedroid/bin/homedroid-server "$@"
