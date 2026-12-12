package com.fullstackavengers.shuttletracker.config;

import com.fullstackavengers.shuttletracker.model.BusStop;
import com.fullstackavengers.shuttletracker.model.CrowdingLevel;
import com.fullstackavengers.shuttletracker.model.Role;
import com.fullstackavengers.shuttletracker.model.Route;
import com.fullstackavengers.shuttletracker.model.RouteStop;
import com.fullstackavengers.shuttletracker.model.Schedule;
import com.fullstackavengers.shuttletracker.model.Shift;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
import com.fullstackavengers.shuttletracker.model.ShuttleBus;
import com.fullstackavengers.shuttletracker.model.User;
import com.fullstackavengers.shuttletracker.repository.BusStopRepository;
import com.fullstackavengers.shuttletracker.repository.RouteRepository;
import com.fullstackavengers.shuttletracker.repository.RouteStopRepository;
import com.fullstackavengers.shuttletracker.repository.ScheduleRepository;
import com.fullstackavengers.shuttletracker.repository.ShiftRepository;
import com.fullstackavengers.shuttletracker.repository.ShuttleBusRepository;
import com.fullstackavengers.shuttletracker.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserRepository userRepository;
    private final RouteRepository routeRepository;
    private final BusStopRepository busStopRepository;
    private final RouteStopRepository routeStopRepository;
    private final ScheduleRepository scheduleRepository;
    private final ShuttleBusRepository shuttleBusRepository;
    private final ShiftRepository shiftRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(UserRepository userRepository,
                           RouteRepository routeRepository,
                           BusStopRepository busStopRepository,
                           RouteStopRepository routeStopRepository,
                           ScheduleRepository scheduleRepository,
                           ShuttleBusRepository shuttleBusRepository,
                           ShiftRepository shiftRepository,
                           PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.routeRepository = routeRepository;
        this.busStopRepository = busStopRepository;
        this.routeStopRepository = routeStopRepository;
        this.scheduleRepository = scheduleRepository;
        this.shuttleBusRepository = shuttleBusRepository;
        this.shiftRepository = shiftRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0 || routeRepository.count() > 0) {
            log.info("Database already contains data. Skipping sample data initialization.");
            return;
        }

        log.info("Database is empty. Seeding initial Campus Shuttle Tracker data...");

        // 1. Seed Users (1 Admin + 2 Drivers)
        User admin = new User(
                "admin",
                passwordEncoder.encode("123456"),
                "Quản trị viên Hệ thống",
                Role.ROLE_ADMIN,
                true
        );
        User driver1 = new User(
                "driver1",
                passwordEncoder.encode("123456"),
                "Nguyễn Văn Tài",
                Role.ROLE_DRIVER,
                true
        );
        User driver2 = new User(
                "driver2",
                passwordEncoder.encode("123456"),
                "Trần Minh Hùng",
                Role.ROLE_DRIVER,
                true
        );
        userRepository.saveAll(List.of(admin, driver1, driver2));

        // 2. Seed 6 Bus Stops around Đại học Mở TP.HCM (Ho Chi Minh City Open University)
        BusStop stopVoVanTan = new BusStop("Cơ sở 97 Võ Văn Tần (Q.3)", 10.7763, 106.6902);
        BusStop stopHoHaoHon = new BusStop("Cơ sở 35-37 Hồ Hảo Hớn (Q.1)", 10.7654, 106.6928);
        BusStop stopMaiThiLuu = new BusStop("Cơ sở 02 Mai Thị Lựu (Q.1)", 10.7885, 106.6975);
        BusStop stopNguyenKiem = new BusStop("Cơ sở 371 Nguyễn Kiệm (Gò Vấp)", 10.8172, 106.6774);
        BusStop stopNguyenVanLinh = new BusStop("Trạm Trung chuyển Nguyễn Văn Linh (Q.7)", 10.7315, 106.7018);
        BusStop stopNhonDuc = new BusStop("Cơ sở Nhơn Đức (Nhà Bè)", 10.6762, 106.6908);

        busStopRepository.saveAll(List.of(
                stopVoVanTan,
                stopHoHaoHon,
                stopMaiThiLuu,
                stopNguyenKiem,
                stopNguyenVanLinh,
                stopNhonDuc
        ));

        // 3. Seed 2 Routes (Route A & Route B) with GeoJSON LineString polylines
        String routeAGeoJson = """
                {"type":"LineString","coordinates":[[106.6902,10.7763],[106.6928,10.7654],[106.6975,10.7885],[106.6774,10.8172]]}
                """.trim();
        Route routeA = new Route(
                "ROUTE-A",
                "Route A: Võ Văn Tần - Hồ Hảo Hớn - Mai Thị Lựu - Nguyễn Kiệm",
                "#2563EB",
                routeAGeoJson,
                true
        );

        String routeBGeoJson = """
                {"type":"LineString","coordinates":[[106.6902,10.7763],[106.6928,10.7654],[106.7018,10.7315],[106.6908,10.6762]]}
                """.trim();
        Route routeB = new Route(
                "ROUTE-B",
                "Route B: Võ Văn Tần - Hồ Hảo Hớn - Nguyễn Văn Linh - Nhơn Đức",
                "#16A34A",
                routeBGeoJson,
                true
        );
        routeRepository.saveAll(List.of(routeA, routeB));

        // 4. Seed RouteStops in sequence
        routeStopRepository.saveAll(List.of(
                new RouteStop(routeA, stopVoVanTan, 1, 0),
                new RouteStop(routeA, stopHoHaoHon, 2, 6),
                new RouteStop(routeA, stopMaiThiLuu, 3, 10),
                new RouteStop(routeA, stopNguyenKiem, 4, 15),

                new RouteStop(routeB, stopVoVanTan, 1, 0),
                new RouteStop(routeB, stopHoHaoHon, 2, 6),
                new RouteStop(routeB, stopNguyenVanLinh, 3, 14),
                new RouteStop(routeB, stopNhonDuc, 4, 18)
        ));

        // 5. Seed Schedules
        scheduleRepository.saveAll(List.of(
                new Schedule(routeA, LocalTime.of(6, 30), "WEEKDAY"),
                new Schedule(routeA, LocalTime.of(7, 30), "WEEKDAY"),
                new Schedule(routeA, LocalTime.of(9, 0), "WEEKDAY"),
                new Schedule(routeA, LocalTime.of(11, 30), "WEEKDAY"),
                new Schedule(routeA, LocalTime.of(13, 30), "WEEKDAY"),
                new Schedule(routeA, LocalTime.of(17, 0), "WEEKDAY"),
                new Schedule(routeA, LocalTime.of(8, 0), "WEEKEND"),

                new Schedule(routeB, LocalTime.of(6, 15), "WEEKDAY"),
                new Schedule(routeB, LocalTime.of(7, 15), "WEEKDAY"),
                new Schedule(routeB, LocalTime.of(9, 30), "WEEKDAY"),
                new Schedule(routeB, LocalTime.of(12, 30), "WEEKDAY"),
                new Schedule(routeB, LocalTime.of(16, 30), "WEEKDAY"),
                new Schedule(routeB, LocalTime.of(17, 45), "WEEKDAY"),
                new Schedule(routeB, LocalTime.of(8, 30), "WEEKEND")
        ));

        // 6. Seed 2 Shuttle Buses (BUS-01, BUS-02)
        ShuttleBus bus01 = new ShuttleBus(
                "51B-246.80",
                "BUS-01",
                stopVoVanTan.getLatitude(),
                stopVoVanTan.getLongitude(),
                28.0,
                CrowdingLevel.LOW
        );
        ShuttleBus bus02 = new ShuttleBus(
                "51B-357.91",
                "BUS-02",
                stopNguyenVanLinh.getLatitude(),
                stopNguyenVanLinh.getLongitude(),
                32.0,
                CrowdingLevel.MODERATE
        );
        shuttleBusRepository.saveAll(List.of(bus01, bus02));

        // 7. Seed 1 ACTIVE Shift for immediate testing (driver1 -> BUS-01 on ROUTE-A)
        Shift activeShift = new Shift(
                driver1,
                routeA,
                bus01,
                LocalDateTime.now(),
                ShiftStatus.ACTIVE
        );
        shiftRepository.save(activeShift);

        log.info("Seeded sample data successfully: 3 users, 6 bus stops, 2 routes, 2 buses, and 1 ACTIVE shift.");
    }
}
