package com.fullstackavengers.shuttletracker;

import com.fullstackavengers.shuttletracker.model.BusStop;
import com.fullstackavengers.shuttletracker.model.Role;
import com.fullstackavengers.shuttletracker.model.Route;
import com.fullstackavengers.shuttletracker.model.Shift;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
import com.fullstackavengers.shuttletracker.model.ShuttleBus;
import com.fullstackavengers.shuttletracker.model.StopLookupLog;
import com.fullstackavengers.shuttletracker.model.User;
import com.fullstackavengers.shuttletracker.repository.BusStopRepository;
import com.fullstackavengers.shuttletracker.repository.RouteRepository;
import com.fullstackavengers.shuttletracker.repository.ShiftRepository;
import com.fullstackavengers.shuttletracker.repository.ShuttleBusRepository;
import com.fullstackavengers.shuttletracker.repository.StopLookupLogRepository;
import com.fullstackavengers.shuttletracker.repository.UserRepository;
import com.fullstackavengers.shuttletracker.simulator.MockGpsSimulatorService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Lab 4: Dependability, Boundary, Fault Injection & Security Tests")
class DependabilityAndSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private RouteRepository routeRepository;
    @Autowired private BusStopRepository busStopRepository;
    @Autowired private ShuttleBusRepository shuttleBusRepository;
    @Autowired private ShiftRepository shiftRepository;
    @Autowired private StopLookupLogRepository stopLookupLogRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private MockGpsSimulatorService mockGpsSimulatorService;

    // ==================== BOUNDARY TESTS (DEP-01 .. DEP-05) ====================

    @Test
    @Transactional
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("DEP-01: BusStop rejects out-of-range latitude/longitude (>90 or >180) with 400")
    void busStopRejectsInvalidCoordinates() throws Exception {
        mockMvc.perform(post("/api/admin/stops")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stopName\":\"Invalid Lat\",\"latitude\":95.5,\"longitude\":106.69}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/admin/stops")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stopName\":\"Invalid Lng\",\"latitude\":10.77,\"longitude\":-185.0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("DEP-02: ShuttleBus rejects invalid GPS coordinates or negative/unrealistic speed with 400")
    void shuttleBusRejectsInvalidCoordinatesAndSpeed() throws Exception {
        mockMvc.perform(post("/api/admin/buses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"busCode\":\"BUS-BAD1\",\"plateNumber\":\"51B-000.01\",\"currentLat\":999.0,\"currentLng\":106.69,\"avgSpeedKmh\":30.0}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/admin/buses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"busCode\":\"BUS-BAD2\",\"plateNumber\":\"51B-000.02\",\"avgSpeedKmh\":-15.0}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/admin/buses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"busCode\":\"BUS-BAD3\",\"plateNumber\":\"51B-000.03\",\"avgSpeedKmh\":250.0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("DEP-03: Route rejects malformed/injection colorHex values with 400")
    void routeRejectsInvalidColorHex() throws Exception {
        mockMvc.perform(post("/api/admin/routes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"routeCode\":\"ROUTE-XSS\",\"routeName\":\"Bad Color\",\"colorHex\":\"red;background:url(x)\",\"active\":true}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/admin/routes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"routeCode\":\"ROUTE-HEX\",\"routeName\":\"Short Hex\",\"colorHex\":\"#12345\",\"active\":true}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("DEP-04: Oversized alert title (>160 chars) returns 400 and non-existent IDs return 404")
    void oversizedTitleAndNonExistentIdsHandledCleanly() throws Exception {
        String longTitle = "A".repeat(165);
        mockMvc.perform(post("/api/admin/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"incidentType\":\"CAMPUS_NOTICE\",\"title\":\"" + longTitle + "\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/public/stops/999999/eta"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/admin/alerts/999999/resolve"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("DEP-05: GPS Jitter Filter boundary accepts <=250m (~244m) and rejects >250m (~267m)")
    void gpsJitterExactBoundaryValidation() {
        // ~0.0022 deg lat ~ 244.6m (<= 250m -> accepted)
        assertThat(mockGpsSimulatorService.shouldAcceptGpsUpdate(10.7763, 106.6902, 10.7785, 106.6902, false))
                .isTrue();
        // ~0.0024 deg lat ~ 266.9m (> 250m -> rejected)
        assertThat(mockGpsSimulatorService.shouldAcceptGpsUpdate(10.7763, 106.6902, 10.7787, 106.6902, false))
                .isFalse();
        // Initial placement allows jump > 250m
        assertThat(mockGpsSimulatorService.shouldAcceptGpsUpdate(10.7763, 106.6902, 10.7787, 106.6902, true))
                .isTrue();
    }

    // ==================== FAULT INJECTION & RECOVERY (FLT-01 .. FLT-04) ====================

    @Test
    @Transactional
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("FLT-01: Deleting Route, Bus, or Driver with active/historical shifts returns safe 409 Conflict (no 500)")
    void fkProtectedDeleteReturnsConflictNotServerError() throws Exception {
        Route routeA = routeRepository.findByRouteCode("ROUTE-A").orElseThrow();
        ShuttleBus bus01 = shuttleBusRepository.findByBusCode("BUS-01").orElseThrow();
        User driver1 = userRepository.findByUsername("driver1").orElseThrow();

        mockMvc.perform(delete("/api/admin/routes/{id}", routeA.getRouteId()))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/admin/buses/{id}", bus01.getBusId()))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/admin/drivers/{id}", driver1.getUserId()))
                .andExpect(status().isConflict());
    }

    @Test
    @Transactional
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("FLT-02: Deleting a BusStop that has StopLookupLog records cascades cleanly without 500 error")
    void deleteBusStopWithLookupLogsSucceedsCleanly() throws Exception {
        BusStop tempStop = busStopRepository.save(new BusStop("Temp FK Stop", 10.7711, 106.6911));
        stopLookupLogRepository.save(new StopLookupLog(tempStop, LocalDateTime.now()));
        assertThat(stopLookupLogRepository.countByStopStopId(tempStop.getStopId())).isEqualTo(1);

        mockMvc.perform(delete("/api/admin/stops/{id}", tempStop.getStopId()))
                .andExpect(status().isNoContent());

        assertThat(busStopRepository.findById(tempStop.getStopId())).isEmpty();
        assertThat(stopLookupLogRepository.countByStopStopId(tempStop.getStopId())).isZero();
    }

    @Test
    @Transactional
    @WithMockUser(username = "driver1", roles = "DRIVER")
    @DisplayName("FLT-03: Ending or updating an already ENDED shift returns 409 Conflict")
    void operatingOnEndedShiftReturnsConflict() throws Exception {
        Shift activeShift = shiftRepository.findByStatus(ShiftStatus.ACTIVE).get(0);

        mockMvc.perform(post("/api/driver/shifts/{id}/end", activeShift.getShiftId()))
                .andExpect(status().isOk());

        // Second end attempt must fail with 409 Conflict
        mockMvc.perform(post("/api/driver/shifts/{id}/end", activeShift.getShiftId()))
                .andExpect(status().isConflict());

        // Crowding update on ENDED shift must fail with 409 Conflict
        mockMvc.perform(patch("/api/driver/shifts/{id}/crowding", activeShift.getShiftId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"crowdingLevel\":\"FULL\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @Transactional
    @DisplayName("FLT-04: Disabled account (active=false) cannot log in via formLogin")
    void disabledDriverAccountCannotLogin() throws Exception {
        userRepository.save(new User(
                "driver_locked",
                passwordEncoder.encode("123456"),
                "Locked Driver",
                Role.ROLE_DRIVER,
                false
        ));

        mockMvc.perform(formLogin("/login").user("driver_locked").password("123456"))
                .andExpect(unauthenticated());
    }

    // ==================== SECURITY ENGINEERING TESTS (SEC-01 .. SEC-06) ====================

    @Test
    @Transactional
    @WithMockUser(username = "driver2", roles = "DRIVER")
    @DisplayName("SEC-01 (IDOR): driver2 cannot update crowding or end driver1's active shift (403 Forbidden)")
    void driverCannotManipulateAnotherDriversShift() throws Exception {
        Shift driver1Shift = shiftRepository.findByStatus(ShiftStatus.ACTIVE).get(0);
        assertThat(driver1Shift.getDriver().getUsername()).isEqualTo("driver1");

        mockMvc.perform(patch("/api/driver/shifts/{id}/crowding", driver1Shift.getShiftId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"crowdingLevel\":\"FULL\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/driver/shifts/{id}/end", driver1Shift.getShiftId()))
                .andExpect(status().isForbidden());
    }

    @Test
    @Transactional
    @WithMockUser(username = "driver1", roles = "DRIVER")
    @DisplayName("SEC-02 (Privilege Escalation): Driver cannot broadcast CAMPUS_NOTICE via driver incident endpoint")
    void driverCannotBroadcastCampusNotice() throws Exception {
        mockMvc.perform(post("/api/driver/incidents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"incidentType\":\"CAMPUS_NOTICE\",\"title\":\"Fake Campus Alert\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SEC-03 (SQL Injection): SQLi payload in login form is safely rejected")
    void sqlInjectionInLoginIsRejected() throws Exception {
        mockMvc.perform(formLogin("/login").user("admin' OR '1'='1").password("' OR '1'='1"))
                .andExpect(unauthenticated());

        mockMvc.perform(formLogin("/login").user("' OR 1=1 --").password("anything"))
                .andExpect(unauthenticated());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("SEC-04 (Sensitive Data Exposure): Driver list API never leaks passwordHash or BCrypt hashes")
    void apiNeverExposesPasswordHashes() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/admin/drivers"))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("passwordHash");
        assertThat(body).doesNotContain("$2a$");
        assertThat(body).doesNotContain("$2b$");
    }

    @Test
    @Transactional
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("SEC-05 (Weak Credentials): Admin creating driver with password < 6 chars returns 400")
    void weakDriverPasswordIsRejected() throws Exception {
        mockMvc.perform(post("/api/admin/drivers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"driver_weak\",\"password\":\"123\",\"fullName\":\"Weak Pass\",\"active\":true}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("SEC-06 (Stored XSS Prevention): student-tracker.js escapes Leaflet tooltip HTML")
    void leafletTooltipsAreHtmlEscaped() throws Exception {
        String js = Files.readString(Path.of("src/main/resources/static/js/student-tracker.js"));
        assertThat(js).doesNotContain(".bindTooltip(`${route.routeCode}: ${route.routeName}`");
        assertThat(js).doesNotContain("marker.bindTooltip(stop.stopName,");
        assertThat(js).contains("escapeHtml(route.routeCode)");
        assertThat(js).contains("escapeHtml(stop.stopName)");
    }
}
