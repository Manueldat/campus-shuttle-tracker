package com.fullstackavengers.shuttletracker.dto;

import com.fullstackavengers.shuttletracker.model.CrowdingLevel;

public record UpdateCrowdingRequest(
        CrowdingLevel crowdingLevel
) {
}
