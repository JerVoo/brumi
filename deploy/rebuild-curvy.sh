#!/bin/sh
# Rebuilds the graph for curvy routes from the extracts already on the machine, after a change to
# graphhopper/config.yml or curvy.json that needs a new graph (such as a new encoded value).
# The live service stops during the build to stay within memory: curvy routes are away for about an hour and a
# half, so run it at night. When the build fails, the old graph comes back with the old image.
set -eu
cd "$(dirname "$0")"
COMPOSE="docker-compose"
command -v docker-compose >/dev/null 2>&1 || COMPOSE="docker compose"
IMAGE=brumi-graphhopper

echo "$(date -Is) curvy routes: new image"
docker tag "$IMAGE:latest" "$IMAGE:previous"
$COMPOSE build graphhopper

echo "$(date -Is) curvy routes: build"
rm -rf graphhopper/data/next
mkdir -p graphhopper/data/next
# The merged extract does not change: link it instead of merging again.
ln graphhopper/data/region.osm.pbf graphhopper/data/next/region.osm.pbf
$COMPOSE stop graphhopper
if $COMPOSE run --rm --no-deps -e GH_DATA=/data/next -e BUILD_ONLY=1 graphhopper &&
  # The landmarks are prepared last: with them the graph is complete.
  [ -f graphhopper/data/next/graph-cache/landmarks_curvy ]; then
  rm -rf graphhopper/data/graph-cache
  mv graphhopper/data/next/graph-cache graphhopper/data/
  rm -rf graphhopper/data/next
  $COMPOSE up -d --no-deps graphhopper
  echo "$(date -Is) curvy routes: swapped"
else
  echo "$(date -Is) curvy routes: build failed, back to the old graph and image" >&2
  rm -rf graphhopper/data/next
  docker tag "$IMAGE:previous" "$IMAGE:latest"
  $COMPOSE up -d --no-deps graphhopper
  exit 1
fi
