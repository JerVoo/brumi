# Ritmo-server installeren

Alles op één Linux-machine met Docker: de Ritmo-server (meldingen, verkeer, config) met PostgreSQL/PostGIS,
Valhalla (routes) en Photon (zoeken) voor Nederland, België, Luxemburg en Duitsland. Een kleine proxy (Caddy) zet
alles onder één hostnaam:

| Pad | Dienst |
|---|---|
| `/v1/…`, `/admin` | Ritmo-server |
| `/valhalla/…` | Valhalla (`/route`, `/trace_attributes`) |
| `/photon/…` | Photon (`/api`, `/reverse`) |

HTTPS regelt een reverse proxy ervoor (bijvoorbeeld Nginx Proxy Manager). De server geeft via `/v1/config` de
adressen van routering en zoeken door aan de app, dus de app hoeft alleen het adres van de server te kennen
(`RITMO_SERVER_URL`).

## Benodigd

- 8 kernen, 16 GB geheugen, 150 GB schijf (SSD). Het opbouwen van de routegraaf van Duitsland kost het meeste
  geheugen; de zoekindex is ongeveer 25 GB.
- Docker met Compose.

## Installeren

```
cd /opt/ritmo                      # kopie van deze map
mkdir server && cp -r ../server/Dockerfile ../server/build/install server/   # na: ./gradlew -p server installDist
cp .env.example .env               # vul RITMO_DOMAIN en de geheimen in (openssl rand -hex 32)
./fetch-data.sh                    # OSM-extracten voor de routes (~6 GB)
docker compose up -d --build
```

De eerste start duurt lang: Valhalla bouwt de routegraaf (ongeveer een uur) en Photon bouwt de zoekindex uit de
landendumps van GraphHopper (ook ongeveer een uur). Volgen met `docker compose logs -f valhalla photon`.

## Bijwerken

`update-data.sh` haalt nieuwe OSM-gegevens op, bouwt routegraaf en zoekindex naast de huidige en wisselt ze
daarna om, dus de app blijft werken. Eens per week via cron:

```
0 3 * * 0  ritmo  /opt/ritmo/update-data.sh >> /opt/ritmo/update.log 2>&1
```

Een nieuwe versie van de server: `./gradlew -p server installDist`, `build/install` en `Dockerfile` naar
`server/` kopiëren en `docker compose up -d --build server`.

## Privacy

De proxy houdt geen toegangslog bij en de diensten slaan geen routes of zoekvragen op. Zet in de reverse proxy
ervoor ook het toegangslog uit (`access_log off;`), anders staan routes en zoekvragen daar alsnog in. Het
beheerscherm `/admin` hoort alleen vanaf het eigen netwerk bereikbaar te zijn.

## Huidige installatie

Homelab, VM 113 `ritmo` (10.10.20.113), `https://ritmo.homelab.veldhuizenvoortman.nl` via Nginx Proxy Manager.
