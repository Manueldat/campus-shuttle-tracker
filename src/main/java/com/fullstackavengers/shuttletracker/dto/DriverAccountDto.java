package com.fullstackavengers.shuttletracker.dto;

import com.fullstackavengers.shuttletracker.model.Role;

public record DriverAccountDto(
        Long userId,
        String username,
        String fullName,
        Role role,
        boolean active
) {
}
