package com.fullstackavengers.shuttletracker.dto;

import com.fullstackavengers.shuttletracker.model.CrowdingLevel;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;

import java.time.LocalDateTime;

public record ShiftResponseDto(
        Long shiftId,
        Long driverId,
        String driverUsername,
        String driverFullName,
        Long routeId,
        String routeCode,
        String routeName,
        Long busId,
        String busCode,
        String plateNumber,
        CrowdingLevel crowdingLevel,
        ShiftStatus status,
        LocalDateTime startTime,
        LocalDateTime endTime
) {
}
