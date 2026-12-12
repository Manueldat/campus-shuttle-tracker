package com.fullstackavengers.shuttletracker.dto;

import java.util.List;

public record RouteUpsertRequest(
        String routeCode,
        String routeName,
        String colorHex,
        String polylineGeojson,
        Boolean active,
        List<RouteStopInput> stops
) {
}
