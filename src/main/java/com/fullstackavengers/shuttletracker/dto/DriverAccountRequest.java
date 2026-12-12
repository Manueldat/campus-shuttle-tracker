package com.fullstackavengers.shuttletracker.dto;

public record DriverAccountRequest(
        String username,
        String password,
        String fullName,
        Boolean active
) {
}
