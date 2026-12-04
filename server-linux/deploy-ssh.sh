#!/usr/bin/env bash
# Deploys Homedroid for Linux in Docker to another machine over SSH.
#
#   server-linux/deploy-ssh.sh user@laptop            first install or update
#   server-linux/deploy-ssh.sh user@laptop --status   show the container, ports and password
#
# The remote machine needs Linux with git and Docker (Compose v2 + buildx) and a user in the
# docker group. Everything is built there from this fork; nothing is copied from here.
# Env: HOMEDROID_REPO (default this fork), HOMEDROID_BRANCH (default linux-port),
#      HOMEDROID_DIR (remote checkout, default ~/homedroid).
set -euo pipefail

target="${1:?usage: deploy-ssh.sh user@host [--status]}"
mode="${2:-deploy}"
repo="${HOMEDROID_REPO:-https://github.com/niloy32/homedroid.git}"
branch="${HOMEDROID_BRANCH:-linux-port}"
dir="${HOMEDROID_DIR:-\$HOME/homedroid}"

ssh -o ConnectTimeout=10 "$target" bash -s -- "$repo" "$branch" "$dir" "$mode" <<'REMOTE'
set -euo pipefail
repo="$1"; branch="$2"; dir="$(eval echo "$3")"; mode="$4"
compose() { docker compose -f "$dir/server-linux/docker-compose.yml" "$@"; }

status() {
  docker ps --filter name=homedroid --format 'container: {{.Names}}  {{.Status}}'
  echo "password:  $(docker exec homedroid homedroid-server --show-password 2>/dev/null | tail -1)"
  ip="$(hostname -I 2>/dev/null | awk '{print $1}')"
  echo "dashboard: http://${ip:-<laptop>}:8800   SSH/SFTP: port 8022   web: port 8080"
}
[ "$mode" = "--status" ] && { status; exit; }

echo "==> Checking $(hostname)"
command -v git >/dev/null || { echo "git is missing: sudo apt install git" >&2; exit 1; }
command -v docker >/dev/null || { echo "Docker is missing: https://docs.docker.com/engine/install/" >&2; exit 1; }
docker info >/dev/null 2>&1 || { echo "Cannot talk to Docker: add your user to the docker group (sudo usermod -aG docker \$USER, then log in again)" >&2; exit 1; }
docker compose version >/dev/null 2>&1 || { echo "Docker Compose v2 is missing (docker-compose-plugin or docker-compose-v2)" >&2; exit 1; }

echo "==> Fetching $branch into $dir"
if [ -d "$dir/.git" ]; then
  git -C "$dir" fetch -q origin "$branch"
  git -C "$dir" checkout -q "$branch"
  git -C "$dir" reset -q --hard "origin/$branch"
else
  git clone -q -b "$branch" "$repo" "$dir"
fi
git -C "$dir" log --oneline -1

echo "==> Building and starting (first build takes a few minutes)"
compose up -d --build
for _ in $(seq 60); do   # wait for the dashboard port, so the server has created its password
  (exec 3<>/dev/tcp/127.0.0.1/8800) 2>/dev/null && break
  sleep 2
done
echo
status
REMOTE
