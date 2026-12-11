#!/bin/sh
# First start: merge the extracts and build the graph (an hour or more); later starts load the graph.
# Set GH_DATA to build somewhere else (update-data.sh builds next to the live graph).
set -eu
DATA="${GH_DATA:-/data}"
mkdir -p "$DATA"
if [ ! -f "$DATA/region.osm.pbf" ]; then
  echo "graphhopper: merging extracts"
  osmium merge --overwrite -o "$DATA/region.osm.pbf.part" -f pbf /pbf/*.osm.pbf
  mv "$DATA/region.osm.pbf.part" "$DATA/region.osm.pbf"
fi
cd /app
if [ "${BUILD_ONLY:-0}" = "1" ]; then
  exec java $JAVA_OPTS -Ddw.graphhopper.datareader.file="$DATA/region.osm.pbf" \
    -Ddw.graphhopper.graph.location="$DATA/graph-cache" -jar graphhopper.jar import config.yml
fi
exec java $JAVA_OPTS -Ddw.graphhopper.datareader.file="$DATA/region.osm.pbf" \
  -Ddw.graphhopper.graph.location="$DATA/graph-cache" -jar graphhopper.jar server config.yml
