#!/bin/sh
# Weekly refresh of routing (Valhalla, GraphHopper) and search (Photon) data from OpenStreetMap.
# Both are built next to the live data and swapped in afterwards, so the app keeps working during the build.
# The builds run one after the other to stay within the memory of the machine.
set -eu
cd "$(dirname "$0")"
COMPOSE="docker-compose"
command -v docker-compose >/dev/null 2>&1 || COMPOSE="docker compose"

echo "$(date -Is) routing: download"
rm -rf valhalla/next && mkdir -p valhalla/next
for c in netherlands belgium luxembourg germany; do
  curl -sSfL -o "valhalla/next/$c-latest.osm.pbf" "https://download.geofabrik.de/europe/$c-latest.osm.pbf"
done
echo "$(date -Is) routing: build"
docker run --rm -v "$PWD/valhalla/next:/custom_files" \
  -e serve_tiles=False -e build_admins=True -e build_time_zones=True -e build_elevation=False -e build_transit=False \
  ghcr.io/valhalla/valhalla-scripted:latest
if [ -f valhalla/next/valhalla_tiles.tar ]; then
  $COMPOSE stop valhalla
  rm -rf valhalla/old && mv valhalla/custom_files valhalla/old && mv valhalla/next valhalla/custom_files
  $COMPOSE start valhalla
  rm -rf valhalla/old
  echo "$(date -Is) routing: swapped"
else
  echo "$(date -Is) routing: build failed, keeping the old tiles" >&2
fi

echo "$(date -Is) curvy routes: build"
# Built in graphhopper/data/next (/data/next in the container) from the fresh extracts, then swapped in.
rm -rf graphhopper/data/next
$COMPOSE run --rm --no-deps -e GH_DATA=/data/next -e BUILD_ONLY=1 graphhopper
if [ -d graphhopper/data/next/graph-cache ]; then
  $COMPOSE stop graphhopper
  rm -rf graphhopper/data/graph-cache graphhopper/data/region.osm.pbf
  mv graphhopper/data/next/region.osm.pbf graphhopper/data/next/graph-cache graphhopper/data/
  $COMPOSE start graphhopper
  rm -rf graphhopper/data/next
  echo "$(date -Is) curvy routes: swapped"
else
  echo "$(date -Is) curvy routes: build failed, keeping the old graph" >&2
fi

echo "$(date -Is) search: build"
rm -rf photon/next
$COMPOSE run --rm -e PHOTON_HOME=/photon/next -e BUILD_ONLY=1 photon
if [ -d photon/next/photon_data ]; then
  $COMPOSE stop photon
  rm -rf photon/old_data && mv photon/photon_data photon/old_data && mv photon/next/photon_data photon/photon_data
  $COMPOSE start photon
  rm -rf photon/old_data photon/next
  echo "$(date -Is) search: swapped"
else
  echo "$(date -Is) search: build failed, keeping the old index" >&2
fi
