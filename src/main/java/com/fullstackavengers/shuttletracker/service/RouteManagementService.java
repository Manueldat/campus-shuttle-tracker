package com.fullstackavengers.shuttletracker.service;

import com.fullstackavengers.shuttletracker.dto.BusStopDto;
import com.fullstackavengers.shuttletracker.dto.BusStopRequest;
import com.fullstackavengers.shuttletracker.dto.DriverAccountDto;
import com.fullstackavengers.shuttletracker.dto.DriverAccountRequest;
import com.fullstackavengers.shuttletracker.dto.RouteStopDto;
import com.fullstackavengers.shuttletracker.dto.RouteStopInput;
import com.fullstackavengers.shuttletracker.dto.RouteSummaryDto;
import com.fullstackavengers.shuttletracker.dto.RouteUpsertRequest;
import com.fullstackavengers.shuttletracker.dto.ScheduleDto;
import com.fullstackavengers.shuttletracker.dto.ScheduleRequest;
import com.fullstackavengers.shuttletracker.dto.ShuttleBusDto;
import com.fullstackavengers.shuttletracker.dto.ShuttleBusRequest;
import com.fullstackavengers.shuttletracker.model.BusStop;
import com.fullstackavengers.shuttletracker.model.CrowdingLevel;
import com.fullstackavengers.shuttletracker.model.IncidentAlert;
import com.fullstackavengers.shuttletracker.model.Role;
import com.fullstackavengers.shuttletracker.model.Route;
import com.fullstackavengers.shuttletracker.model.RouteStop;
import com.fullstackavengers.shuttletracker.model.Schedule;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
import com.fullstackavengers.shuttletracker.model.ShuttleBus;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class RouteManagementService {

    private static final String DEFAULT_ROUTE_COLOR = "#2563EB";
    private static final String HEX_COLOR_PATTERN = "^#[0-9A-Fa-f]{6}$";
    private static final double DEFAULT_AVG_SPEED_KMH = 25.0;
    private static final double MAX_BUS_SPEED_KMH = 120.0;
    private static final int MIN_PASSWORD_LENGTH = 6;

    private final RouteRepository routeRepository;
    private final BusStopRepository busStopRepository;
    private final RouteStopRepository routeStopRepository;
    private final ScheduleRepository scheduleRepository;
    private final ShuttleBusRepository shuttleBusRepository;
    private final ShiftRepository shiftRepository;
    private final IncidentAlertRepository incidentAlertRepository;
    private final StopLookupLogRepository stopLookupLogRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public RouteManagementService(RouteRepository routeRepository,
                                  BusStopRepository busStopRepository,
                                  RouteStopRepository routeStopRepository,
                                  ScheduleRepository scheduleRepository,
                                  ShuttleBusRepository shuttleBusRepository,
                                  ShiftRepository shiftRepository,
                                  IncidentAlertRepository incidentAlertRepository,
                                  StopLookupLogRepository stopLookupLogRepository,
                                  UserRepository userRepository,
                                  PasswordEncoder passwordEncoder) {
        this.routeRepository = routeRepository;
        this.busStopRepository = busStopRepository;
        this.routeStopRepository = routeStopRepository;
        this.scheduleRepository = scheduleRepository;
        this.shuttleBusRepository = shuttleBusRepository;
        this.shiftRepository = shiftRepository;
        this.incidentAlertRepository = incidentAlertRepository;
        this.stopLookupLogRepository = stopLookupLogRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // ==================== ROUTES CRUD ====================

    @Transactional(readOnly = true)
    public List<RouteSummaryDto> getAllRoutes() {
        return routeRepository.findAll().stream()
                .sorted(Comparator.comparing(Route::getRouteId))
                .map(this::toRouteSummaryDto)
                .toList();
    }

    @Transactional
    public RouteSummaryDto createRoute(RouteUpsertRequest request) {
        validateRouteRequest(request);
        String routeCode = request.routeCode().trim().toUpperCase(Locale.ROOT);
        if (routeRepository.existsByRouteCode(routeCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã tuyến đã tồn tại: " + routeCode);
        }

        Route route = new Route(
                routeCode,
                request.routeName().trim(),
                normalizeColorHex(request.colorHex()),
                normalizeOptionalText(request.polylineGeojson()),
                request.active() == null || request.active()
        );
        Route saved = routeRepository.save(route);

        if (request.stops() != null) {
            List<RouteStop> savedStops = saveRouteStops(saved, request.stops());
            if ((saved.getPolylineGeojson() == null || saved.getPolylineGeojson().isBlank()) && savedStops.size() >= 2) {
                saved.setPolylineGeojson(buildGeoJsonLineString(savedStops));
                saved = routeRepository.save(saved);
            }
        }

        return toRouteSummaryDto(saved);
    }

    @Transactional
    public RouteSummaryDto updateRoute(Long routeId, RouteUpsertRequest request) {
        validateRouteRequest(request);
        Route route = routeRepository.findById(routeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tuyến: " + routeId));

        String routeCode = request.routeCode().trim().toUpperCase(Locale.ROOT);
        routeRepository.findByRouteCode(routeCode)
                .filter(existing -> !existing.getRouteId().equals(routeId))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã tuyến đã tồn tại: " + routeCode);
                });

        route.setRouteCode(routeCode);
        route.setRouteName(request.routeName().trim());
        route.setColorHex(normalizeColorHex(request.colorHex()));
        route.setPolylineGeojson(normalizeOptionalText(request.polylineGeojson()));
        if (request.active() != null) {
            route.setActive(request.active());
        }

        if (request.stops() != null) {
            routeStopRepository.deleteByRouteRouteId(routeId);
            routeStopRepository.flush();
            List<RouteStop> savedStops = saveRouteStops(route, request.stops());
            if ((route.getPolylineGeojson() == null || route.getPolylineGeojson().isBlank()) && savedStops.size() >= 2) {
                route.setPolylineGeojson(buildGeoJsonLineString(savedStops));
            }
        }

        Route saved = routeRepository.save(route);
        return toRouteSummaryDto(saved);
    }

    @Transactional
    public void deleteRoute(Long routeId) {
        Route route = routeRepository.findById(routeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tuyến: " + routeId));

        if (shiftRepository.existsByRouteRouteIdAndStatus(routeId, ShiftStatus.ACTIVE)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể xóa tuyến đang có ca trực ACTIVE");
        }
        if (shiftRepository.existsByRouteRouteId(routeId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tuyến đã có lịch sử ca trực. Vui lòng tắt trạng thái hoạt động thay vì xóa.");
        }

        List<IncidentAlert> linkedAlerts = incidentAlertRepository.findByRouteRouteId(routeId);
        if (!linkedAlerts.isEmpty()) {
            linkedAlerts.forEach(alert -> alert.setRoute(null));
            incidentAlertRepository.saveAll(linkedAlerts);
        }

        routeStopRepository.deleteByRouteRouteId(routeId);
        scheduleRepository.deleteByRouteRouteId(routeId);
        routeRepository.delete(route);
    }

    // ==================== BUS STOPS CRUD ====================

    @Transactional(readOnly = true)
    public List<BusStopDto> getAllStops() {
        return busStopRepository.findAllByOrderByStopIdAsc().stream()
                .map(this::toBusStopDto)
                .toList();
    }

    @Transactional
    public BusStopDto createStop(BusStopRequest request) {
        validateBusStopRequest(request);
        BusStop stop = new BusStop(request.stopName().trim(), request.latitude(), request.longitude());
        return toBusStopDto(busStopRepository.save(stop));
    }

    @Transactional
    public BusStopDto updateStop(Long stopId, BusStopRequest request) {
        validateBusStopRequest(request);
        BusStop stop = busStopRepository.findById(stopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy trạm: " + stopId));

        stop.setStopName(request.stopName().trim());
        stop.setLatitude(request.latitude());
        stop.setLongitude(request.longitude());
        return toBusStopDto(busStopRepository.save(stop));
    }

    @Transactional
    public void deleteStop(Long stopId) {
        BusStop stop = busStopRepository.findById(stopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy trạm: " + stopId));

        routeStopRepository.deleteByStopStopId(stopId);
        stopLookupLogRepository.deleteByStopStopId(stopId);
        busStopRepository.delete(stop);
    }

    // ==================== SHUTTLE BUSES CRUD ====================

    @Transactional(readOnly = true)
    public List<ShuttleBusDto> getAllBuses() {
        return shuttleBusRepository.findAll().stream()
                .sorted(Comparator.comparing(ShuttleBus::getBusId))
                .map(this::toShuttleBusDto)
                .toList();
    }

    @Transactional
    public ShuttleBusDto createBus(ShuttleBusRequest request) {
        validateShuttleBusRequest(request);
        String busCode = request.busCode().trim().toUpperCase(Locale.ROOT);
        String plateNumber = request.plateNumber().trim().toUpperCase(Locale.ROOT);

        if (shuttleBusRepository.existsByBusCode(busCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã xe đã tồn tại: " + busCode);
        }
        if (shuttleBusRepository.existsByPlateNumber(plateNumber)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Biển số xe đã tồn tại: " + plateNumber);
        }

        double speed = (request.avgSpeedKmh() != null && request.avgSpeedKmh() > 0)
                ? request.avgSpeedKmh()
                : DEFAULT_AVG_SPEED_KMH;
        CrowdingLevel crowding = request.crowdingLevel() != null ? request.crowdingLevel() : CrowdingLevel.LOW;

        ShuttleBus bus = new ShuttleBus(
                plateNumber,
                busCode,
                request.currentLat(),
                request.currentLng(),
                speed,
                crowding
        );
        return toShuttleBusDto(shuttleBusRepository.save(bus));
    }

    @Transactional
    public ShuttleBusDto updateBus(Long busId, ShuttleBusRequest request) {
        validateShuttleBusRequest(request);
        ShuttleBus bus = shuttleBusRepository.findById(busId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy xe buýt: " + busId));

        String busCode = request.busCode().trim().toUpperCase(Locale.ROOT);
        String plateNumber = request.plateNumber().trim().toUpperCase(Locale.ROOT);

        shuttleBusRepository.findByBusCode(busCode)
                .filter(existing -> !existing.getBusId().equals(busId))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã xe đã tồn tại: " + busCode);
                });

        shuttleBusRepository.findByPlateNumber(plateNumber)
                .filter(existing -> !existing.getBusId().equals(busId))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Biển số xe đã tồn tại: " + plateNumber);
                });

        bus.setBusCode(busCode);
        bus.setPlateNumber(plateNumber);
        if (request.currentLat() != null) {
            bus.setCurrentLat(request.currentLat());
        }
        if (request.currentLng() != null) {
            bus.setCurrentLng(request.currentLng());
        }
        if (request.avgSpeedKmh() != null && request.avgSpeedKmh() > 0) {
            bus.setAvgSpeedKmh(request.avgSpeedKmh());
        }
        if (request.crowdingLevel() != null) {
            bus.setCrowdingLevel(request.crowdingLevel());
        }
        bus.setLastUpdatedAt(LocalDateTime.now());

        return toShuttleBusDto(shuttleBusRepository.save(bus));
    }

    @Transactional
    public void deleteBus(Long busId) {
        ShuttleBus bus = shuttleBusRepository.findById(busId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy xe buýt: " + busId));

        if (shiftRepository.existsByBusBusIdAndStatus(busId, ShiftStatus.ACTIVE)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể xóa xe đang chạy ca trực ACTIVE");
        }
        if (shiftRepository.existsByBusBusId(busId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Xe buýt đã có lịch sử ca trực nên không thể xóa");
        }

        List<IncidentAlert> linkedAlerts = incidentAlertRepository.findByBusBusId(busId);
        if (!linkedAlerts.isEmpty()) {
            linkedAlerts.forEach(alert -> alert.setBus(null));
            incidentAlertRepository.saveAll(linkedAlerts);
        }

        shuttleBusRepository.delete(bus);
    }

    // ==================== SCHEDULES CRUD ====================

    @Transactional(readOnly = true)
    public List<ScheduleDto> getAllSchedules() {
        return scheduleRepository.findAll().stream()
                .sorted(Comparator.comparing((Schedule s) -> s.getRoute().getRouteId())
                        .thenComparing(Schedule::getDepartureTime))
                .map(this::toScheduleDto)
                .toList();
    }

    @Transactional
    public ScheduleDto createSchedule(ScheduleRequest request) {
        validateScheduleRequest(request);
        Route route = routeRepository.findById(request.routeId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tuyến: " + request.routeId()));

        Schedule schedule = new Schedule(route, request.departureTime(), request.dayType().trim().toUpperCase(Locale.ROOT));
        return toScheduleDto(scheduleRepository.save(schedule));
    }

    @Transactional
    public ScheduleDto updateSchedule(Long scheduleId, ScheduleRequest request) {
        validateScheduleRequest(request);
        Schedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch trình: " + scheduleId));

        Route route = routeRepository.findById(request.routeId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tuyến: " + request.routeId()));

        schedule.setRoute(route);
        schedule.setDepartureTime(request.departureTime());
        schedule.setDayType(request.dayType().trim().toUpperCase(Locale.ROOT));
        return toScheduleDto(scheduleRepository.save(schedule));
    }

    @Transactional
    public void deleteSchedule(Long scheduleId) {
        Schedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch trình: " + scheduleId));
        scheduleRepository.delete(schedule);
    }

    // ==================== DRIVERS CRUD ====================

    @Transactional(readOnly = true)
    public List<DriverAccountDto> getAllDrivers() {
        return userRepository.findByRole(Role.ROLE_DRIVER).stream()
                .sorted(Comparator.comparing(User::getUserId))
                .map(this::toDriverAccountDto)
                .toList();
    }

    @Transactional
    public DriverAccountDto createDriver(DriverAccountRequest request) {
        if (request == null || isBlank(request.username()) || isBlank(request.password()) || isBlank(request.fullName())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên đăng nhập, mật khẩu và họ tên không được để trống");
        }
        if (request.password().length() < MIN_PASSWORD_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu phải có ít nhất " + MIN_PASSWORD_LENGTH + " ký tự");
        }

        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tên đăng nhập đã tồn tại: " + username);
        }

        User driver = new User(
                username,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                Role.ROLE_DRIVER,
                request.active() == null || request.active()
        );
        return toDriverAccountDto(userRepository.save(driver));
    }

    @Transactional
    public DriverAccountDto updateDriver(Long userId, DriverAccountRequest request) {
        if (request == null || isBlank(request.fullName())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Họ tên tài xế không được để trống");
        }

        User driver = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài xế: " + userId));
        if (driver.getRole() != Role.ROLE_DRIVER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tài khoản này không phải tài xế");
        }

        if (!isBlank(request.username())) {
            String username = request.username().trim();
            userRepository.findByUsername(username)
                    .filter(existing -> !existing.getUserId().equals(userId))
                    .ifPresent(existing -> {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Tên đăng nhập đã tồn tại: " + username);
                    });
            driver.setUsername(username);
        }

        driver.setFullName(request.fullName().trim());
        if (!isBlank(request.password())) {
            if (request.password().length() < MIN_PASSWORD_LENGTH) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu phải có ít nhất " + MIN_PASSWORD_LENGTH + " ký tự");
            }
            driver.setPasswordHash(passwordEncoder.encode(request.password()));
        }
        if (request.active() != null) {
            driver.setActive(request.active());
        }

        return toDriverAccountDto(userRepository.save(driver));
    }

    @Transactional
    public void deleteDriver(Long userId) {
        User driver = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài xế: " + userId));
        if (driver.getRole() != Role.ROLE_DRIVER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ được phép xóa tài khoản tài xế");
        }

        if (shiftRepository.existsByDriverUserIdAndStatus(userId, ShiftStatus.ACTIVE)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể xóa tài xế đang có ca trực ACTIVE");
        }
        if (shiftRepository.existsByDriverUserId(userId) || incidentAlertRepository.existsByReportedByUserId(userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tài xế đã có lịch sử ca trực hoặc báo cáo sự cố. Vui lòng khóa (vô hiệu hóa) tài khoản thay vì xóa.");
        }

        userRepository.delete(driver);
    }

    // ==================== HELPERS ====================

    private List<RouteStop> saveRouteStops(Route route, List<RouteStopInput> stopInputs) {
        List<RouteStop> toSave = new ArrayList<>();
        int fallbackSeq = 1;
        for (RouteStopInput input : stopInputs) {
            if (input == null || input.stopId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã trạm dừng trong tuyến không hợp lệ");
            }
            BusStop stop = busStopRepository.findById(input.stopId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy trạm: " + input.stopId()));
            int seq = (input.stopSequence() != null && input.stopSequence() > 0) ? input.stopSequence() : fallbackSeq;
            int travelMins = (input.avgTravelMins() != null && input.avgTravelMins() >= 0) ? input.avgTravelMins() : 0;
            toSave.add(new RouteStop(route, stop, seq, travelMins));
            fallbackSeq++;
        }
        toSave.sort(Comparator.comparingInt(RouteStop::getStopSequence));
        return routeStopRepository.saveAll(toSave);
    }

    private String buildGeoJsonLineString(List<RouteStop> stops) {
        String coords = stops.stream()
                .sorted(Comparator.comparingInt(RouteStop::getStopSequence))
                .map(rs -> "[" + rs.getStop().getLongitude() + "," + rs.getStop().getLatitude() + "]")
                .collect(Collectors.joining(","));
        return "{\"type\":\"LineString\",\"coordinates\":[" + coords + "]}";
    }

    private void validateRouteRequest(RouteUpsertRequest request) {
        if (request == null || isBlank(request.routeCode()) || isBlank(request.routeName())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã tuyến và tên tuyến không được để trống");
        }
        if (request.routeCode().trim().length() > 30 || request.routeName().trim().length() > 150) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã tuyến hoặc tên tuyến vượt quá độ dài cho phép");
        }
        if (!isBlank(request.colorHex()) && !request.colorHex().trim().matches(HEX_COLOR_PATTERN)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã màu tuyến phải có định dạng hex hợp lệ (#RRGGBB)");
        }
    }

    private void validateBusStopRequest(BusStopRequest request) {
        if (request == null || isBlank(request.stopName()) || request.latitude() == null || request.longitude() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên trạm, vĩ độ và kinh độ không được để trống");
        }
        if (!Double.isFinite(request.latitude()) || !Double.isFinite(request.longitude())
                || request.latitude() < -90.0 || request.latitude() > 90.0
                || request.longitude() < -180.0 || request.longitude() > 180.0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tọa độ vĩ độ/kinh độ không hợp lệ");
        }
    }

    private void validateShuttleBusRequest(ShuttleBusRequest request) {
        if (request == null || isBlank(request.busCode()) || isBlank(request.plateNumber())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã xe và biển số xe không được để trống");
        }
        if (request.currentLat() != null
                && (!Double.isFinite(request.currentLat()) || request.currentLat() < -90.0 || request.currentLat() > 90.0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vĩ độ xe buýt phải nằm trong khoảng [-90, 90]");
        }
        if (request.currentLng() != null
                && (!Double.isFinite(request.currentLng()) || request.currentLng() < -180.0 || request.currentLng() > 180.0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kinh độ xe buýt phải nằm trong khoảng [-180, 180]");
        }
        if (request.avgSpeedKmh() != null
                && (!Double.isFinite(request.avgSpeedKmh()) || request.avgSpeedKmh() <= 0.0 || request.avgSpeedKmh() > MAX_BUS_SPEED_KMH)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tốc độ trung bình phải lớn hơn 0 và không vượt quá 120 km/h");
        }
    }

    private void validateScheduleRequest(ScheduleRequest request) {
        if (request == null || request.routeId() == null || request.departureTime() == null || isBlank(request.dayType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tuyến, giờ khởi hành và loại ngày không được để trống");
        }
    }

    private RouteSummaryDto toRouteSummaryDto(Route route) {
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
                .map(this::toScheduleDto)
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
    }

    private BusStopDto toBusStopDto(BusStop stop) {
        return new BusStopDto(stop.getStopId(), stop.getStopName(), stop.getLatitude(), stop.getLongitude());
    }

    private ShuttleBusDto toShuttleBusDto(ShuttleBus bus) {
        return new ShuttleBusDto(
                bus.getBusId(),
                bus.getPlateNumber(),
                bus.getBusCode(),
                bus.getCurrentLat(),
                bus.getCurrentLng(),
                bus.getAvgSpeedKmh(),
                bus.getCrowdingLevel(),
                bus.getLastUpdatedAt()
        );
    }

    private ScheduleDto toScheduleDto(Schedule schedule) {
        return new ScheduleDto(
                schedule.getScheduleId(),
                schedule.getRoute().getRouteId(),
                schedule.getDepartureTime(),
                schedule.getDayType()
        );
    }

    private DriverAccountDto toDriverAccountDto(User user) {
        return new DriverAccountDto(
                user.getUserId(),
                user.getUsername(),
                user.getFullName(),
                user.getRole(),
                user.isActive()
        );
    }

    private String normalizeColorHex(String colorHex) {
        return isBlank(colorHex) ? DEFAULT_ROUTE_COLOR : colorHex.trim();
    }

    private String normalizeOptionalText(String text) {
        return isBlank(text) ? null : text.trim();
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
