package com.fullstackavengers.shuttletracker.dto;

import com.fullstackavengers.shuttletracker.model.CrowdingLevel;

import java.time.LocalDateTime;

public record ShuttleBusDto(
        Long busId,
        String plateNumber,
        String busCode,
        Double currentLat,
        Double currentLng,
        Double avgSpeedKmh,
        CrowdingLevel crowdingLevel,
        LocalDateTime lastUpdatedAt
) {
}
