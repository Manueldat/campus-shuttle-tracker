package com.fullstackavengers.shuttletracker.dto;

import com.fullstackavengers.shuttletracker.model.IncidentType;

public record CreateIncidentRequest(
        Long routeId,
        Long busId,
        IncidentType incidentType,
        String title,
        String remarks
) {
}
