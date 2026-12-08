#!/bin/sh
# Downloads the OpenStreetMap extracts for routing (Geofabrik). Valhalla builds its tiles from them on the
# first start; to refresh: run this again, delete valhalla/custom_files/valhalla_tiles* and restart valhalla.
set -eu
cd "$(dirname "$0")/valhalla/custom_files"
for c in netherlands belgium luxembourg germany; do
  curl -sSfL -o "$c-latest.osm.pbf.part" "https://download.geofabrik.de/europe/$c-latest.osm.pbf"
  mv "$c-latest.osm.pbf.part" "$c-latest.osm.pbf"
done
