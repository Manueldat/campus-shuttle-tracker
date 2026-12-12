package com.fullstackavengers.shuttletracker.dto;

import java.util.List;

public record RouteSummaryDto(
        Long routeId,
        String routeCode,
        String routeName,
        String colorHex,
        String polylineGeojson,
        boolean active,
        List<RouteStopDto> stops,
        List<ScheduleDto> schedules
) {
}
