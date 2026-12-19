package com.fullstackavengers.shuttletracker.service;

import com.fullstackavengers.shuttletracker.dto.CreateIncidentRequest;
import com.fullstackavengers.shuttletracker.dto.IncidentAlertDto;
import com.fullstackavengers.shuttletracker.dto.RouteStopDto;
import com.fullstackavengers.shuttletracker.dto.RouteSummaryDto;
import com.fullstackavengers.shuttletracker.dto.ScheduleDto;
import com.fullstackavengers.shuttletracker.dto.ShiftResponseDto;
import com.fullstackavengers.shuttletracker.dto.ShuttleBusDto;
import com.fullstackavengers.shuttletracker.dto.ShuttlePositionDto;
import com.fullstackavengers.shuttletracker.dto.StartShiftRequest;
import com.fullstackavengers.shuttletracker.dto.UpdateCrowdingRequest;
import com.fullstackavengers.shuttletracker.model.BusStop;
import com.fullstackavengers.shuttletracker.model.IncidentAlert;
import com.fullstackavengers.shuttletracker.model.IncidentType;
import com.fullstackavengers.shuttletracker.model.Role;
import com.fullstackavengers.shuttletracker.model.Route;
import com.fullstackavengers.shuttletracker.model.RouteStop;
import com.fullstackavengers.shuttletracker.model.Shift;
import com.fullstackavengers.shuttletracker.model.ShiftStatus;
import com.fullstackavengers.shuttletracker.model.ShuttleBus;
import com.fullstackavengers.shuttletracker.model.User;
import com.fullstackavengers.shuttletracker.repository.IncidentAlertRepository;
import com.fullstackavengers.shuttletracker.repository.RouteRepository;
import com.fullstackavengers.shuttletracker.repository.RouteStopRepository;
import com.fullstackavengers.shuttletracker.repository.ScheduleRepository;
import com.fullstackavengers.shuttletracker.repository.ShiftRepository;
import com.fullstackavengers.shuttletracker.repository.ShuttleBusRepository;
import com.fullstackavengers.shuttletracker.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class TrackingAndAlertService {

    public static final String TOPIC_SHUTTLES = "/topic/shuttles";
    public static final String TOPIC_ALERTS = "/topic/alerts";
    private static final int MAX_ALERT_TITLE_LENGTH = 160;

    public record DriverOptionsDto(
            List<RouteSummaryDto> routes,
            List<ShuttleBusDto> buses,
            List<Long> activeBusIds
    ) {
    }

    private final UserRepository userRepository;
    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final ScheduleRepository scheduleRepository;
    private final ShuttleBusRepository shuttleBusRepository;
    private final ShiftRepository shiftRepository;
    private final IncidentAlertRepository incidentAlertRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public TrackingAndAlertService(UserRepository userRepository,
                                   RouteRepository routeRepository,
                                   RouteStopRepository routeStopRepository,
                                   ScheduleRepository scheduleRepository,
                                   ShuttleBusRepository shuttleBusRepository,
                                   ShiftRepository shiftRepository,
                                   IncidentAlertRepository incidentAlertRepository,
                                   SimpMessagingTemplate messagingTemplate) {
        this.userRepository = userRepository;
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.scheduleRepository = scheduleRepository;
        this.shuttleBusRepository = shuttleBusRepository;
        this.shiftRepository = shiftRepository;
        this.incidentAlertRepository = incidentAlertRepository;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional(readOnly = true)
    public Optional<ShiftResponseDto> getCurrentActiveShift(String username) {
        User driver = findUserOrThrow(username);
        return shiftRepository.findFirstByDriverUserIdAndStatus(driver.getUserId(), ShiftStatus.ACTIVE)
                .map(this::toShiftResponseDto);
    }

    @Transactional(readOnly = true)
    public DriverOptionsDto getDriverOptions() {
        List<RouteSummaryDto> routes = routeRepository.findByActiveTrue().stream()
                .sorted(Comparator.comparing(Route::getRouteId))
                .map(this::toRouteSummaryDto)
                .toList();

        List<ShuttleBusDto> buses = shuttleBusRepository.findAll().stream()
                .sorted(Comparator.comparing(ShuttleBus::getBusId))
                .map(this::toShuttleBusDto)
                .toList();

        List<Long> activeBusIds = shiftRepository.findByStatus(ShiftStatus.ACTIVE).stream()
                .filter(s -> s.getBus() != null)
                .map(s -> s.getBus().getBusId())
                .distinct()
                .toList();

        return new DriverOptionsDto(routes, buses, activeBusIds);
    }

    @Transactional(readOnly = true)
    public List<ShuttleBusDto> getAvailableBuses() {
        return shuttleBusRepository.findAll().stream()
                .sorted(Comparator.comparing(ShuttleBus::getBusId))
                .map(this::toShuttleBusDto)
                .toList();
    }

    @Transactional
    public ShiftResponseDto startShift(String username, StartShiftRequest request) {
        if (request == null || request.routeId() == null || request.busId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng chọn tuyến và xe buýt");
        }

        User driver = findUserOrThrow(username);
        if (!driver.isActive() || driver.getRole() != Role.ROLE_DRIVER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản không có quyền tài xế hợp lệ");
        }

        if (shiftRepository.existsByDriverUserIdAndStatus(driver.getUserId(), ShiftStatus.ACTIVE)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tài xế đang có một ca trực ACTIVE khác");
        }

        if (shiftRepository.existsByBusBusIdAndStatus(request.busId(), ShiftStatus.ACTIVE)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Xe buýt này đang được sử dụng trong một ca trực ACTIVE khác");
        }

        Route route = routeRepository.findById(request.routeId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tuyến: " + request.routeId()));
        if (!route.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tuyến này hiện đang ngừng hoạt động");
        }

        ShuttleBus bus = shuttleBusRepository.findById(request.busId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy xe buýt: " + request.busId()));

        List<RouteStop> routeStops = routeStopRepository.findByRouteRouteIdOrderByStopSequenceAsc(route.getRouteId());
        if ((bus.getCurrentLat() == null || bus.getCurrentLng() == null) && !routeStops.isEmpty()) {
            BusStop firstStop = routeStops.get(0).getStop();
            bus.setCurrentLat(firstStop.getLatitude());
            bus.setCurrentLng(firstStop.getLongitude());
        }
        bus.setLastUpdatedAt(LocalDateTime.now());
        shuttleBusRepository.save(bus);

        Shift shift = new Shift(driver, route, bus, LocalDateTime.now(), ShiftStatus.ACTIVE);
        Shift saved = shiftRepository.save(shift);

        publishShuttlePosition(saved);
        return toShiftResponseDto(saved);
    }

    @Transactional
    public ShiftResponseDto updateCrowding(Long shiftId, String username, UpdateCrowdingRequest request) {
        if (request == null || request.crowdingLevel() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mức độ đông khách không được để trống");
        }

        Shift shift = findOwnedActiveShift(shiftId, username);
        ShuttleBus bus = shift.getBus();
        bus.setCrowdingLevel(request.crowdingLevel());
        bus.setLastUpdatedAt(LocalDateTime.now());
        shuttleBusRepository.save(bus);

        publishShuttlePosition(shift);
        return toShiftResponseDto(shift);
    }

    @Transactional
    public ShiftResponseDto endShift(Long shiftId, String username) {
        Shift shift = findOwnedActiveShift(shiftId, username);
        shift.setStatus(ShiftStatus.ENDED);
        shift.setEndTime(LocalDateTime.now());
        Shift saved = shiftRepository.save(shift);

        publishShuttlePosition(saved);
        return toShiftResponseDto(saved);
    }

    @Transactional
    public IncidentAlertDto reportDriverIncident(String username, CreateIncidentRequest request) {
        if (request == null || request.incidentType() == null || request.title() == null || request.title().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Loại sự cố và tiêu đề không được để trống");
        }
        if (request.title().trim().length() > MAX_ALERT_TITLE_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tiêu đề sự cố không được vượt quá " + MAX_ALERT_TITLE_LENGTH + " ký tự");
        }
        if (request.incidentType() == IncidentType.CAMPUS_NOTICE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ quản trị viên mới được phép phát thông báo toàn trường (CAMPUS_NOTICE)");
        }

        User driver = findUserOrThrow(username);
        if (!driver.isActive() || driver.getRole() != Role.ROLE_DRIVER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản không có quyền tài xế hợp lệ");
        }
        Route route = null;
        ShuttleBus bus = null;

        if (request.routeId() != null) {
            route = routeRepository.findById(request.routeId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tuyến: " + request.routeId()));
        }
        if (request.busId() != null) {
            bus = shuttleBusRepository.findById(request.busId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy xe buýt: " + request.busId()));
        }

        if (route == null && bus == null) {
            Optional<Shift> activeShift = shiftRepository.findFirstByDriverUserIdAndStatus(driver.getUserId(), ShiftStatus.ACTIVE);
            if (activeShift.isPresent()) {
                route = activeShift.get().getRoute();
                bus = activeShift.get().getBus();
            }
        }

        IncidentAlert alert = new IncidentAlert(
                driver,
                route,
                bus,
                request.incidentType(),
                request.title().trim(),
                normalizeOptionalText(request.remarks())
        );
        IncidentAlert saved = incidentAlertRepository.save(alert);

        IncidentAlertDto dto = toAlertDto(saved);
        messagingTemplate.convertAndSend(TOPIC_ALERTS, dto);
        return dto;
    }

    @Transactional(readOnly = true)
    public List<IncidentAlertDto> getAllAlerts() {
        return incidentAlertRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toAlertDto)
                .toList();
    }

    @Transactional
    public IncidentAlertDto createAdminAlert(String adminUsername, CreateIncidentRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tiêu đề thông báo không được để trống");
        }
        if (request.title().trim().length() > MAX_ALERT_TITLE_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tiêu đề thông báo không được vượt quá " + MAX_ALERT_TITLE_LENGTH + " ký tự");
        }

        User admin = findUserOrThrow(adminUsername);
        IncidentType type = request.incidentType() != null ? request.incidentType() : IncidentType.CAMPUS_NOTICE;

        Route route = null;
        if (request.routeId() != null) {
            route = routeRepository.findById(request.routeId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tuyến: " + request.routeId()));
        }

        ShuttleBus bus = null;
        if (request.busId() != null) {
            bus = shuttleBusRepository.findById(request.busId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy xe buýt: " + request.busId()));
        }

        IncidentAlert alert = new IncidentAlert(
                admin,
                route,
                bus,
                type,
                request.title().trim(),
                normalizeOptionalText(request.remarks())
        );
        IncidentAlert saved = incidentAlertRepository.save(alert);

        IncidentAlertDto dto = toAlertDto(saved);
        messagingTemplate.convertAndSend(TOPIC_ALERTS, dto);
        return dto;
    }

    @Transactional
    public IncidentAlertDto resolveAlert(Long alertId) {
        IncidentAlert alert = incidentAlertRepository.findById(alertId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cảnh báo: " + alertId));

        alert.setActive(false);
        alert.setResolvedAt(LocalDateTime.now());
        IncidentAlert saved = incidentAlertRepository.save(alert);

        IncidentAlertDto dto = toAlertDto(saved);
        messagingTemplate.convertAndSend(TOPIC_ALERTS, dto);
        return dto;
    }

    private Shift findOwnedActiveShift(Long shiftId, String username) {
        Shift shift = shiftRepository.findById(shiftId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ca trực: " + shiftId));

        if (!shift.getDriver().getUsername().equals(username)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền thao tác trên ca trực của tài xế khác");
        }

        if (shift.getStatus() != ShiftStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ca trực này đã kết thúc");
        }
        return shift;
    }

    private User findUserOrThrow(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản: " + username));
    }

    private void publishShuttlePosition(Shift shift) {
        ShuttleBus bus = shift.getBus();
        Route route = shift.getRoute();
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
        messagingTemplate.convertAndSend(TOPIC_SHUTTLES, payload);
    }

    private ShiftResponseDto toShiftResponseDto(Shift shift) {
        User driver = shift.getDriver();
        Route route = shift.getRoute();
        ShuttleBus bus = shift.getBus();
        return new ShiftResponseDto(
                shift.getShiftId(),
                driver.getUserId(),
                driver.getUsername(),
                driver.getFullName(),
                route.getRouteId(),
                route.getRouteCode(),
                route.getRouteName(),
                bus.getBusId(),
                bus.getBusCode(),
                bus.getPlateNumber(),
                bus.getCrowdingLevel(),
                shift.getStatus(),
                shift.getStartTime(),
                shift.getEndTime()
        );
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

    private String normalizeOptionalText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return text.trim();
    }
}
