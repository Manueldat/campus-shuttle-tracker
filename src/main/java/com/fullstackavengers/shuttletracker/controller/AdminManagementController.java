package com.fullstackavengers.shuttletracker.controller;

import com.fullstackavengers.shuttletracker.dto.BusStopDto;
import com.fullstackavengers.shuttletracker.dto.BusStopRequest;
import com.fullstackavengers.shuttletracker.dto.CreateIncidentRequest;
import com.fullstackavengers.shuttletracker.dto.DriverAccountDto;
import com.fullstackavengers.shuttletracker.dto.DriverAccountRequest;
import com.fullstackavengers.shuttletracker.dto.IncidentAlertDto;
import com.fullstackavengers.shuttletracker.dto.RouteSummaryDto;
import com.fullstackavengers.shuttletracker.dto.RouteUpsertRequest;
import com.fullstackavengers.shuttletracker.dto.ScheduleDto;
import com.fullstackavengers.shuttletracker.dto.ScheduleRequest;
import com.fullstackavengers.shuttletracker.dto.ShuttleBusDto;
import com.fullstackavengers.shuttletracker.dto.ShuttleBusRequest;
import com.fullstackavengers.shuttletracker.dto.SimulatorToggleResponse;
import com.fullstackavengers.shuttletracker.service.RouteManagementService;
import com.fullstackavengers.shuttletracker.service.TrackingAndAlertService;
import com.fullstackavengers.shuttletracker.simulator.MockGpsSimulatorService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminManagementController {

    private final RouteManagementService routeManagementService;
    private final TrackingAndAlertService trackingAndAlertService;
    private final MockGpsSimulatorService mockGpsSimulatorService;

    public AdminManagementController(RouteManagementService routeManagementService,
                                     TrackingAndAlertService trackingAndAlertService,
                                     MockGpsSimulatorService mockGpsSimulatorService) {
        this.routeManagementService = routeManagementService;
        this.trackingAndAlertService = trackingAndAlertService;
        this.mockGpsSimulatorService = mockGpsSimulatorService;
    }

    // ==================== ROUTES ====================

    @GetMapping("/routes")
    public List<RouteSummaryDto> getAllRoutes() {
        return routeManagementService.getAllRoutes();
    }

    @PostMapping("/routes")
    public ResponseEntity<RouteSummaryDto> createRoute(@RequestBody RouteUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(routeManagementService.createRoute(request));
    }

    @PutMapping("/routes/{id}")
    public RouteSummaryDto updateRoute(@PathVariable Long id, @RequestBody RouteUpsertRequest request) {
        return routeManagementService.updateRoute(id, request);
    }

    @DeleteMapping("/routes/{id}")
    public ResponseEntity<Void> deleteRoute(@PathVariable Long id) {
        routeManagementService.deleteRoute(id);
        return ResponseEntity.noContent().build();
    }

    // ==================== BUS STOPS ====================

    @GetMapping("/stops")
    public List<BusStopDto> getAllStops() {
        return routeManagementService.getAllStops();
    }

    @PostMapping("/stops")
    public ResponseEntity<BusStopDto> createStop(@RequestBody BusStopRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(routeManagementService.createStop(request));
    }

    @PutMapping("/stops/{id}")
    public BusStopDto updateStop(@PathVariable Long id, @RequestBody BusStopRequest request) {
        return routeManagementService.updateStop(id, request);
    }

    @DeleteMapping("/stops/{id}")
    public ResponseEntity<Void> deleteStop(@PathVariable Long id) {
        routeManagementService.deleteStop(id);
        return ResponseEntity.noContent().build();
    }

    // ==================== SHUTTLE BUSES ====================

    @GetMapping("/buses")
    public List<ShuttleBusDto> getAllBuses() {
        return routeManagementService.getAllBuses();
    }

    @PostMapping("/buses")
    public ResponseEntity<ShuttleBusDto> createBus(@RequestBody ShuttleBusRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(routeManagementService.createBus(request));
    }

    @PutMapping("/buses/{id}")
    public ShuttleBusDto updateBus(@PathVariable Long id, @RequestBody ShuttleBusRequest request) {
        return routeManagementService.updateBus(id, request);
    }

    @DeleteMapping("/buses/{id}")
    public ResponseEntity<Void> deleteBus(@PathVariable Long id) {
        routeManagementService.deleteBus(id);
        return ResponseEntity.noContent().build();
    }

    // ==================== SCHEDULES ====================

    @GetMapping("/schedules")
    public List<ScheduleDto> getAllSchedules() {
        return routeManagementService.getAllSchedules();
    }

    @PostMapping("/schedules")
    public ResponseEntity<ScheduleDto> createSchedule(@RequestBody ScheduleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(routeManagementService.createSchedule(request));
    }

    @PutMapping("/schedules/{id}")
    public ScheduleDto updateSchedule(@PathVariable Long id, @RequestBody ScheduleRequest request) {
        return routeManagementService.updateSchedule(id, request);
    }

    @DeleteMapping("/schedules/{id}")
    public ResponseEntity<Void> deleteSchedule(@PathVariable Long id) {
        routeManagementService.deleteSchedule(id);
        return ResponseEntity.noContent().build();
    }

    // ==================== DRIVERS ====================

    @GetMapping("/drivers")
    public List<DriverAccountDto> getAllDrivers() {
        return routeManagementService.getAllDrivers();
    }

    @PostMapping("/drivers")
    public ResponseEntity<DriverAccountDto> createDriver(@RequestBody DriverAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(routeManagementService.createDriver(request));
    }

    @PutMapping("/drivers/{id}")
    public DriverAccountDto updateDriver(@PathVariable Long id, @RequestBody DriverAccountRequest request) {
        return routeManagementService.updateDriver(id, request);
    }

    @DeleteMapping("/drivers/{id}")
    public ResponseEntity<Void> deleteDriver(@PathVariable Long id) {
        routeManagementService.deleteDriver(id);
        return ResponseEntity.noContent().build();
    }

    // ==================== ALERTS ====================

    @GetMapping("/alerts")
    public List<IncidentAlertDto> getAllAlerts() {
        return trackingAndAlertService.getAllAlerts();
    }

    @PostMapping("/alerts")
    public ResponseEntity<IncidentAlertDto> broadcastAlert(@RequestBody CreateIncidentRequest request,
                                                           Authentication authentication) {
        IncidentAlertDto created = trackingAndAlertService.createAdminAlert(authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/alerts/{id}/resolve")
    public IncidentAlertDto resolveAlert(@PathVariable Long id) {
        return trackingAndAlertService.resolveAlert(id);
    }

    // ==================== MOCK GPS SIMULATOR ====================

    @GetMapping("/simulator/status")
    public SimulatorToggleResponse getSimulatorStatus() {
        return new SimulatorToggleResponse(mockGpsSimulatorService.isEnabled());
    }

    @PostMapping("/simulator/toggle")
    public SimulatorToggleResponse toggleSimulator() {
        boolean enabled = mockGpsSimulatorService.toggle();
        return new SimulatorToggleResponse(enabled);
    }
}
