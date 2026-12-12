package com.fullstackavengers.shuttletracker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fullstackavengers.shuttletracker.dto.CreateIncidentRequest;
import com.fullstackavengers.shuttletracker.dto.IncidentAlertDto;
import com.fullstackavengers.shuttletracker.dto.ShiftResponseDto;
import com.fullstackavengers.shuttletracker.dto.ShuttlePositionDto;
import com.fullstackavengers.shuttletracker.dto.StartShiftRequest;
import com.fullstackavengers.shuttletracker.dto.UpdateCrowdingRequest;
import com.fullstackavengers.shuttletracker.model.BusStop;
import com.fullstackavengers.shuttletracker.model.CrowdingLevel;
import com.fullstackavengers.shuttletracker.model.IncidentAlert;
import com.fullstackavengers.shuttletracker.model.IncidentType;
import com.fullstackavengers.shuttletracker.model.Role;
import com.fullstackavengers.shuttletracker.model.Route;
import com.fullstackavengers.shuttletracker.model.RouteStop;
import com.fullstackavengers.shuttletracker.model.Shift;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
import com.fullstackavengers.shuttletracker.model.ShuttleBus;
import com.fullstackavengers.shuttletracker.model.StopLookupLog;
import com.fullstackavengers.shuttletracker.model.User;
import com.fullstackavengers.shuttletracker.repository.BusStopRepository;
import com.fullstackavengers.shuttletracker.repository.IncidentAlertRepository;
import com.fullstackavengers.shuttletracker.repository.RouteRepository;
import com.fullstackavengers.shuttletracker.repository.RouteStopRepository;
import com.fullstackavengers.shuttletracker.repository.ScheduleRepository;
import com.fullstackavengers.shuttletracker.repository.ShiftRepository;
import com.fullstackavengers.shuttletracker.repository.ShuttleBusRepository;
import com.fullstackavengers.shuttletracker.repository.StopLookupLogRepository;
import com.fullstackavengers.shuttletracker.repository.UserRepository;
import com.fullstackavengers.shuttletracker.service.TrackingAndAlertService;
import com.fullstackavengers.shuttletracker.simulator.MockGpsSimulatorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DriverAndAdminOpsTest {

    @Nested
    @ExtendWith(MockitoExtension.class)
    @DisplayName("Unit Tests: Shift Lifecycle, Duplicate Checks & STOMP Broadcasts (UT-05..UT-06)")
    class UnitTests {

        @Mock private UserRepository userRepository;
        @Mock private RouteRepository routeRepository;
        @Mock private RouteStopRepository routeStopRepository;
        @Mock private ScheduleRepository scheduleRepository;
        @Mock private ShuttleBusRepository shuttleBusRepository;
        @Mock private ShiftRepository shiftRepository;
        @Mock private IncidentAlertRepository incidentAlertRepository;
        @Mock private SimpMessagingTemplate messagingTemplate;

        private TrackingAndAlertService createService() {
            return new TrackingAndAlertService(
                    userRepository,
                    routeRepository,
                    routeStopRepository,
                    scheduleRepository,
                    shuttleBusRepository,
                    shiftRepository,
                    incidentAlertRepository,
                    messagingTemplate
            );
        }

        @Test
        @DisplayName("UT-05a: startShift initializes null bus coords from first stop and broadcasts ACTIVE to /topic/shuttles")
        void startShiftSuccessAndBroadcast() {
            TrackingAndAlertService service = createService();

            User driver = new User("driver2", "hash", "Tran Minh Hung", Role.ROLE_DRIVER, true);
            driver.setUserId(2L);

            Route route = new Route("ROUTE-B", "Route B", "#16A34A", null, true);
            route.setRouteId(2L);

            BusStop firstStop = new BusStop("97 Vo Van Tan", 10.7763, 106.6902);
            firstStop.setStopId(1L);

            ShuttleBus bus = new ShuttleBus("51B-357.91", "BUS-02", null, null, 30.0, CrowdingLevel.LOW);
            bus.setBusId(2L);

            when(userRepository.findByUsername("driver2")).thenReturn(Optional.of(driver));
            when(shiftRepository.existsByDriverUserIdAndStatus(2L, ShiftStatus.ACTIVE)).thenReturn(false);
            when(shiftRepository.existsByBusBusIdAndStatus(2L, ShiftStatus.ACTIVE)).thenReturn(false);
            when(routeRepository.findById(2L)).thenReturn(Optional.of(route));
            when(shuttleBusRepository.findById(2L)).thenReturn(Optional.of(bus));
            when(routeStopRepository.findByRouteRouteIdOrderByStopSequenceAsc(2L))
                    .thenReturn(List.of(new RouteStop(route, firstStop, 1, 0)));
            when(shuttleBusRepository.save(any(ShuttleBus.class))).thenAnswer(inv -> inv.getArgument(0));
            when(shiftRepository.save(any(Shift.class))).thenAnswer(inv -> {
                Shift s = inv.getArgument(0);
                s.setShiftId(10L);
                return s;
            });

            ShiftResponseDto result = service.startShift("driver2", new StartShiftRequest(2L, 2L));

            assertThat(result.shiftId()).isEqualTo(10L);
            assertThat(result.status()).isEqualTo(ShiftStatus.ACTIVE);
            assertThat(bus.getCurrentLat()).isEqualTo(10.7763);
            assertThat(bus.getCurrentLng()).isEqualTo(106.6902);

            ArgumentCaptor<ShuttlePositionDto> captor = ArgumentCaptor.forClass(ShuttlePositionDto.class);
            verify(messagingTemplate).convertAndSend(eq("/topic/shuttles"), captor.capture());
            assertThat(captor.getValue().busCode()).isEqualTo("BUS-02");
            assertThat(captor.getValue().status()).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("UT-05b: startShift rejects duplicate ACTIVE shift for driver or bus with 409 CONFLICT")
        void startShiftRejectsDuplicateActiveShift() {
            TrackingAndAlertService service = createService();

            User driver = new User("driver1", "hash", "Nguyen Van Tai", Role.ROLE_DRIVER, true);
            driver.setUserId(1L);

            when(userRepository.findByUsername("driver1")).thenReturn(Optional.of(driver));
            when(shiftRepository.existsByDriverUserIdAndStatus(1L, ShiftStatus.ACTIVE)).thenReturn(true);

            assertThatThrownBy(() -> service.startShift("driver1", new StartShiftRequest(1L, 1L)))
                    .isInstanceOf(ResponseStatusException.class)
                    .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                    .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        @DisplayName("UT-05c: endShift transitions status to ENDED and publishes status=ENDED on /topic/shuttles")
        void endShiftPublishesEndedStatus() {
            TrackingAndAlertService service = createService();

            User driver = new User("driver1", "hash", "Nguyen Van Tai", Role.ROLE_DRIVER, true);
            driver.setUserId(1L);
            Route route = new Route("ROUTE-A", "Route A", "#2563EB", null, true);
            route.setRouteId(1L);
            ShuttleBus bus = new ShuttleBus("51B-246.80", "BUS-01", 10.77, 106.69, 28.0, CrowdingLevel.LOW);
            bus.setBusId(1L);

            Shift activeShift = new Shift(driver, route, bus, LocalDateTime.now().minusMinutes(20), ShiftStatus.ACTIVE);
            activeShift.setShiftId(5L);

            when(shiftRepository.findById(5L)).thenReturn(Optional.of(activeShift));
            when(shiftRepository.save(any(Shift.class))).thenAnswer(inv -> inv.getArgument(0));

            ShiftResponseDto result = service.endShift(5L, "driver1");

            assertThat(result.status()).isEqualTo(ShiftStatus.ENDED);
            assertThat(result.endTime()).isNotNull();

            ArgumentCaptor<ShuttlePositionDto> captor = ArgumentCaptor.forClass(ShuttlePositionDto.class);
            verify(messagingTemplate).convertAndSend(eq("/topic/shuttles"), captor.capture());
            assertThat(captor.getValue().status()).isEqualTo("ENDED");
        }

        @Test
        @DisplayName("UT-06a: updateCrowding persists crowdingLevel and immediately publishes to /topic/shuttles")
        void updateCrowdingPublishesToShuttlesTopic() {
            TrackingAndAlertService service = createService();

            User driver = new User("driver1", "hash", "Nguyen Van Tai", Role.ROLE_DRIVER, true);
            driver.setUserId(1L);
            Route route = new Route("ROUTE-A", "Route A", "#2563EB", null, true);
            route.setRouteId(1L);
            ShuttleBus bus = new ShuttleBus("51B-246.80", "BUS-01", 10.77, 106.69, 28.0, CrowdingLevel.LOW);
            bus.setBusId(1L);

            Shift shift = new Shift(driver, route, bus, LocalDateTime.now(), ShiftStatus.ACTIVE);
            shift.setShiftId(7L);

            when(shiftRepository.findById(7L)).thenReturn(Optional.of(shift));
            when(shuttleBusRepository.save(any(ShuttleBus.class))).thenAnswer(inv -> inv.getArgument(0));

            ShiftResponseDto dto = service.updateCrowding(7L, "driver1", new UpdateCrowdingRequest(CrowdingLevel.FULL));

            assertThat(dto.crowdingLevel()).isEqualTo(CrowdingLevel.FULL);
            assertThat(bus.getCrowdingLevel()).isEqualTo(CrowdingLevel.FULL);

            ArgumentCaptor<ShuttlePositionDto> captor = ArgumentCaptor.forClass(ShuttlePositionDto.class);
            verify(messagingTemplate).convertAndSend(eq("/topic/shuttles"), captor.capture());
            assertThat(captor.getValue().crowdingLevel()).isEqualTo(CrowdingLevel.FULL);
            assertThat(captor.getValue().status()).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("UT-06b: reportDriverIncident and resolveAlert publish active=true and active=false to /topic/alerts")
        void reportAndResolveIncidentPublishToAlertsTopic() {
            TrackingAndAlertService service = createService();

            User driver = new User("driver1", "hash", "Nguyen Van Tai", Role.ROLE_DRIVER, true);
            driver.setUserId(1L);
            Route route = new Route("ROUTE-A", "Route A", "#2563EB", null, true);
            route.setRouteId(1L);
            ShuttleBus bus = new ShuttleBus("51B-246.80", "BUS-01", 10.77, 106.69, 28.0, CrowdingLevel.LOW);
            bus.setBusId(1L);

            when(userRepository.findByUsername("driver1")).thenReturn(Optional.of(driver));
            when(routeRepository.findById(1L)).thenReturn(Optional.of(route));
            when(shuttleBusRepository.findById(1L)).thenReturn(Optional.of(bus));
            when(incidentAlertRepository.save(any(IncidentAlert.class))).thenAnswer(inv -> {
                IncidentAlert alert = inv.getArgument(0);
                if (alert.getAlertId() == null) {
                    alert.setAlertId(99L);
                }
                return alert;
            });

            IncidentAlertDto created = service.reportDriverIncident(
                    "driver1",
                    new CreateIncidentRequest(1L, 1L, IncidentType.TRAFFIC_JAM, "Ket xe Vo Van Tan", "Tre 10 phut")
            );
            assertThat(created.alertId()).isEqualTo(99L);
            assertThat(created.active()).isTrue();

            IncidentAlert stored = new IncidentAlert(driver, route, bus, IncidentType.TRAFFIC_JAM, "Ket xe Vo Van Tan", "Tre 10 phut");
            stored.setAlertId(99L);
            when(incidentAlertRepository.findById(99L)).thenReturn(Optional.of(stored));

            IncidentAlertDto resolved = service.resolveAlert(99L);
            assertThat(resolved.active()).isFalse();
            assertThat(resolved.resolvedAt()).isNotNull();

            ArgumentCaptor<IncidentAlertDto> captor = ArgumentCaptor.forClass(IncidentAlertDto.class);
            verify(messagingTemplate, org.mockito.Mockito.times(2)).convertAndSend(eq("/topic/alerts"), captor.capture());
            List<IncidentAlertDto> published = captor.getAllValues();
            assertThat(published.get(0).active()).isTrue();
            assertThat(published.get(1).active()).isFalse();
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles("test")
    @DisplayName("Component & Security Tests: Driver Operations, Admin CRUD, BCrypt & RBAC (CT-03)")
    class ComponentAndSecurityTests {

        @Autowired private MockMvc mockMvc;
        @Autowired private ObjectMapper objectMapper;
        @Autowired private RouteRepository routeRepository;
        @Autowired private ShuttleBusRepository shuttleBusRepository;
        @Autowired private BusStopRepository busStopRepository;
        @Autowired private StopLookupLogRepository stopLookupLogRepository;
        @Autowired private UserRepository userRepository;
        @Autowired private PasswordEncoder passwordEncoder;
        @Autowired private MockGpsSimulatorService mockGpsSimulatorService;

        @Test
        @Transactional
        @WithMockUser(username = "driver2", roles = "DRIVER")
        @DisplayName("CT-03a: Driver full shift lifecycle, options endpoint, crowding update, incident report & end shift")
        void driverFullOperationsFlow() throws Exception {
            mockMvc.perform(get("/driver"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/driver/options"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.routes.length()").value(2))
                    .andExpect(jsonPath("$.buses.length()").value(2))
                    .andExpect(jsonPath("$.activeBusIds.length()").value(1));

            mockMvc.perform(get("/api/driver/shifts/current"))
                    .andExpect(status().isNoContent());

            Route routeB = routeRepository.findByRouteCode("ROUTE-B").orElseThrow();
            ShuttleBus bus02 = shuttleBusRepository.findByBusCode("BUS-02").orElseThrow();

            String startBody = """
                    {"routeId": %d, "busId": %d}
                    """.formatted(routeB.getRouteId(), bus02.getBusId());

            MvcResult startResult = mockMvc.perform(post("/api/driver/shifts/start")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(startBody))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.busCode").value("BUS-02"))
                    .andReturn();

            long shiftId = objectMapper.readTree(startResult.getResponse().getContentAsString()).get("shiftId").asLong();

            // Duplicate start by same driver must return 409 Conflict
            mockMvc.perform(post("/api/driver/shifts/start")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(startBody))
                    .andExpect(status().isConflict());

            mockMvc.perform(get("/api/driver/shifts/current"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.shiftId").value(shiftId));

            mockMvc.perform(patch("/api/driver/shifts/{id}/crowding", shiftId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"crowdingLevel\":\"FULL\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.crowdingLevel").value("FULL"));

            mockMvc.perform(post("/api/driver/incidents")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "routeId": %d,
                                      "busId": %d,
                                      "incidentType": "TRAFFIC_JAM",
                                      "title": "Ket xe Nguyen Van Linh",
                                      "remarks": "Cham 5 phut"
                                    }
                                    """.formatted(routeB.getRouteId(), bus02.getBusId())))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.active").value(true))
                    .andExpect(jsonPath("$.incidentType").value("TRAFFIC_JAM"));

            mockMvc.perform(post("/api/driver/shifts/{id}/end", shiftId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("ENDED"));
        }

        @Test
        @Transactional
        @WithMockUser(username = "admin", roles = "ADMIN")
        @DisplayName("CT-03b: Admin CRUD (Stops+FK, Routes, Buses, Schedules, Drivers BCrypt) and Broadcast/Resolve Alerts")
        void adminCrudAndAlertsFlow() throws Exception {
            mockMvc.perform(get("/admin"))
                    .andExpect(status().isOk());

            // 1. BusStop CRUD + FK-safe delete after StopLookupLog exists
            MvcResult stopRes = mockMvc.perform(post("/api/admin/stops")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"stopName":"Tram Test Moi","latitude":10.7501,"longitude":106.6801}
                                    """))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.stopName").value("Tram Test Moi"))
                    .andReturn();
            long newStopId = objectMapper.readTree(stopRes.getResponse().getContentAsString()).get("stopId").asLong();

            BusStop savedStop = busStopRepository.findById(newStopId).orElseThrow();
            stopLookupLogRepository.save(new StopLookupLog(savedStop, LocalDateTime.now()));

            mockMvc.perform(put("/api/admin/stops/{id}", newStopId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"stopName":"Tram Test Da Sua","latitude":10.7505,"longitude":106.6805}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.stopName").value("Tram Test Da Sua"));

            // 2. Route CRUD + Schedule CRUD
            MvcResult routeRes = mockMvc.perform(post("/api/admin/routes")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "routeCode": "ROUTE-C",
                                      "routeName": "Route C Test",
                                      "colorHex": "#9333EA",
                                      "active": true,
                                      "stops": [{"stopId": %d, "stopSequence": 1, "avgTravelMins": 0}]
                                    }
                                    """.formatted(newStopId)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.routeCode").value("ROUTE-C"))
                    .andExpect(jsonPath("$.stops.length()").value(1))
                    .andReturn();
            long newRouteId = objectMapper.readTree(routeRes.getResponse().getContentAsString()).get("routeId").asLong();

            MvcResult schedRes = mockMvc.perform(post("/api/admin/schedules")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"routeId": %d, "departureTime": "08:15:00", "dayType": "WEEKDAY"}
                                    """.formatted(newRouteId)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.dayType").value("WEEKDAY"))
                    .andReturn();
            long newSchedId = objectMapper.readTree(schedRes.getResponse().getContentAsString()).get("scheduleId").asLong();

            mockMvc.perform(delete("/api/admin/schedules/{id}", newSchedId))
                    .andExpect(status().isNoContent());

            mockMvc.perform(delete("/api/admin/routes/{id}", newRouteId))
                    .andExpect(status().isNoContent());

            mockMvc.perform(delete("/api/admin/stops/{id}", newStopId))
                    .andExpect(status().isNoContent());

            // 3. ShuttleBus CRUD
            MvcResult busRes = mockMvc.perform(post("/api/admin/buses")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"busCode":"BUS-99","plateNumber":"51B-999.99","avgSpeedKmh":30.0,"crowdingLevel":"LOW"}
                                    """))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.busCode").value("BUS-99"))
                    .andReturn();
            long newBusId = objectMapper.readTree(busRes.getResponse().getContentAsString()).get("busId").asLong();

            mockMvc.perform(delete("/api/admin/buses/{id}", newBusId))
                    .andExpect(status().isNoContent());

            // 4. Driver CRUD + BCrypt Password Encoding Verification
            MvcResult driverRes = mockMvc.perform(post("/api/admin/drivers")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"username":"driver_new","password":"secret123","fullName":"Le Van Moi","active":true}
                                    """))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.username").value("driver_new"))
                    .andExpect(jsonPath("$.role").value("ROLE_DRIVER"))
                    .andReturn();
            long newDriverId = objectMapper.readTree(driverRes.getResponse().getContentAsString()).get("userId").asLong();

            User savedDriver = userRepository.findByUsername("driver_new").orElseThrow();
            assertThat(savedDriver.getPasswordHash()).isNotEqualTo("secret123");
            assertThat(passwordEncoder.matches("secret123", savedDriver.getPasswordHash())).isTrue();

            mockMvc.perform(delete("/api/admin/drivers/{id}", newDriverId))
                    .andExpect(status().isNoContent());

            // 5. Admin Broadcast Campus Notice & Resolve
            MvcResult alertRes = mockMvc.perform(post("/api/admin/alerts")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"incidentType":"CAMPUS_NOTICE","title":"Thong bao nghi le","remarks":"Chay giam tan suat"}
                                    """))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.active").value(true))
                    .andReturn();
            long alertId = objectMapper.readTree(alertRes.getResponse().getContentAsString()).get("alertId").asLong();

            mockMvc.perform(patch("/api/admin/alerts/{id}/resolve", alertId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(false))
                    .andExpect(jsonPath("$.resolvedAt").isNotEmpty());
        }

        @Test
        @WithMockUser(username = "admin", roles = "ADMIN")
        @DisplayName("CT-03c: Admin simulator status/toggle works and Admin is forbidden on /api/driver/**")
        void adminSimulatorToggleAndRbac() throws Exception {
            boolean initialState = mockGpsSimulatorService.isEnabled();
            try {
                mockMvc.perform(get("/api/admin/simulator/status"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.enabled").value(initialState));

                MvcResult toggledRes = mockMvc.perform(post("/api/admin/simulator/toggle"))
                        .andExpect(status().isOk())
                        .andReturn();
                JsonNode node = objectMapper.readTree(toggledRes.getResponse().getContentAsString());
                assertThat(node.get("enabled").asBoolean()).isEqualTo(!initialState);

                // Admin cannot call driver API
                mockMvc.perform(get("/api/driver/options"))
                        .andExpect(status().isForbidden());
            } finally {
                mockGpsSimulatorService.setEnabled(initialState);
            }
        }

        @Test
        @WithMockUser(username = "driver1", roles = "DRIVER")
        @DisplayName("CT-03d: ROLE_DRIVER receives 403 Forbidden on Admin CRUD and Simulator endpoints")
        void driverForbiddenOnAdminEndpoints() throws Exception {
            mockMvc.perform(post("/api/admin/simulator/toggle"))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/admin/alerts")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"Test\"}"))
                    .andExpect(status().isForbidden());
        }
    }
}
