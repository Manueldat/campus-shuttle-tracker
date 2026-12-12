package com.fullstackavengers.shuttletracker.dto;

public record BusStopRequest(
        String stopName,
        Double latitude,
        Double longitude
) {
}
