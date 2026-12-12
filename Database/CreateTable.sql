CREATE TABLE users (
    user_id       BIGSERIAL PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name     VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('ROLE_DRIVER', 'ROLE_ADMIN')),
    active        BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE routes (
    route_id         BIGSERIAL PRIMARY KEY,
    route_code       VARCHAR(20)  NOT NULL UNIQUE,
    route_name       VARCHAR(120) NOT NULL,
    color_hex        VARCHAR(10)  NOT NULL DEFAULT '#198754',
    polyline_geojson TEXT,
    active           BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE bus_stops (
    stop_id    BIGSERIAL PRIMARY KEY,
    stop_name  VARCHAR(120)     NOT NULL,
    latitude   DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude  DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    created_at TIMESTAMP        NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE route_stops (
    id              BIGSERIAL PRIMARY KEY,
    route_id        BIGINT NOT NULL REFERENCES routes(route_id) ON DELETE CASCADE,
    stop_id         BIGINT NOT NULL REFERENCES bus_stops(stop_id) ON DELETE CASCADE,
    stop_sequence   INT    NOT NULL CHECK (stop_sequence > 0),
    avg_travel_mins INT    NOT NULL DEFAULT 3 CHECK (avg_travel_mins >= 0),
    UNIQUE (route_id, stop_sequence)
);

CREATE TABLE schedules (
    schedule_id    BIGSERIAL PRIMARY KEY,
    route_id       BIGINT      NOT NULL REFERENCES routes(route_id) ON DELETE CASCADE,
    departure_time TIME        NOT NULL,
    day_type       VARCHAR(20) NOT NULL DEFAULT 'WEEKDAY'
);

CREATE TABLE shuttle_buses (
    bus_id          BIGSERIAL PRIMARY KEY,
    plate_number    VARCHAR(20)      NOT NULL UNIQUE,
    bus_code        VARCHAR(20)      NOT NULL UNIQUE,
    current_lat     DOUBLE PRECISION DEFAULT 0,
    current_lng     DOUBLE PRECISION DEFAULT 0,
    avg_speed_kmh   DOUBLE PRECISION NOT NULL DEFAULT 20.0,
    crowding_level  VARCHAR(15)      NOT NULL DEFAULT 'LOW'
                    CHECK (crowding_level IN ('LOW', 'MODERATE', 'FULL')),
    last_updated_at TIMESTAMP
);

CREATE TABLE shifts (
    shift_id   BIGSERIAL PRIMARY KEY,
    driver_id  BIGINT      NOT NULL REFERENCES users(user_id),
    route_id   BIGINT      NOT NULL REFERENCES routes(route_id),
    bus_id     BIGINT      NOT NULL REFERENCES shuttle_buses(bus_id),
    start_time TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    end_time   TIMESTAMP,
    status     VARCHAR(15) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'ENDED'))
);

CREATE TABLE incident_alerts (
    alert_id      BIGSERIAL PRIMARY KEY,
    reported_by   BIGINT       NOT NULL REFERENCES users(user_id),
    route_id      BIGINT       REFERENCES routes(route_id) ON DELETE SET NULL,
    bus_id        BIGINT       REFERENCES shuttle_buses(bus_id) ON DELETE SET NULL,
    incident_type VARCHAR(25)  NOT NULL
                  CHECK (incident_type IN ('TRAFFIC_JAM', 'BREAKDOWN', 'DETOUR', 'CAMPUS_NOTICE')),
    title         VARCHAR(150) NOT NULL,
    remarks       TEXT,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at   TIMESTAMP
);

CREATE TABLE stop_lookup_logs (
    log_id           BIGSERIAL PRIMARY KEY,
    stop_id          BIGINT    NOT NULL REFERENCES bus_stops(stop_id) ON DELETE CASCADE,
    lookup_timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_route_stops_route ON route_stops(route_id, stop_sequence);
CREATE INDEX idx_shifts_status     ON shifts(status);
CREATE INDEX idx_alerts_active     ON incident_alerts(active, route_id);
