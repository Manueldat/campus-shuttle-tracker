package com.fullstackavengers.shuttletracker.dto;

import com.fullstackavengers.shuttletracker.model.IncidentType;

import java.time.LocalDateTime;

public record IncidentAlertDto(
        Long alertId,
        Long routeId,
        String routeCode,
        Long busId,
        String busCode,
        IncidentType incidentType,
        String title,
        String remarks,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt
) {
}
