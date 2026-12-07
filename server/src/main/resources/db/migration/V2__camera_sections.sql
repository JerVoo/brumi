-- Average speed checks: the end of the section (the start is geom).
ALTER TABLE speed_cameras ADD COLUMN end_geom GEOGRAPHY(POINT, 4326);
