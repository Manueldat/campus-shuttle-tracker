package com.fullstackavengers.shuttletracker;

import com.fullstackavengers.shuttletracker.dto.StopEtaResponseDto;
import com.fullstackavengers.shuttletracker.model.BusStop;
import com.fullstackavengers.shuttletracker.model.CrowdingLevel;
import com.fullstackavengers.shuttletracker.model.IncidentType;
import com.fullstackavengers.shuttletracker.model.Role;
import com.fullstackavengers.shuttletracker.model.Route;
import com.fullstackavengers.shuttletracker.model.RouteStop;
import com.fullstackavengers.shuttletracker.model.Shift;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
import com.fullstackavengers.shuttletracker.model.ShuttleBus;
import com.fullstackavengers.shuttletracker.model.User;
import com.fullstackavengers.shuttletracker.repository.BusStopRepository;
import com.fullstackavengers.shuttletracker.repository.IncidentAlertRepository;
import com.fullstackavengers.shuttletracker.repository.RouteStopRepository;
import com.fullstackavengers.shuttletracker.repository.ShiftRepository;
import com.fullstackavengers.shuttletracker.repository.ShuttleBusRepository;
import com.fullstackavengers.shuttletracker.repository.StopLookupLogRepository;
import com.fullstackavengers.shuttletracker.service.EtaCalculationService;
import com.fullstackavengers.shuttletracker.simulator.MockGpsSimulatorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EtaAndSecurityTest {

    @Nested
    @ExtendWith(MockitoExtension.class)
    @DisplayName("Unit Tests: Haversine, ETA Delay Flag & GPS Jitter Filter (UT-01..UT-04)")
    class UnitTests {

        @Mock
        private BusStopRepository busStopRepository;

        @Mock
        private RouteStopRepository routeStopRepository;

        @Mock
        private ShiftRepository shiftRepository;

        @Mock
        private IncidentAlertRepository incidentAlertRepository;

        @Mock
        private ShuttleBusRepository shuttleBusRepository;

        @Mock
        private SimpMessagingTemplate messagingTemplate;

        @Test
        @DisplayName("UT-01: Haversine distance computes accurately with R = 6371 km")
        void haversineDistanceCalculation() {
            EtaCalculationService service = new EtaCalculationService(
                    busStopRepository, routeStopRepository, shiftRepository, incidentAlertRepository);

            assertThat(service.calculateHaversineDistanceKm(10.7763, 106.6902, 10.7763, 106.6902))
                    .isCloseTo(0.0, within(0.0001));

            // 97 Vo Van Tan (10.7763, 106.6902) to 35-37 Ho Hao Hon (10.7654, 106.6928) ~ 1.24 km
            double distanceKm = service.calculateHaversineDistanceKm(10.7763, 106.6902, 10.7654, 106.6928);
            assertThat(distanceKm).isCloseTo(1.245, within(0.05));
        }

        @Test
        @DisplayName("UT-02: Normal ETA respects avgSpeedKmh and enforces minimum 1 minute")
        void etaCalculationNormalAndMinimumOneMinute() {
            EtaCalculationService service = new EtaCalculationService(
                    busStopRepository, routeStopRepository, shiftRepository, incidentAlertRepository);

            // 0 km -> minimum 1 min
            assertThat(service.calculateEtaMinutes(0.0, 30.0)).isEqualTo(1);
            assertThat(service.formatEtaDisplay(1, false)).isEqualTo("1 min");

            // 5 km at 30 km/h -> 10 min
            assertThat(service.calculateEtaMinutes(5.0, 30.0)).isEqualTo(10);
            assertThat(service.formatEtaDisplay(10, false)).isEqualTo("10 min");
        }

        @Test
        @DisplayName("UT-03: Active TRAFFIC_JAM or DETOUR sets delayWarning=true and formats X-(X+3) min (Delayed)")
        void etaCalculationWithActiveDelayIncident() {
            EtaCalculationService service = new EtaCalculationService(
                    busStopRepository, routeStopRepository, shiftRepository, incidentAlertRepository);

            Route route = new Route("ROUTE-A", "Route A", "#2563EB", null, true);
            route.setRouteId(1L);

            BusStop targetStop = new BusStop("Cơ sở 371 Nguyễn Kiệm", 10.8172, 106.6774);
            targetStop.setStopId(4L);

            RouteStop routeStop = new RouteStop(route, targetStop, 4, 15);

            ShuttleBus bus = new ShuttleBus("51B-246.80", "BUS-01", 10.7763, 106.6902, 30.0, CrowdingLevel.MODERATE);
            bus.setBusId(10L);

            User driver = new User("driver1", "hash", "Driver One", Role.ROLE_DRIVER, true);
            Shift activeShift = new Shift(driver, route, bus, LocalDateTime.now(), ShiftStatus.ACTIVE);

            when(busStopRepository.findById(4L)).thenReturn(Optional.of(targetStop));
            when(routeStopRepository.findByStopStopId(4L)).thenReturn(List.of(routeStop));
            when(incidentAlertRepository.existsByRouteRouteIdAndActiveTrueAndIncidentTypeIn(eq(1L), anyCollection()))
                    .thenReturn(true);
            when(shiftRepository.findByRouteRouteIdAndStatus(1L, ShiftStatus.ACTIVE))
                    .thenReturn(List.of(activeShift));

            List<StopEtaResponseDto> etas = service.calculateEtasForStop(4L);

            assertThat(etas).hasSize(1);
            StopEtaResponseDto dto = etas.get(0);
            assertThat(dto.busCode()).isEqualTo("BUS-01");
            assertThat(dto.routeCode()).isEqualTo("ROUTE-A");
            assertThat(dto.crowdingLevel()).isEqualTo(CrowdingLevel.MODERATE);
            assertThat(dto.delayWarning()).isTrue();
            assertThat(dto.etaMinutes()).isGreaterThanOrEqualTo(1);
            assertThat(dto.etaDisplay())
                    .isEqualTo(dto.etaMinutes() + "-" + (dto.etaMinutes() + 3) + " min (Delayed)");
        }

        @Test
        @DisplayName("UT-04: MockGpsSimulatorService filters GPS jumps > 250m (except initial) and toggles state")
        void gpsJitterFilterAndToggle() {
            EtaCalculationService etaService = new EtaCalculationService(
                    busStopRepository, routeStopRepository, shiftRepository, incidentAlertRepository);
            MockGpsSimulatorService simulator = new MockGpsSimulatorService(
                    shiftRepository, routeStopRepository, shuttleBusRepository, etaService, messagingTemplate);

            // Normal ~111m step northward -> accepted
            assertThat(simulator.shouldAcceptGpsUpdate(10.7763, 106.6902, 10.7773, 106.6902, false)).isTrue();

            // Sudden ~1.24 km jump -> rejected when not initial
            assertThat(simulator.shouldAcceptGpsUpdate(10.7763, 106.6902, 10.7654, 106.6928, false)).isFalse();

            // Same > 250m jump -> accepted during initial placement
            assertThat(simulator.shouldAcceptGpsUpdate(10.7763, 106.6902, 10.7654, 106.6928, true)).isTrue();

            // Toggle simulator enabled state
            assertThat(simulator.isEnabled()).isTrue();
            assertThat(simulator.toggle()).isFalse();
            assertThat(simulator.isEnabled()).isFalse();
            assertThat(simulator.toggle()).isTrue();
            assertThat(simulator.isEnabled()).isTrue();
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles("test")
    @DisplayName("Component & Security Tests: Public API, Lookup Logging & RBAC (CT-01..CT-02)")
    class ComponentAndSecurityTests {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private BusStopRepository busStopRepository;

        @Autowired
        private StopLookupLogRepository stopLookupLogRepository;

        @Test
        @Transactional
        @DisplayName("CT-01: Public views and /api/public/** endpoints work without authentication and log stop lookups")
        void publicEndpointsAndStopLookupLogging() throws Exception {
            mockMvc.perform(get("/"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/login"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/public/routes"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].stops").isArray())
                    .andExpect(jsonPath("$[0].schedules").isArray());

            mockMvc.perform(get("/api/public/alerts"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/public/shuttles"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].busCode").value("BUS-01"));

            BusStop firstStop = busStopRepository.findAllByOrderByStopIdAsc().get(0);
            long beforeLogs = stopLookupLogRepository.countByStopStopId(firstStop.getStopId());

            mockMvc.perform(get("/api/public/stops/{stopId}/eta", firstStop.getStopId()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].busCode").value("BUS-01"))
                    .andExpect(jsonPath("$[0].etaMinutes").isNumber())
                    .andExpect(jsonPath("$[0].etaDisplay").isString());

            long afterLogs = stopLookupLogRepository.countByStopStopId(firstStop.getStopId());
            assertThat(afterLogs).isEqualTo(beforeLogs + 1);
        }

        @Test
        @DisplayName("CT-02a: Unauthenticated requests to driver/admin endpoints redirect to /login")
        void unauthenticatedAccessBlocked() throws Exception {
            mockMvc.perform(get("/driver"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));

            mockMvc.perform(get("/api/driver/shifts"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));

            mockMvc.perform(get("/admin"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));

            mockMvc.perform(get("/api/admin/routes"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }

        @Test
        @WithMockUser(username = "driver1", roles = "DRIVER")
        @DisplayName("CT-02b: ROLE_DRIVER redirects to /driver and receives 403 on admin endpoints")
        void driverRoleRedirectAndAdminForbidden() throws Exception {
            mockMvc.perform(get("/redirect-by-role"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/driver"));

            mockMvc.perform(get("/admin"))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/admin/routes"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(username = "admin", roles = "ADMIN")
        @DisplayName("CT-02c: ROLE_ADMIN redirects to /admin and receives 403 on driver endpoints")
        void adminRoleRedirectAndDriverForbidden() throws Exception {
            mockMvc.perform(get("/redirect-by-role"))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/admin"));

            mockMvc.perform(get("/driver"))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/driver/shifts"))
                    .andExpect(status().isForbidden());
        }
    }
}
