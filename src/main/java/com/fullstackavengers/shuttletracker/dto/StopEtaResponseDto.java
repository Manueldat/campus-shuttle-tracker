package com.fullstackavengers.shuttletracker.dto;

import com.fullstackavengers.shuttletracker.model.CrowdingLevel;

public record StopEtaResponseDto(
        Long busId,
        String busCode,
        Long routeId,
        String routeCode,
        String routeName,
        int etaMinutes,
        String etaDisplay,
        CrowdingLevel crowdingLevel,
        boolean delayWarning,
        double distanceKm
) {
}
