#!/bin/sh
# Builds the search index once from the GraphHopper country dumps, then serves it.
# PHOTON_HOME is where dumps and photon_data live; BUILD_ONLY=1 builds and exits (used by update-data.sh).
set -eu
HOME_DIR="${PHOTON_HOME:-/photon}"
mkdir -p "$HOME_DIR"
cd "$HOME_DIR"
JAR="/photon/photon-$PHOTON_VERSION.jar"
[ -f "$JAR" ] || curl -sSfL -o "$JAR" "https://github.com/komoot/photon/releases/download/$PHOTON_VERSION/photon-$PHOTON_VERSION.jar"

if [ ! -d photon_data ]; then
  rm -rf import
  for c in $PHOTON_COUNTRIES; do
    [ -f "$c.jsonl.zst" ] || curl -sSfL -o "$c.jsonl.zst" \
      "https://download1.graphhopper.com/public/europe/$c/photon-dump-$c-1.0-latest.jsonl.zst"
  done
  # One stream: header and country list from the first dump, then the places of every dump.
  # The dumps are sorted by country and each holds one country, so the stream stays sorted.
  first=1
  for c in $PHOTON_COUNTRIES; do
    if [ $first = 1 ]; then zstd -dc "$c.jsonl.zst"; first=0
    else zstd -dc "$c.jsonl.zst" | grep -v -e '^{"type":"NominatimDumpFile"' -e '^{"type":"CountryInfo"'
    fi
  done | java $JAVA_OPTS -jar "$JAR" import -import-file - -languages "$PHOTON_LANGUAGES" \
    -data-dir "$HOME_DIR/import" -j "${PHOTON_THREADS:-2}"
  mv import/photon_data photon_data && rmdir import
fi

[ "${BUILD_ONLY:-0}" = 1 ] && exit 0
exec java $JAVA_OPTS -jar "$JAR" serve -data-dir "$HOME_DIR" -listen-ip 0.0.0.0 -languages "$PHOTON_LANGUAGES"
