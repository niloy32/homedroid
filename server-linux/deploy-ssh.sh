#!/usr/bin/env bash
# Deploys Homedroid for Linux in Docker to another machine over SSH.
#
#   server-linux/deploy-ssh.sh user@laptop [options]
#
#   --ship     build the image here and send it (no build tools or buildx needed there,
#              and the remote's RAM is spared a Gradle build)
#   --ports    mapped ports instead of host networking (docker-compose.ports.yml); set
#              HOMEDROID_WEB_PORT=8088 etc. when a port is taken on the remote
#   --status   only show the container, password and addresses
#
#   HOMEDROID_MEMORY=2g   RAM cap for the container (Homedroid and all its apps)
#   HOMEDROID_MEDIA_DIR=/mnt/HDD   media drive on the remote, mounted at /mnt/media inside
#
# The remote needs Linux with git and Docker (Compose v2; buildx unless --ship) and a user in
# the docker group. Env: HOMEDROID_REPO (default this fork), HOMEDROID_BRANCH (default
# linux-port), HOMEDROID_DIR (remote checkout, default ~/homedroid), HOMEDROID_*_PORT.
set -euo pipefail

target="${1:?usage: deploy-ssh.sh user@host [--ship] [--ports] [--status]}"; shift
ship=false; ports=false; status=false
for a in "$@"; do
  case "$a" in
    --ship) ship=true ;; --ports) ports=true ;; --status) status=true ;;
    *) echo "unknown option $a" >&2; exit 2 ;;
  esac
done
repo="${HOMEDROID_REPO:-https://github.com/niloy32/homedroid.git}"
branch="${HOMEDROID_BRANCH:-linux-port}"
dir="${HOMEDROID_DIR:-\$HOME/homedroid}"
here="$(cd "$(dirname "$0")" && pwd)"
compose_file=docker-compose.yml; $ports && compose_file=docker-compose.ports.yml
ssh_() { ssh -o ConnectTimeout=10 "$target" "$@"; }

if $ship && ! $status; then
  echo "==> Building the image here"
  docker compose -f "$here/docker-compose.yml" build -q
  echo "==> Sending it to $target"
  docker save homedroid-server:latest | gzip -1 | ssh_ 'gunzip | docker load -q'
fi

ssh_ env HOMEDROID_DASHBOARD_PORT="${HOMEDROID_DASHBOARD_PORT:-8800}" \
  HOMEDROID_CLUSTER_PORT="${HOMEDROID_CLUSTER_PORT:-8801}" \
  HOMEDROID_SSH_PORT="${HOMEDROID_SSH_PORT:-8022}" \
  HOMEDROID_WEB_PORT="${HOMEDROID_WEB_PORT:-8080}" \
  HOMEDROID_MEMORY="${HOMEDROID_MEMORY:-0}" \
  HOMEDROID_HOST_IP="${HOMEDROID_HOST_IP:-}" \
  HOMEDROID_MEDIA_DIR="${HOMEDROID_MEDIA_DIR:-}" \
  bash -s -- "$repo" "$branch" "$dir" "$compose_file" "$ship" "$status" <<'REMOTE'
set -euo pipefail
repo="$1"; branch="$2"; dir="$(eval echo "$3")"; file="$4"; ship="$5"; only_status="$6"
compose() { docker compose -f "$dir/server-linux/$file" "$@"; }

status() {
  docker ps --filter name=homedroid --format 'container: {{.Names}}  {{.Status}}'
  echo "password:  $(docker exec homedroid homedroid-server --show-password 2>/dev/null | tail -1)"
  ip="$(hostname -I 2>/dev/null | awk '{print $1}')"
  echo "dashboard: http://${ip:-<host>}:$HOMEDROID_DASHBOARD_PORT   SSH/SFTP: port $HOMEDROID_SSH_PORT   web: port $HOMEDROID_WEB_PORT"
}
[ "$only_status" = true ] && { status; exit; }

echo "==> Checking $(hostname)"
command -v git >/dev/null || { echo "git is missing: sudo apt install git" >&2; exit 1; }
command -v docker >/dev/null || { echo "Docker is missing: https://docs.docker.com/engine/install/" >&2; exit 1; }
docker info >/dev/null 2>&1 || { echo "Cannot talk to Docker: add your user to the docker group (sudo usermod -aG docker \$USER, then log in again)" >&2; exit 1; }
docker compose version >/dev/null 2>&1 || { echo "Docker Compose v2 is missing (docker-compose-plugin or docker-compose-v2)" >&2; exit 1; }
if [ "$ship" != true ] && ! docker buildx version >/dev/null 2>&1; then
  echo "docker buildx is missing: install it (sudo apt install docker-buildx) or deploy with --ship" >&2; exit 1
fi

echo "==> Fetching $branch into $dir"
if [ -d "$dir/.git" ]; then
  git -C "$dir" fetch -q origin "$branch"
  git -C "$dir" checkout -q "$branch"
  git -C "$dir" reset -q --hard "origin/$branch"
else
  git clone -q -b "$branch" "$repo" "$dir"
fi
git -C "$dir" log --oneline -1

# Settings for compose, kept so a manual `docker compose up` later uses the same ones.
cat > "$dir/server-linux/.env" <<ENV
HOMEDROID_WEB_PORT=$HOMEDROID_WEB_PORT
HOMEDROID_MEMORY=$HOMEDROID_MEMORY
HOMEDROID_HOST_IP=$HOMEDROID_HOST_IP
HOMEDROID_MEDIA_DIR=$HOMEDROID_MEDIA_DIR
HOMEDROID_DASHBOARD_PORT=$HOMEDROID_DASHBOARD_PORT
HOMEDROID_CLUSTER_PORT=$HOMEDROID_CLUSTER_PORT
HOMEDROID_SSH_PORT=$HOMEDROID_SSH_PORT
ENV
echo "settings: web port $HOMEDROID_WEB_PORT, memory limit ${HOMEDROID_MEMORY/#0/none}"

if [ "$ship" = true ]; then
  echo "==> Starting"
  compose up -d --no-build
else
  echo "==> Building and starting (first build takes a few minutes)"
  compose up -d --build
fi
# Wait until the server answers inside the container (it has created its password by then).
# Not the published port: Docker opens that before the server is up.
for _ in $(seq 60); do
  docker exec homedroid curl -s -o /dev/null -m 2 http://127.0.0.1:8800/ 2>/dev/null && break
  sleep 2
done
echo
status
REMOTE
