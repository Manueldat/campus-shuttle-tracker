package com.fullstackavengers.shuttletracker.dto;

public record BusStopDto(
        Long stopId,
        String stopName,
        Double latitude,
        Double longitude
) {
}
