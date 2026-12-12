package com.fullstackavengers.shuttletracker.dto;

import java.time.LocalTime;

public record ScheduleDto(
        Long scheduleId,
        Long routeId,
        LocalTime departureTime,
        String dayType
) {
}
