package com.fullstackavengers.shuttletracker.dto;

import java.time.LocalTime;

public record ScheduleRequest(
        Long routeId,
        LocalTime departureTime,
        String dayType
) {
}
