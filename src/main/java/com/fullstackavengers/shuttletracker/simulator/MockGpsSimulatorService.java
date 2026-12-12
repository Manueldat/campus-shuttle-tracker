package com.fullstackavengers.shuttletracker.simulator;

import com.fullstackavengers.shuttletracker.dto.ShuttlePositionDto;
import com.fullstackavengers.shuttletracker.model.BusStop;
import com.fullstackavengers.shuttletracker.model.Route;
import com.fullstackavengers.shuttletracker.model.RouteStop;
import com.fullstackavengers.shuttletracker.model.Shift;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
import com.fullstackavengers.shuttletracker.model.ShuttleBus;
import com.fullstackavengers.shuttletracker.repository.RouteStopRepository;
import com.fullstackavengers.shuttletracker.repository.ShiftRepository;
import com.fullstackavengers.shuttletracker.repository.ShuttleBusRepository;
import com.fullstackavengers.shuttletracker.service.EtaCalculationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class MockGpsSimulatorService {

    private static final Logger log = LoggerFactory.getLogger(MockGpsSimulatorService.class);

    public static final double MAX_ALLOWED_JUMP_METERS = 250.0;
    private static final double STEP_DISTANCE_METERS = 160.0;

    private final AtomicBoolean enabled = new AtomicBoolean(true);
    private final Map<Long, BusSimulationState> busStates = new ConcurrentHashMap<>();

    private final ShiftRepository shiftRepository;
    private final RouteStopRepository routeStopRepository;
    private final ShuttleBusRepository shuttleBusRepository;
    private final EtaCalculationService etaCalculationService;
    private final SimpMessagingTemplate messagingTemplate;

    public MockGpsSimulatorService(ShiftRepository shiftRepository,
                                   RouteStopRepository routeStopRepository,
                                   ShuttleBusRepository shuttleBusRepository,
                                   EtaCalculationService etaCalculationService,
                                   SimpMessagingTemplate messagingTemplate) {
        this.shiftRepository = shiftRepository;
        this.routeStopRepository = routeStopRepository;
        this.shuttleBusRepository = shuttleBusRepository;
        this.etaCalculationService = etaCalculationService;
        this.messagingTemplate = messagingTemplate;
    }

    public boolean isEnabled() {
        return enabled.get();
    }

    public boolean toggle() {
        boolean previous;
        boolean updated;
        do {
            previous = enabled.get();
            updated = !previous;
        } while (!enabled.compareAndSet(previous, updated));
        log.info("MockGpsSimulatorService toggled to enabled={}", updated);
        return updated;
    }

    public boolean setEnabled(boolean value) {
        enabled.set(value);
        return enabled.get();
    }

    /**
     * GPS jitter filter: rejects sudden jumps > 250m unless initializing a bus position.
     */
    public boolean shouldAcceptGpsUpdate(Double prevLat, Double prevLng,
                                         double newLat, double newLng,
                                         boolean isInitial) {
        if (isInitial || prevLat == null || prevLng == null) {
            return true;
        }
        double jumpMeters = etaCalculationService.calculateHaversineDistanceKm(prevLat, prevLng, newLat, newLng) * 1000.0;
        return jumpMeters <= MAX_ALLOWED_JUMP_METERS;
    }

    @Scheduled(fixedRate = 4000)
    @Transactional
    public void simulateMovement() {
        if (!enabled.get()) {
            return;
        }

        List<Shift> activeShifts = shiftRepository.findByStatus(ShiftStatus.ACTIVE);
        Set<Long> activeBusIds = new HashSet<>();

        for (Shift shift : activeShifts) {
            ShuttleBus bus = shift.getBus();
            Route route = shift.getRoute();
            if (bus == null || route == null) {
                continue;
            }
            activeBusIds.add(bus.getBusId());

            List<RouteStop> routeStops = routeStopRepository.findByRouteRouteIdOrderByStopSequenceAsc(route.getRouteId());
            if (routeStops.isEmpty()) {
                continue;
            }

            advanceBusAlongRoute(bus, route, routeStops);

            ShuttlePositionDto payload = new ShuttlePositionDto(
                    bus.getBusId(),
                    bus.getBusCode(),
                    route.getRouteId(),
                    route.getRouteCode(),
                    bus.getCurrentLat(),
                    bus.getCurrentLng(),
                    bus.getCrowdingLevel(),
                    shift.getStatus().name()
            );
            messagingTemplate.convertAndSend("/topic/shuttles", payload);
        }

        busStates.keySet().retainAll(activeBusIds);
    }

    private void advanceBusAlongRoute(ShuttleBus bus, Route route, List<RouteStop> routeStops) {
        BusSimulationState state = busStates.get(bus.getBusId());
        boolean isInitial = (state == null || !state.routeId.equals(route.getRouteId())
                || bus.getCurrentLat() == null || bus.getCurrentLng() == null);

        Double prevLat = bus.getCurrentLat();
        Double prevLng = bus.getCurrentLng();
        double nextLat;
        double nextLng;

        if (isInitial) {
            BusStop firstStop = routeStops.get(0).getStop();
            nextLat = firstStop.getLatitude();
            nextLng = firstStop.getLongitude();

            int nextTargetIdx = routeStops.size() > 1 ? 1 : 0;
            state = new BusSimulationState(route.getRouteId(), nextTargetIdx, 1);
            busStates.put(bus.getBusId(), state);
        } else {
            if (state.targetStopIndex >= routeStops.size()) {
                state.targetStopIndex = routeStops.size() - 1;
                state.direction = -1;
            } else if (state.targetStopIndex < 0) {
                state.targetStopIndex = 0;
                state.direction = 1;
            }

            BusStop targetStop = routeStops.get(state.targetStopIndex).getStop();
            double remainingMeters = etaCalculationService.calculateHaversineDistanceKm(
                    prevLat, prevLng, targetStop.getLatitude(), targetStop.getLongitude()
            ) * 1000.0;

            if (remainingMeters <= STEP_DISTANCE_METERS) {
                nextLat = targetStop.getLatitude();
                nextLng = targetStop.getLongitude();
                advanceTargetStop(state, routeStops.size());
            } else {
                double ratio = STEP_DISTANCE_METERS / remainingMeters;
                nextLat = prevLat + (targetStop.getLatitude() - prevLat) * ratio;
                nextLng = prevLng + (targetStop.getLongitude() - prevLng) * ratio;
            }
        }

        if (shouldAcceptGpsUpdate(prevLat, prevLng, nextLat, nextLng, isInitial)) {
            bus.setCurrentLat(nextLat);
            bus.setCurrentLng(nextLng);
            bus.setLastUpdatedAt(LocalDateTime.now());
            shuttleBusRepository.save(bus);
        } else {
            log.warn("GPS jitter filter rejected coordinate jump > {}m for bus {}", MAX_ALLOWED_JUMP_METERS, bus.getBusCode());
        }
    }

    private void advanceTargetStop(BusSimulationState state, int totalStops) {
        if (totalStops <= 1) {
            state.targetStopIndex = 0;
            return;
        }
        int candidate = state.targetStopIndex + state.direction;
        if (candidate >= totalStops) {
            state.direction = -1;
            state.targetStopIndex = totalStops - 2;
        } else if (candidate < 0) {
            state.direction = 1;
            state.targetStopIndex = 1;
        } else {
            state.targetStopIndex = candidate;
        }
    }

    private static final class BusSimulationState {
        final Long routeId;
        int targetStopIndex;
        int direction;

        BusSimulationState(Long routeId, int targetStopIndex, int direction) {
            this.routeId = routeId;
            this.targetStopIndex = targetStopIndex;
            this.direction = direction;
        }
    }
}
