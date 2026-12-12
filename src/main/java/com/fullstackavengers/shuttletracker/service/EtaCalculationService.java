package com.fullstackavengers.shuttletracker.service;

import com.fullstackavengers.shuttletracker.dto.StopEtaResponseDto;
import com.fullstackavengers.shuttletracker.model.BusStop;
import com.fullstackavengers.shuttletracker.model.IncidentType;
import com.fullstackavengers.shuttletracker.model.Route;
import com.fullstackavengers.shuttletracker.model.RouteStop;
import com.fullstackavengers.shuttletracker.model.Shift;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
import com.fullstackavengers.shuttletracker.model.ShuttleBus;
import com.fullstackavengers.shuttletracker.repository.BusStopRepository;
import com.fullstackavengers.shuttletracker.repository.IncidentAlertRepository;
import com.fullstackavengers.shuttletracker.repository.RouteStopRepository;
import com.fullstackavengers.shuttletracker.repository.ShiftRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class EtaCalculationService {

    public static final double EARTH_RADIUS_KM = 6371.0;
    private static final double DEFAULT_SPEED_KMH = 25.0;
    private static final List<IncidentType> DELAY_INCIDENT_TYPES = List.of(
            IncidentType.TRAFFIC_JAM,
            IncidentType.DETOUR
    );

    private final BusStopRepository busStopRepository;
    private final RouteStopRepository routeStopRepository;
    private final ShiftRepository shiftRepository;
    private final IncidentAlertRepository incidentAlertRepository;

    public EtaCalculationService(BusStopRepository busStopRepository,
                                 RouteStopRepository routeStopRepository,
                                 ShiftRepository shiftRepository,
                                 IncidentAlertRepository incidentAlertRepository) {
        this.busStopRepository = busStopRepository;
        this.routeStopRepository = routeStopRepository;
        this.shiftRepository = shiftRepository;
        this.incidentAlertRepository = incidentAlertRepository;
    }

    /**
     * Calculates great-circle distance in kilometers using the Haversine formula (R = 6371 km).
     */
    public double calculateHaversineDistanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);

        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2.0) * Math.sin(dLng / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return EARTH_RADIUS_KM * c;
    }

    /**
     * Calculates estimated arrival time in minutes (minimum 1 minute).
     */
    public int calculateEtaMinutes(double distanceKm, Double avgSpeedKmh) {
        double effectiveSpeed = (avgSpeedKmh != null && avgSpeedKmh > 0.0)
                ? avgSpeedKmh
                : DEFAULT_SPEED_KMH;
        int minutes = (int) Math.round((distanceKm / effectiveSpeed) * 60.0);
        return Math.max(1, minutes);
    }

    /**
     * Formats ETA display string; applies "X-(X+3) min (Delayed)" when route has delay warnings.
     */
    public String formatEtaDisplay(int etaMinutes, boolean delayWarning) {
        if (delayWarning) {
            return etaMinutes + "-" + (etaMinutes + 3) + " min (Delayed)";
        }
        return etaMinutes + " min";
    }

    /**
     * Checks whether the given route currently has an active TRAFFIC_JAM or DETOUR incident.
     */
    public boolean hasActiveDelayIncident(Long routeId) {
        if (routeId == null) {
            return false;
        }
        return incidentAlertRepository.existsByRouteRouteIdAndActiveTrueAndIncidentTypeIn(
                routeId,
                DELAY_INCIDENT_TYPES
        );
    }

    /**
     * Calculates ETA list for all ACTIVE shuttle buses serving the requested stop.
     */
    @Transactional(readOnly = true)
    public List<StopEtaResponseDto> calculateEtasForStop(Long stopId) {
        BusStop stop = busStopRepository.findById(stopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bus stop not found: " + stopId));

        List<RouteStop> routeStops = routeStopRepository.findByStopStopId(stopId);
        Set<Long> servingRouteIds = new LinkedHashSet<>();
        for (RouteStop rs : routeStops) {
            if (rs.getRoute() != null && rs.getRoute().isActive()) {
                servingRouteIds.add(rs.getRoute().getRouteId());
            }
        }

        List<StopEtaResponseDto> results = new ArrayList<>();
        for (Long routeId : servingRouteIds) {
            boolean delayWarning = hasActiveDelayIncident(routeId);
            List<Shift> activeShifts = shiftRepository.findByRouteRouteIdAndStatus(routeId, ShiftStatus.ACTIVE);

            for (Shift shift : activeShifts) {
                ShuttleBus bus = shift.getBus();
                Route route = shift.getRoute();
                if (bus == null || route == null
                        || bus.getCurrentLat() == null || bus.getCurrentLng() == null) {
                    continue;
                }

                double distanceKm = calculateHaversineDistanceKm(
                        bus.getCurrentLat(),
                        bus.getCurrentLng(),
                        stop.getLatitude(),
                        stop.getLongitude()
                );
                int etaMinutes = calculateEtaMinutes(distanceKm, bus.getAvgSpeedKmh());
                String etaDisplay = formatEtaDisplay(etaMinutes, delayWarning);
                double roundedDistance = Math.round(distanceKm * 100.0) / 100.0;

                results.add(new StopEtaResponseDto(
                        bus.getBusId(),
                        bus.getBusCode(),
                        route.getRouteId(),
                        route.getRouteCode(),
                        route.getRouteName(),
                        etaMinutes,
                        etaDisplay,
                        bus.getCrowdingLevel(),
                        delayWarning,
                        roundedDistance
                ));
            }
        }

        results.sort(Comparator.comparingInt(StopEtaResponseDto::etaMinutes)
                .thenComparingDouble(StopEtaResponseDto::distanceKm));
        return results;
    }
}
