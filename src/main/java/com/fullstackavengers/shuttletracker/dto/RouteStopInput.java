package com.fullstackavengers.shuttletracker.dto;

public record RouteStopInput(
        Long stopId,
        Integer stopSequence,
        Integer avgTravelMins
) {
}
