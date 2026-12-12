package com.fullstackavengers.shuttletracker.controller;

import com.fullstackavengers.shuttletracker.dto.CreateIncidentRequest;
import com.fullstackavengers.shuttletracker.dto.IncidentAlertDto;
import com.fullstackavengers.shuttletracker.dto.ShiftResponseDto;
import com.fullstackavengers.shuttletracker.dto.ShuttleBusDto;
import com.fullstackavengers.shuttletracker.dto.StartShiftRequest;
import com.fullstackavengers.shuttletracker.dto.UpdateCrowdingRequest;
import com.fullstackavengers.shuttletracker.service.TrackingAndAlertService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/driver")
public class DriverOperationsController {

    private final TrackingAndAlertService trackingAndAlertService;

    public DriverOperationsController(TrackingAndAlertService trackingAndAlertService) {
        this.trackingAndAlertService = trackingAndAlertService;
    }

    @GetMapping("/shifts/current")
    public ResponseEntity<ShiftResponseDto> getCurrentShift(Authentication authentication) {
        return trackingAndAlertService.getCurrentActiveShift(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/options")
    public TrackingAndAlertService.DriverOptionsDto getDriverOptions() {
        return trackingAndAlertService.getDriverOptions();
    }

    @GetMapping("/buses")
    public List<ShuttleBusDto> getAvailableBuses() {
        return trackingAndAlertService.getAvailableBuses();
    }

    @PostMapping("/shifts/start")
    public ResponseEntity<ShiftResponseDto> startShift(@RequestBody StartShiftRequest request,
                                                       Authentication authentication) {
        ShiftResponseDto started = trackingAndAlertService.startShift(authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(started);
    }

    @PatchMapping("/shifts/{id}/crowding")
    public ShiftResponseDto updateCrowding(@PathVariable Long id,
                                           @RequestBody UpdateCrowdingRequest request,
                                           Authentication authentication) {
        return trackingAndAlertService.updateCrowding(id, authentication.getName(), request);
    }

    @PostMapping("/shifts/{id}/end")
    public ShiftResponseDto endShift(@PathVariable Long id, Authentication authentication) {
        return trackingAndAlertService.endShift(id, authentication.getName());
    }

    @PostMapping("/incidents")
    public ResponseEntity<IncidentAlertDto> reportIncident(@RequestBody CreateIncidentRequest request,
                                                           Authentication authentication) {
        IncidentAlertDto created = trackingAndAlertService.reportDriverIncident(authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
