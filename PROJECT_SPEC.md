# PROJECT_SPEC.md — Campus Shuttle Tracker

> Đặc tả kỹ thuật chuẩn cho hệ thống **Campus Shuttle Tracker (Basic Responsive Web Application)**.
> Cả 2 thành viên và các phiên AI Coding Agent phải tuân thủ tuyệt đối hợp đồng DB, REST API và WebSocket STOMP dưới đây.

## 1. Tech Stack & Conventions

- **Java:** JDK 25 (tương thích Java 17/21/25), **Spring Boot 3.5.x** (Maven)
- **Dependencies:**
  - `spring-boot-starter-web`
  - `spring-boot-starter-data-jpa`
  - `spring-boot-starter-security`
  - `spring-boot-starter-websocket`
  - `spring-boot-starter-thymeleaf`
  - `org.postgresql:postgresql`
  - `spring-boot-starter-test` (`spring-security-test`, `com.h2database:h2` cho test)
- **Frontend:** Thymeleaf + Bootstrap 5 (CDN) + Leaflet.js (CDN) + OpenStreetMap tiles + SockJS & Stomp.js (CDN)
- **Base Package:** `com.fullstackavengers.shuttletracker`
- **Database Config:** Sử dụng biến môi trường `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` và `spring.jpa.hibernate.ddl-auto=update`.

## 2. Database Entities & Enums (9 Tables)

### Enums (`com.fullstackavengers.shuttletracker.model`)
- `Role`: `ROLE_DRIVER`, `ROLE_ADMIN`
- `CrowdingLevel`: `LOW`, `MODERATE`, `FULL`
- `IncidentType`: `TRAFFIC_JAM`, `BREAKDOWN`, `DETOUR`, `CAMPUS_NOTICE`
- `ShiftStatus`: `ACTIVE`, `ENDED`

### Tables & Fields
1. `users` (`user_id`, `username`, `password_hash`, `full_name`, `role`, `active`)
2. `routes` (`route_id`, `route_code`, `route_name`, `color_hex`, `polyline_geojson`, `active`)
3. `bus_stops` (`stop_id`, `stop_name`, `latitude`, `longitude`, `created_at`)
4. `route_stops` (`id`, `route_id`, `stop_id`, `stop_sequence`, `avg_travel_mins`)
5. `schedules` (`schedule_id`, `route_id`, `departure_time`, `day_type`)
6. `shuttle_buses` (`bus_id`, `plate_number`, `bus_code`, `current_lat`, `current_lng`, `avg_speed_kmh`, `crowding_level`, `last_updated_at`)
7. `shifts` (`shift_id`, `driver_id`, `route_id`, `bus_id`, `start_time`, `end_time`, `status`)
8. `incident_alerts` (`alert_id`, `reported_by`, `route_id`, `bus_id`, `incident_type`, `title`, `remarks`, `active`, `created_at`, `resolved_at`)
9. `stop_lookup_logs` (`log_id`, `stop_id`, `lookup_timestamp`)

## 3. REST API & WebSocket STOMP Contracts

| Method / Protocol | Endpoint / Topic | Role | Mô tả & Payload |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/public/routes` | Public | Trả về danh sách tuyến active (`RouteSummaryDto`), danh sách trạm theo `stop_sequence`, tọa độ và `schedules`. |
| `GET` | `/api/public/stops/{stopId}/eta` | Public | Trả về list `StopEtaResponseDto` (`busId`, `busCode`, `routeId`, `routeCode`, `routeName`, `etaMinutes`, `etaDisplay`, `crowdingLevel`, `delayWarning`, `distanceKm`) + ghi log `stop_lookup_logs`. |
| `GET` | `/api/public/alerts` | Public | Trả về các `incident_alerts` đang `active = true` (`IncidentAlertDto`). |
| `POST` | `/login` & `/logout` | Public | Form login Spring Security, chuyển hướng sau login qua `/redirect-by-role`. |
| `POST` | `/api/driver/shifts/start` | `ROLE_DRIVER` | Body `StartShiftRequest {routeId, busId}` -> tạo `Shift(ACTIVE)`, bật tracking xe. |
| `PATCH` | `/api/driver/shifts/{id}/crowding` | `ROLE_DRIVER` | Body `UpdateCrowdingRequest {crowdingLevel}` -> cập nhật `ShuttleBus` & publish `/topic/shuttles`. |
| `POST` | `/api/driver/incidents` | `ROLE_DRIVER` | Body `CreateIncidentRequest {routeId, busId, incidentType, title, remarks}` -> lưu DB & publish `/topic/alerts`. |
| `POST` | `/api/driver/shifts/{id}/end` | `ROLE_DRIVER` | Kết thúc `Shift(ENDED)`, xóa xe khỏi bản đồ live. |
| `CRUD` | `/api/admin/{routes\|stops\|buses\|schedules\|drivers}` | `ROLE_ADMIN` | Thêm, sửa, xóa dữ liệu quản trị (mật khẩu driver mã hóa BCrypt). |
| `POST / PATCH` | `/api/admin/alerts` & `/api/admin/alerts/{id}/resolve` | `ROLE_ADMIN` | Phát thông báo toàn trường lên `/topic/alerts` hoặc tắt cảnh báo đã xử lý. |
| `POST` | `/api/admin/simulator/toggle` | `ROLE_ADMIN` | Bật/tắt `MockGpsSimulatorService`, trả về `SimulatorToggleResponse {enabled: boolean}`. |
| `STOMP Topic` | `/topic/shuttles` | Public | Payload `ShuttlePositionDto` (`busId`, `busCode`, `routeId`, `routeCode`, `lat`, `lng`, `crowdingLevel`, `status`) mỗi 4 giây. |
| `STOMP Topic` | `/topic/alerts` | Public | Payload `IncidentAlertDto` (`alertId`, `routeId`, `routeCode`, `busId`, `busCode`, `incidentType`, `title`, `remarks`, `active`, `createdAt`, `resolvedAt`). |

## 4. Phân quyền Sở hữu File (Phase 1)

- **Khóa sau Phase 0 (Không tự ý sửa ở Phase 1):** `pom.xml`, `application.yml`, `ShuttleTrackerApplication.java`, `config/`, `model/`, `repository/`, `dto/`.
- **Người 1 (`feat/student-realtime`):** `simulator/MockGpsSimulatorService.java`, `service/EtaCalculationService.java`, `controller/PublicApiController.java`, `controller/StudentViewController.java`, `templates/login.html`, `templates/student.html`, `static/js/student-tracker.js`, `src/test/.../EtaAndSecurityTest.java`, `Dockerfile`.
- **Người 2 (`feat/driver-admin-ops`):** `service/TrackingAndAlertService.java`, `service/RouteManagementService.java`, `controller/DriverOperationsController.java`, `controller/AdminManagementController.java`, `controller/OpsViewController.java`, `templates/driver.html`, `templates/admin.html`, `static/js/driver-app.js`, `static/js/admin-dashboard.js`, `src/test/.../DriverAndAdminOpsTest.java`.
