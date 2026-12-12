package com.fullstackavengers.shuttletracker;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.transaction.annotation.Transactional;

import com.fullstackavengers.shuttletracker.config.DataInitializer;
import com.fullstackavengers.shuttletracker.model.BusStop;
import com.fullstackavengers.shuttletracker.model.IncidentAlert;
import com.fullstackavengers.shuttletracker.model.IncidentType;
import com.fullstackavengers.shuttletracker.model.Role;
import com.fullstackavengers.shuttletracker.model.Route;
import com.fullstackavengers.shuttletracker.model.RouteStop;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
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

@SpringBootTest(classes = ShuttleTrackerApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ShuttleTrackerApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DataInitializer dataInitializer;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RouteRepository routeRepository;

    @Autowired
    private BusStopRepository busStopRepository;

    @Autowired
    private RouteStopRepository routeStopRepository;

    @Autowired
    private ScheduleRepository scheduleRepository;

    @Autowired
    private ShuttleBusRepository shuttleBusRepository;

    @Autowired
    private ShiftRepository shiftRepository;

    @Autowired
    private IncidentAlertRepository incidentAlertRepository;

    @Autowired
    private StopLookupLogRepository stopLookupLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void contextLoadsAndSeedsInitialDataIdempotently() {
        assertThat(userRepository.count()).isEqualTo(3);
        assertThat(userRepository.findByUsername("admin"))
                .isPresent()
                .get()
                .satisfies(u -> {
                    assertThat(u.getRole()).isEqualTo(Role.ROLE_ADMIN);
                    assertThat(passwordEncoder.matches("123456", u.getPasswordHash())).isTrue();
                });
        assertThat(userRepository.findByUsername("driver1")).isPresent();
        assertThat(userRepository.findByUsername("driver2")).isPresent();

        assertThat(routeRepository.count()).isEqualTo(2);
        assertThat(busStopRepository.count()).isEqualTo(6);
        assertThat(routeStopRepository.count()).isEqualTo(8);
        assertThat(scheduleRepository.count()).isGreaterThanOrEqualTo(10);
        assertThat(shuttleBusRepository.count()).isEqualTo(2);
        assertThat(shiftRepository.findByStatus(ShiftStatus.ACTIVE)).hasSize(1);

        // Calling DataInitializer again must be a no-op (no duplicate rows)
        dataInitializer.run();
        assertThat(userRepository.count()).isEqualTo(3);
        assertThat(routeRepository.count()).isEqualTo(2);
        assertThat(busStopRepository.count()).isEqualTo(6);
        assertThat(shuttleBusRepository.count()).isEqualTo(2);
        assertThat(shiftRepository.findByStatus(ShiftStatus.ACTIVE)).hasSize(1);
    }

    @Test
    @Transactional
    void repositoriesQueryAndPersistCorrectly() {
        Route routeA = routeRepository.findByRouteCode("ROUTE-A").orElseThrow();
        List<RouteStop> stops = routeStopRepository.findByRouteRouteIdOrderByStopSequenceAsc(routeA.getRouteId());
        assertThat(stops).hasSize(4);
        assertThat(stops).extracting(RouteStop::getStopSequence).containsExactly(1, 2, 3, 4);

        assertThat(scheduleRepository.findByRouteRouteIdOrderByDepartureTimeAsc(routeA.getRouteId())).isNotEmpty();

        User admin = userRepository.findByUsername("admin").orElseThrow();
        IncidentAlert notice = new IncidentAlert(
                admin,
                null,
                null,
                IncidentType.CAMPUS_NOTICE,
                "Thong bao toan truong",
                "Xe buyt hoat dong binh thuong"
        );
        incidentAlertRepository.save(notice);
        assertThat(incidentAlertRepository.findByActiveTrueOrderByCreatedAtDesc()).hasSize(1);
        assertThat(incidentAlertRepository.existsByReportedByUserId(admin.getUserId())).isTrue();
        assertThat(incidentAlertRepository.findByRouteRouteId(routeA.getRouteId())).isEmpty();

        User driver1 = userRepository.findByUsername("driver1").orElseThrow();
        Long bus01Id = shuttleBusRepository.findByBusCode("BUS-01").orElseThrow().getBusId();
        assertThat(incidentAlertRepository.findByBusBusId(bus01Id)).isEmpty();
        assertThat(shiftRepository.existsByRouteRouteIdAndStatus(routeA.getRouteId(), ShiftStatus.ACTIVE)).isTrue();
        assertThat(shiftRepository.existsByRouteRouteId(routeA.getRouteId())).isTrue();
        assertThat(shiftRepository.existsByBusBusId(bus01Id)).isTrue();
        assertThat(shiftRepository.existsByDriverUserId(driver1.getUserId())).isTrue();

        BusStop firstStop = stops.get(0).getStop();
        stopLookupLogRepository.save(new StopLookupLog(firstStop, LocalDateTime.now()));
        assertThat(stopLookupLogRepository.countByStopStopId(firstStop.getStopId())).isEqualTo(1);
        stopLookupLogRepository.deleteByStopStopId(firstStop.getStopId());
        assertThat(stopLookupLogRepository.countByStopStopId(firstStop.getStopId())).isZero();
    }

    @Test
    void formLoginAuthenticatesSeededUsersAndRejectsInvalidPassword() throws Exception {
        mockMvc.perform(formLogin("/login").user("admin").password("123456"))
                .andExpect(authenticated().withUsername("admin").withRoles("ADMIN"))
                .andExpect(redirectedUrl("/redirect-by-role"));

        mockMvc.perform(formLogin("/login").user("driver1").password("123456"))
                .andExpect(authenticated().withUsername("driver1").withRoles("DRIVER"))
                .andExpect(redirectedUrl("/redirect-by-role"));

        mockMvc.perform(formLogin("/login").user("driver1").password("wrongpass"))
                .andExpect(unauthenticated());
    }

    @Test
    void anonymousUserIsBlockedFromProtectedEndpoints() throws Exception {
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
    void driverCannotAccessAdminEndpoints() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/routes"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminCannotAccessDriverEndpoints() throws Exception {
        mockMvc.perform(get("/driver"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/driver/shifts"))
                .andExpect(status().isForbidden());
    }

    @Test
    void sockJsEndpointIsPubliclyAccessible() throws Exception {
        mockMvc.perform(get("/ws/info"))
                .andExpect(status().isOk());
    }
}
