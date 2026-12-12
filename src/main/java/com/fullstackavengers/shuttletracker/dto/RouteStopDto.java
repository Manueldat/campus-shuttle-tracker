package com.fullstackavengers.shuttletracker.dto;

public record RouteStopDto(
        Long id,
        Long stopId,
        String stopName,
        Double latitude,
        Double longitude,
        Integer stopSequence,
        Integer avgTravelMins
) {
}
