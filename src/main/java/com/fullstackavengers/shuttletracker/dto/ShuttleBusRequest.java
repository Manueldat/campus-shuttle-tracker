package com.fullstackavengers.shuttletracker.dto;

import com.fullstackavengers.shuttletracker.model.CrowdingLevel;

public record ShuttleBusRequest(
        String plateNumber,
        String busCode,
        Double currentLat,
        Double currentLng,
        Double avgSpeedKmh,
        CrowdingLevel crowdingLevel
) {
}
