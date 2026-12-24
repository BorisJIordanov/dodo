#!/bin/sh
# Runs several dodo parkings side by side in a Docker Swarm cluster.
# start-cluster.cmd runs this inside a container, so that Windows needs only Docker.
# Elsewhere: sh cluster/cluster.sh start | menu | status | stop | delete
set -eu
cd "$(dirname "$0")/.."

# name:port:copies of dodo
# The ports are also in front/nginx.conf and front/page/overview.js.
PARKINGS="center:8091:2 airport:8092:1 mall:8093:1"

names() {
  for parking in $PARKINGS; do echo "${parking%%:*}"; done
}

# Shows the Docker command before running it, because that is what a class wants to see.
run() {
  printf '\n  $ %s\n' "$*"
  "$@"
}

fail() {
  printf '\n%s\n' "$*" >&2
  exit 1
}

join_cluster() {
  case "$(docker info --format '{{.Swarm.LocalNodeState}}/{{.Swarm.ControlAvailable}}')" in
    active/true) ;;
    inactive/*) run docker swarm init --advertise-addr 127.0.0.1 >/dev/null ;;
    *) fail "This computer already belongs to another Docker cluster that it does not manage.
To leave that cluster: docker swarm leave" ;;
  esac
  docker network inspect dodo-city >/dev/null 2>&1 ||
    run docker network create --driver overlay dodo-city >/dev/null
}

# Builds an image and gives it a name that changes with its content, so the cluster notices new code.
# "localhost" says that it exists only here. The image's name is left in $image.
build() {
  name=$1
  shift
  run docker build --quiet --tag "localhost/dodo-$name:latest" "$@"
  id=$(docker image inspect --format '{{.Id}}' "localhost/dodo-$name:latest" | cut -c 8-19)
  image="localhost/dodo-$name:$id"
  docker tag "localhost/dodo-$name:latest" "$image"
}

# Random, different for every parking, and never written to a file on this computer.
secret() {
  docker secret inspect "$1" >/dev/null 2>&1 && return
  tr -dc 'A-HJ-NP-Za-km-z2-9' </dev/urandom | head -c "$2" | docker secret create "$1" - >/dev/null
}

start() {
  join_cluster
  echo
  echo "Building. The first time it downloads everything and can take several minutes."
  build app .
  export APP_IMAGE="$image"
  build simulator cluster/simulator
  export SIMULATOR_IMAGE="$image"
  build front --build-context dodo=src/main/resources/static cluster/front
  export FRONT_IMAGE="$image"

  run docker stack deploy --detach --resolve-image never --compose-file cluster/front.yml dodo-front
  for parking in $PARKINGS; do
    export PARKING="${parking%%:*}" COPIES="${parking##*:}"
    PORT="${parking#*:}"
    export PORT="${PORT%:*}"
    secret "dodo-$PARKING-jwt-secret" 48
    secret "dodo-$PARKING-db-password" 24
    secret "dodo-$PARKING-admin-password" 14
    run docker stack deploy --detach --resolve-image never --compose-file cluster/parking.yml "dodo-$PARKING"
  done
  wait_until_ready
}

services() {
  docker service ls --filter name=dodo- --format "$1"
}

# "1/2" means that one of two copies works. Ready is when both sides are the same everywhere
# and no old copy is still waiting to be replaced.
is_ready() {
  services '{{.Replicas}}' | awk '{ split($1, n, "/"); if (n[1] != n[2]) waiting = 1 } END { exit waiting }' &&
    ! docker service inspect --format '{{if .UpdateStatus}}{{.UpdateStatus.State}}{{end}}' $(services '{{.ID}}') |
      grep -q updating
}

wait_until_ready() {
  printf '\nWaiting for everything to start'
  tries=0
  until is_ready; do
    tries=$((tries + 1))
    if [ "$tries" -gt 200 ]; then
      status
      fail "Not everything started. The usual reasons are too little memory for Docker (it needs about 4 GB)
and another program on one of the ports 8090 to 8093.
If it is something else, send a picture of this window to Claude."
    fi
    printf .
    sleep 2
  done
  echo " ready."
}

status() {
  run docker service ls --filter name=dodo-
}

container() {
  docker ps --quiet --filter "label=com.docker.swarm.service.name=$1" | head -n 1
}

crash() {
  id=$(container "$1")
  if [ -z "$id" ]; then
    echo "No container of $1 is running at this moment. Try again in a few seconds."
    return
  fi
  run docker kill "$id"
  sleep 1
  run docker service ps "$1" --format 'table {{.Name}}\t{{.CurrentState}}\t{{.Error}}'
}

scale() {
  printf 'How many copies, 1 to 4? '
  read -r copies || return 0
  case "$copies" in
    [1-4]) run docker service scale --detach "dodo-center_app=$copies" ;;
    *) echo "Please type a number from 1 to 4." ;;
  esac
}

passwords() {
  echo
  echo "Staff screens: \"Отвори сайта\" on the overview, then add /console/ to the address."
  echo "Email: admin@dodo.example"
  for name in $(names); do
    id=$(container "dodo-${name}_simulator")
    [ -n "$id" ] && printf '  %-8s password: %s\n' "$name" "$(docker exec "$id" cat /run/secrets/ADMIN_PASSWORD)"
  done
}

stop() {
  # shellcheck disable=SC2046
  run docker stack rm $(names | sed 's/^/dodo-/') dodo-front
  printf '\nWaiting for the containers to stop'
  while [ -n "$(docker ps --all --quiet --filter 'label=com.docker.stack.namespace' --filter name=dodo-)" ]; do
    printf .
    sleep 1
  done
  echo " stopped. The parkings and visits are saved for the next start."
}

delete() {
  stop
  for name in $(names); do
    docker volume inspect "dodo-${name}_data" >/dev/null 2>&1 && run docker volume rm "dodo-${name}_data"
    for secret in jwt-secret db-password admin-password; do
      docker secret inspect "dodo-$name-$secret" >/dev/null 2>&1 && docker secret rm "dodo-$name-$secret" >/dev/null
    done
  done
  echo "Everything saved is deleted."
}

menu() {
  while true; do
    cat <<'MENU'

---------------------------------------------------------------
  Watch http://localhost:8090 while you try these:

  1  Show the cluster
  2  Crash one of the two copies of Център   (nobody notices)
  3  Crash the only copy of Мол              (cars wait, it comes back)
  4  Crash the database of Летище            (nothing is lost)
  5  Run more or fewer copies of Център
  6  Replace the copies of Център one by one (an update without a break)
  7  Show the passwords for the staff screens
  8  Stop everything and keep what is saved
  9  Stop everything and delete what is saved
  0  Close this window, everything keeps running
MENU
    printf '\nType a number and press Enter: '
    read -r choice || return 0
    case "$choice" in
      1) status ;;
      2) crash dodo-center_app ;;
      3) crash dodo-mall_app ;;
      4) crash dodo-airport_db ;;
      5) scale ;;
      6) run docker service update --detach --force --quiet dodo-center_app ;;
      7) passwords ;;
      8) stop; return 0 ;;
      9) delete; return 0 ;;
      0) return 0 ;;
      *) echo "Please type a number from 0 to 9." ;;
    esac
  done
}

case "${1:-}" in
  start | menu | status | stop | delete) "$1" ;;
  *) fail "Usage: sh cluster/cluster.sh start | menu | status | stop | delete" ;;
esac
