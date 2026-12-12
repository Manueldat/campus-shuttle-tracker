package com.fullstackavengers.shuttletracker.dto;

public record StartShiftRequest(
        Long routeId,
        Long busId
) {
}
