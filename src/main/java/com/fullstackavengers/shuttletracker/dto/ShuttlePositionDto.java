package com.fullstackavengers.shuttletracker.dto;

import com.fullstackavengers.shuttletracker.model.CrowdingLevel;

public record ShuttlePositionDto(
        Long busId,
        String busCode,
        Long routeId,
        String routeCode,
        Double lat,
        Double lng,
        CrowdingLevel crowdingLevel,
        String status
) {
}
