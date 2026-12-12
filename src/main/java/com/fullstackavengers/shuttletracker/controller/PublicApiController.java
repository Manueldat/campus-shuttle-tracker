package com.fullstackavengers.shuttletracker.controller;

import com.fullstackavengers.shuttletracker.dto.IncidentAlertDto;
import com.fullstackavengers.shuttletracker.dto.RouteStopDto;
import com.fullstackavengers.shuttletracker.dto.RouteSummaryDto;
import com.fullstackavengers.shuttletracker.dto.ScheduleDto;
import com.fullstackavengers.shuttletracker.dto.ShuttlePositionDto;
import com.fullstackavengers.shuttletracker.dto.StopEtaResponseDto;
import com.fullstackavengers.shuttletracker.model.BusStop;
import com.fullstackavengers.shuttletracker.model.IncidentAlert;
import com.fullstackavengers.shuttletracker.model.Route;
import com.fullstackavengers.shuttletracker.model.Shift;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
import com.fullstackavengers.shuttletracker.model.ShuttleBus;
import com.fullstackavengers.shuttletracker.model.StopLookupLog;
import com.fullstackavengers.shuttletracker.repository.BusStopRepository;
import com.fullstackavengers.shuttletracker.repository.IncidentAlertRepository;
import com.fullstackavengers.shuttletracker.repository.RouteRepository;
import com.fullstackavengers.shuttletracker.repository.RouteStopRepository;
import com.fullstackavengers.shuttletracker.repository.ScheduleRepository;
import com.fullstackavengers.shuttletracker.repository.ShiftRepository;
import com.fullstackavengers.shuttletracker.repository.StopLookupLogRepository;
import com.fullstackavengers.shuttletracker.service.EtaCalculationService;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/public")
public class PublicApiController {

    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final ScheduleRepository scheduleRepository;
    private final BusStopRepository busStopRepository;
    private final StopLookupLogRepository stopLookupLogRepository;
    private final IncidentAlertRepository incidentAlertRepository;
    private final ShiftRepository shiftRepository;
    private final EtaCalculationService etaCalculationService;

    public PublicApiController(RouteRepository routeRepository,
                               RouteStopRepository routeStopRepository,
                               ScheduleRepository scheduleRepository,
                               BusStopRepository busStopRepository,
                               StopLookupLogRepository stopLookupLogRepository,
                               IncidentAlertRepository incidentAlertRepository,
                               ShiftRepository shiftRepository,
                               EtaCalculationService etaCalculationService) {
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.scheduleRepository = scheduleRepository;
        this.busStopRepository = busStopRepository;
        this.stopLookupLogRepository = stopLookupLogRepository;
        this.incidentAlertRepository = incidentAlertRepository;
        this.shiftRepository = shiftRepository;
        this.etaCalculationService = etaCalculationService;
    }

    @GetMapping("/routes")
    @Transactional(readOnly = true)
    public List<RouteSummaryDto> getActiveRoutes() {
        List<Route> activeRoutes = routeRepository.findByActiveTrue();
        return activeRoutes.stream()
                .map(route -> {
                    List<RouteStopDto> stops = routeStopRepository
                            .findByRouteRouteIdOrderByStopSequenceAsc(route.getRouteId())
                            .stream()
                            .map(rs -> new RouteStopDto(
                                    rs.getId(),
                                    rs.getStop().getStopId(),
                                    rs.getStop().getStopName(),
                                    rs.getStop().getLatitude(),
                                    rs.getStop().getLongitude(),
                                    rs.getStopSequence(),
                                    rs.getAvgTravelMins()
                            ))
                            .toList();

                    List<ScheduleDto> schedules = scheduleRepository
                            .findByRouteRouteIdOrderByDepartureTimeAsc(route.getRouteId())
                            .stream()
                            .map(sc -> new ScheduleDto(
                                    sc.getScheduleId(),
                                    route.getRouteId(),
                                    sc.getDepartureTime(),
                                    sc.getDayType()
                            ))
                            .toList();

                    return new RouteSummaryDto(
                            route.getRouteId(),
                            route.getRouteCode(),
                            route.getRouteName(),
                            route.getColorHex(),
                            route.getPolylineGeojson(),
                            route.isActive(),
                            stops,
                            schedules
                    );
                })
                .toList();
    }

    @GetMapping("/stops/{stopId}/eta")
    @Transactional
    public List<StopEtaResponseDto> getStopEta(@PathVariable Long stopId) {
        BusStop stop = busStopRepository.findById(stopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bus stop not found: " + stopId));

        stopLookupLogRepository.save(new StopLookupLog(stop, LocalDateTime.now()));
        return etaCalculationService.calculateEtasForStop(stopId);
    }

    @GetMapping("/alerts")
    @Transactional(readOnly = true)
    public List<IncidentAlertDto> getActiveAlerts() {
        return incidentAlertRepository.findByActiveTrueOrderByCreatedAtDesc()
                .stream()
                .map(this::toAlertDto)
                .toList();
    }

    @GetMapping("/shuttles")
    @Transactional(readOnly = true)
    public List<ShuttlePositionDto> getActiveShuttles() {
        List<Shift> activeShifts = shiftRepository.findByStatus(ShiftStatus.ACTIVE);
        return activeShifts.stream()
                .filter(s -> s.getBus() != null && s.getRoute() != null
                        && s.getBus().getCurrentLat() != null && s.getBus().getCurrentLng() != null)
                .map(s -> {
                    ShuttleBus bus = s.getBus();
                    Route route = s.getRoute();
                    return new ShuttlePositionDto(
                            bus.getBusId(),
                            bus.getBusCode(),
                            route.getRouteId(),
                            route.getRouteCode(),
                            bus.getCurrentLat(),
                            bus.getCurrentLng(),
                            bus.getCrowdingLevel(),
                            s.getStatus().name()
                    );
                })
                .toList();
    }

    private IncidentAlertDto toAlertDto(IncidentAlert alert) {
        return new IncidentAlertDto(
                alert.getAlertId(),
                alert.getRoute() != null ? alert.getRoute().getRouteId() : null,
                alert.getRoute() != null ? alert.getRoute().getRouteCode() : null,
                alert.getBus() != null ? alert.getBus().getBusId() : null,
                alert.getBus() != null ? alert.getBus().getBusCode() : null,
                alert.getIncidentType(),
                alert.getTitle(),
                alert.getRemarks(),
                alert.isActive(),
                alert.getCreatedAt(),
                alert.getResolvedAt()
        );
    }
}
