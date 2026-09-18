#!/usr/bin/env bash
# Recreate kaiwu_dev as habench gate runner (preserves gitee.com bind).
#
# Adds:
#   - /home/inspur/src/github.com  (habench + siblings)
#   - /var/run/docker.sock         (L1 Testcontainers / compose from inside)
#
# Usage (on host with docker):
#   ./scripts/gate/recreate-runner.sh
#   ./scripts/gate/recreate-runner.sh --dry-run
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
CID_OR_NAME="${GATE_RUNNER_ID:-8dee81fb2586}"
DRY=0
for a in "$@"; do
  case "$a" in
    --dry-run) DRY=1 ;;
    -h|--help)
      sed -n '2,16p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
  esac
done

need() { command -v "$1" >/dev/null || { echo "missing: $1" >&2; exit 1; }; }
need docker

if ! docker inspect "$CID_OR_NAME" >/dev/null 2>&1; then
  echo "container not found: $CID_OR_NAME" >&2
  exit 1
fi

IMAGE="$(docker inspect -f '{{.Config.Image}}' "$CID_OR_NAME")"
NAME="$(docker inspect -f '{{.Name}}' "$CID_OR_NAME" | sed 's#^/##')"
OLD_GITEE="$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/home/inspur/src/gitee.com"}}{{.Source}}{{end}}{{end}}' "$CID_OR_NAME")"
GITEE_SRC="${OLD_GITEE:-/home/blackhole/project/go/src/gitee.com}"
GITHUB_SRC="/home/blackhole/project/go/src/github.com"

[[ -d "$GITEE_SRC" ]] || { echo "gitee bind source missing: $GITEE_SRC" >&2; exit 1; }
[[ -d "$GITHUB_SRC/benchmark" ]] || { echo "benchmark repo missing: $GITHUB_SRC/benchmark" >&2; exit 1; }

echo "Image:       $IMAGE"
echo "Name:        $NAME"
echo "gitee bind:  $GITEE_SRC -> /home/inspur/src/gitee.com"
echo "github bind: $GITHUB_SRC -> /home/inspur/src/github.com"
echo "docker.sock: /var/run/docker.sock"

if [[ "$DRY" -eq 1 ]]; then
  echo "(dry-run) not recreating"
  exit 0
fi

BACKUP="${NAME}.pre-gate.$(date +%Y%m%d%H%M%S)"
echo "Stopping $NAME ..."
docker stop "$NAME" >/dev/null
echo "Renaming $NAME -> $BACKUP"
docker rename "$NAME" "$BACKUP"

echo "Creating $NAME ..."
docker run -d \
  --name "$NAME" \
  --restart unless-stopped \
  -e TZ=Asia/Shanghai \
  -e GOPATH=/home/inspur/ \
  -e GO111MODULE=off \
  -v "${GITEE_SRC}:/home/inspur/src/gitee.com" \
  -v "${GITHUB_SRC}:/home/inspur/src/github.com" \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -w /home/inspur/src/github.com/benchmark \
  "$IMAGE" \
  /bin/bash -c 'sleep infinity'

echo "New id: $(docker inspect -f '{{.Id}}' "$NAME" | cut -c1-12)"
echo "Old container kept as: $BACKUP (docker rm $BACKUP when satisfied)"
echo "Next: ./scripts/gate/bootstrap-runner.sh"
