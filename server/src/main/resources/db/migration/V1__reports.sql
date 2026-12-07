-- Reports from drivers, cameras from open data. No trips, routes or positions of drivers are stored.
CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE reports (
    id            TEXT PRIMARY KEY,
    type          TEXT        NOT NULL,
    subtype       TEXT,
    geom          GEOGRAPHY(POINT, 4326) NOT NULL,
    heading       DOUBLE PRECISION,
    created_at    TIMESTAMPTZ NOT NULL,
    expires_at    TIMESTAMPTZ NOT NULL,
    confirmations INT         NOT NULL DEFAULT 0,
    denials       INT         NOT NULL DEFAULT 0,
    device_key    TEXT        NOT NULL,
    source        TEXT        NOT NULL DEFAULT 'user'
);
CREATE INDEX reports_geom ON reports USING GIST (geom);
CREATE INDEX reports_expires ON reports (expires_at);
CREATE INDEX reports_device ON reports (device_key, created_at);

-- One vote ("staat er nog" / "niet meer gezien") per device per report; removed with the report.
CREATE TABLE report_votes (
    report_id  TEXT NOT NULL REFERENCES reports (id) ON DELETE CASCADE,
    device_key TEXT NOT NULL,
    PRIMARY KEY (report_id, device_key)
);

-- Trust per (hashed) device: confirmed reports raise it, denied reports lower it.
CREATE TABLE device_trust (
    device_key TEXT PRIMARY KEY,
    score      INT         NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE speed_cameras (
    id         TEXT PRIMARY KEY,
    geom       GEOGRAPHY(POINT, 4326) NOT NULL,
    heading    DOUBLE PRECISION,
    limit_kmh  INT,
    kind       TEXT NOT NULL,
    source     TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX speed_cameras_geom ON speed_cameras USING GIST (geom);
