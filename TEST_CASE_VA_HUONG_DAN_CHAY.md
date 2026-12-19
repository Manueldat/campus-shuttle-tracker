# Test Case & Hướng Dẫn Chạy Chương Trình — Campus Shuttle Tracker

> **Hệ thống:** Campus Shuttle Tracker (Basic Responsive Web Application — Đại học Mở TP.HCM)  
> **Công nghệ:** Java 21 (tương thích 17/21), Spring Boot 3.5.16, Maven Wrapper, PostgreSQL, Thymeleaf, Bootstrap 5, Leaflet.js + OpenStreetMap, WebSocket STOMP (SockJS).  
> **Cập nhật gần nhất (Lab 4):** Bổ sung 15 test case Dependability, Boundary, Fault Injection & Security (`DependabilityAndSecurityTest.java`), vá 6 lỗi thực tế và nâng tổng bộ test tự động lên **`39/39 PASS`**.

---

## Phần 1: Hướng Dẫn Cài Đặt & Chạy Chương Trình

### 1.1. Yêu cầu môi trường
- **JDK 21** (hoặc JDK 17). Không cần cài đặt Maven toàn cục vì dự án đã tích hợp sẵn **Maven Wrapper** (`mvnw` / `mvnw.cmd`).
- **PostgreSQL** (chạy cục bộ trên máy hoặc dùng cơ sở dữ liệu đám mây miễn phí **Neon**).
- Trình duyệt hiện đại (Chrome / Edge / Firefox).

### 1.2. Chuẩn bị cơ sở dữ liệu
- **Chạy cục bộ (Local PostgreSQL):** Mở `pgAdmin 4` (hoặc `psql`) và tạo một database trống tên `campus_shuttle`.
- **Chạy trên Neon (Cloud PostgreSQL):** Tạo project miễn phí tại `https://neon.tech` và lấy thông tin kết nối JDBC (`jdbc:postgresql://<host>/<db>?sslmode=require`).
- **Lưu ý:** Không cần chạy tay file SQL. Khi ứng dụng khởi động lần đầu, Hibernate (`spring.jpa.hibernate.ddl-auto=update`) sẽ **tự tạo đủ 9 bảng** và `DataInitializer` sẽ **tự seed dữ liệu mẫu** (3 tài khoản, 6 trạm ĐH Mở TP.HCM, 2 tuyến `ROUTE-A`/`ROUTE-B`, 14 lịch chạy, 2 xe buýt `BUS-01`/`BUS-02`, và 1 ca trực `ACTIVE`).  
  *(File tham khảo cấu trúc SQL có sẵn tại `Database/CreateTable.sql`).*

### 1.3. Chạy ứng dụng trên Windows (PowerShell / Terminal VS Code)
Mở Terminal tại thư mục gốc dự án (`campus-shuttle-tracker`) và chạy:

```powershell
# 1. Trỏ JAVA_HOME về JDK 21 (bắt buộc nếu máy có nhiều phiên bản Java)
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.5.11-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

# 2. Cấu hình biến môi trường kết nối PostgreSQL (Local hoặc Neon)
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/campus_shuttle'
$env:SPRING_DATASOURCE_USERNAME = 'postgres'
$env:SPRING_DATASOURCE_PASSWORD = '<mat-khau-postgres-cua-ban>'

# 3. Khởi chạy server Spring Boot
.\mvnw.cmd spring-boot:run
```

### 1.4. Chạy ứng dụng trên macOS / Linux
```bash
export SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/campus_shuttle"
export SPRING_DATASOURCE_USERNAME="postgres"
export SPRING_DATASOURCE_PASSWORD="<mat-khau-postgres-cua-ban>"
./mvnw spring-boot:run
```

Khi console hiển thị dòng:
> `Tomcat started on port 8080 (http) with context path '/'`  
> `Started ShuttleTrackerApplication in ... seconds`

là hệ thống đã sẵn sàng! *(Nhấn `Ctrl + C` trong Terminal để dừng server).*

### 1.5. Chạy bằng Docker (Chuẩn bị cho Deploy Render)
```bash
docker build -t campus-shuttle-tracker .
docker run -p 8080:8080 \
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://<host>:5432/<db>?sslmode=require" \
  -e SPRING_DATASOURCE_USERNAME="<user>" \
  -e SPRING_DATASOURCE_PASSWORD="<password>" \
  campus-shuttle-tracker
```

### 1.6. Chạy bộ Kiểm thử Tự động (Không cần PostgreSQL)
Bộ kiểm thử tự động sử dụng profile `test` (`src/test/resources/application-test.yml`) với **H2 in-memory database** chế độ PostgreSQL:

```powershell
# Chạy toàn bộ 39 bài test JUnit 5 + Mockito + MockMvc (bao gồm cả 15 test Lab 4)
.\mvnw.cmd clean test

# Chạy riêng bộ 15 test Lab 4 (Boundary, Fault Injection & Security)
.\mvnw.cmd test "-Dtest=DependabilityAndSecurityTest"

# Biên dịch sạch, chạy toàn bộ 39 test và đóng gói file JAR thực thi
.\mvnw.cmd clean package
```

### 1.7. Đường dẫn truy cập & Tài khoản mẫu

| Phân hệ | Đường dẫn (URL) | Tài khoản mẫu | Mật khẩu | Vai trò (`Role`) |
| :--- | :--- | :--- | :--- | :--- |
| **Student Portal** | `http://localhost:8080/` | *(Không cần đăng nhập)* | — | Public |
| **Trang Đăng nhập** | `http://localhost:8080/login` | — | — | Public |
| **Driver Mobile Web** | `http://localhost:8080/driver` | `driver1` / `driver2` | `123456` | `ROLE_DRIVER` |
| **Admin Dashboard** | `http://localhost:8080/admin` | `admin` | `123456` | `ROLE_ADMIN` |
| **Public REST API** | `/api/public/routes`, `/api/public/alerts`, `/api/public/shuttles`, `/api/public/stops/{id}/eta` | *(Public)* | — | Public |

> **Mẹo kiểm thử đồng thời 3 vai trò:** Vì Spring Security lưu phiên đăng nhập theo cookie của `localhost:8080`, hãy mở **Student** ở cửa sổ thường, **Driver** ở cửa sổ Ẩn danh 1, và **Admin** ở trình duyệt khác (hoặc Profile khác) để thao tác song song.  
> **Lưu ý UX ở tab Tài xế (`/admin`):** Khi bấm nút **Sửa** trên `driver1`/`driver2`, dữ liệu sẽ tự đổ vào **form ở cột bên trái** (`#driverForm`, đổi tiêu đề thành *"Cập nhật tài xế driver1"*), không mở popup modal.

### 1.8. Xử lý nhanh các lỗi thường gặp
- **`Port 8080 was already in use`:** Đang có một tiến trình Spring Boot khác chạy cổng `8080`. Tắt cửa sổ Terminal cũ (bấm `Ctrl + C`) hoặc chạy ở cổng khác bằng `$env:PORT = '8081'`.
- **`FATAL: password authentication failed for user "postgres"`:** Kiểm tra lại giá trị `$env:SPRING_DATASOURCE_PASSWORD`.
- **`'C:\Download' is not recognized...` khi chạy `mvnw test`:** Đường dẫn JDK mặc định trên máy chứa dấu ngoặc đơn `(...)`. Gán lại `$env:JAVA_HOME` sang thư mục JDK 21 chuẩn (không chứa dấu ngoặc) trước khi chạy.

---

## Phần 2: Bộ Test Case Tự Động Tổng Hợp (`39/39 PASS`)

Toàn bộ được chạy tự động qua `.\mvnw.cmd clean test` (JUnit 5 + Mockito + Spring MockMvc — `BUILD SUCCESS`):

| Nhóm Test | File mã nguồn | Mã Test | Nội dung kiểm thử chính | Kết quả |
| :--- | :--- | :--- | :--- | :---: |
| **Phase 0 Smoke & Core** | `ShuttleTrackerApplicationTests.java` | `SM-01..07` | Load Spring Context, kiểm tra `DataInitializer` seed đủ dữ liệu & idempotent (gọi lại không trùng), truy vấn 9 JPA Repository + 8 hàm khóa ngoại, xác thực Form Login `BCrypt`, chặn truy cập ẩn danh, chặn chéo vai trò `403`, kiểm tra SockJS `/ws/info` trả `200 OK` | **7/7 PASS** |
| **Student, ETA & Simulator** | `EtaAndSecurityTest.java` | `UT-01..04`, `CT-01..02` | Công thức Haversine (`R = 6371 km`), tính ETA theo `avgSpeedKmh` (tối thiểu 1 phút), cờ trễ `delayWarning=true` hiển thị `X-(X+3) min (Delayed)` khi có `TRAFFIC_JAM`/`DETOUR`, bộ lọc nhiễu GPS loại bước nhảy > 250 m (trừ khởi tạo) & `toggle()`, kiểm tra Public API + ghi log `stop_lookup_logs`, phân quyền `/redirect-by-role` & `403` | **8/8 PASS** |
| **Driver, Admin CRUD & STOMP** | `DriverAndAdminOpsTest.java` | `UT-05..06`, `CT-03` | Vòng đời ca trực (`Start`/`End Shift`), chặn trùng ca trực của cùng tài xế/xe, cập nhật `CrowdingLevel` bắn STOMP `/topic/shuttles`, báo sự cố bắn `/topic/alerts`, Admin CRUD 5 bảng + mã hóa mật khẩu `BCrypt`, Resolve Alert, Toggle Mock GPS Simulator & RBAC | **9/9 PASS** |
| **Lab 4: Dependability & Security** | `DependabilityAndSecurityTest.java` | `DEP-01..05`, `FLT-01..04`, `SEC-01..06` | Boundary testing, Fault injection & recovery, chống IDOR, chống leo thang quyền `CAMPUS_NOTICE`, chống SQLi, không lộ `passwordHash`, chặn mật khẩu yếu < 6 ký tự và chống Stored XSS ở Leaflet tooltip | **15/15 PASS** |

---

## Phần 3: Chi Tiết 15 Test Case Lab 4 (Dependability, Boundary, Fault Injection & Security)

File mã nguồn: `src/test/java/com/fullstackavengers/shuttletracker/DependabilityAndSecurityTest.java`

### 3.1. Bảng kết quả chạy Trước & Sau khi fix

| Mã TC | Loại Test | Mức Rủi ro | Mô tả kịch bản & Kiểm chứng | Lần chạy 1 (Trước fix) | Lần chạy 2 (Sau fix) |
| :--- | :--- | :---: | :--- | :---: | :---: |
| **DEP-01** | Boundary | ALARP | Admin tạo `BusStop` với `lat = 95.5` hoặc `lng = -185.0` → phải trả `400 Bad Request` | PASS | **PASS** |
| **DEP-02** | Boundary | ALARP | Admin tạo `ShuttleBus` với `lat = 999`, `speed = -15` hoặc `250 km/h` → phải trả `400 Bad Request` | FAIL *(trả 201)* | **PASS** |
| **DEP-03** | Boundary / Sec | ALARP | Admin tạo `Route` với `colorHex = "red;background:url(x)"` hoặc `#12345` → phải trả `400 Bad Request` | ERROR 500 *(tràn cột DB)* | **PASS** |
| **DEP-04** | Boundary | ALARP | Tiêu đề Alert > 160 ký tự → trả `400`; `stopId`/`alertId` không tồn tại (`999999`) → trả `404` | ERROR 500 *(tràn cột DB)* | **PASS** |
| **DEP-05** | Boundary | Low | Bộ lọc nhiễu GPS: chấp nhận bước nhảy ~245 m (≤ 250 m), loại ~267 m (> 250 m), cho phép lúc khởi tạo | PASS | **PASS** |
| **FLT-01** | Fault Injection | ALARP | Xóa `Route`/`Bus`/`Driver` đang có lịch sử ca trực → trả `409 Conflict` (không lỗi 500) | PASS | **PASS** |
| **FLT-02** | Fault Injection | ALARP | Xóa `BusStop` đã có bản ghi `stop_lookup_logs` → tự dọn khóa ngoại, trả `204 No Content` | PASS | **PASS** |
| **FLT-03** | Fault Injection | Low | Kết thúc hoặc đổi Crowding trên ca trực đã `ENDED` → trả `409 Conflict` | PASS | **PASS** |
| **FLT-04** | Fault / Security | Intolerable | Tài khoản bị khóa (`active = false`) thử đăng nhập `/login` → bị từ chối | PASS | **PASS** |
| **SEC-01** | Security (IDOR) | Intolerable | `driver2` cố đổi Crowding hoặc End Shift ca trực của `driver1` → trả `403 Forbidden` | PASS | **PASS** |
| **SEC-02** | Security (Priv. Esc.) | Intolerable | `driver1` cố gửi `CAMPUS_NOTICE` qua `/api/driver/incidents` → trả `403 Forbidden` | FAIL *(trả 201)* | **PASS** |
| **SEC-03** | Security (SQLi) | Intolerable | Nhập payload SQL Injection (`admin' OR '1'='1`) vào form `/login` → bị từ chối | PASS | **PASS** |
| **SEC-04** | Security (Data Leak) | Intolerable | Gọi `GET /api/admin/drivers` → JSON tuyệt đối không chứa `passwordHash` / `$2a$` | PASS | **PASS** |
| **SEC-05** | Security (Weak Pass) | ALARP | Admin tạo tài xế với mật khẩu yếu < 6 ký tự (`"123"`) → trả `400 Bad Request` | FAIL *(trả 201)* | **PASS** |
| **SEC-06** | Security (XSS) | Intolerable | `student-tracker.js` bọc `escapeHtml(...)` cho `routeCode`, `routeName`, `stopName` trong Leaflet tooltip | FAIL *(chưa escape)* | **PASS** |

### 3.2. Nhật ký 6 lỗi thực tế đã phát hiện & vá trong Lab 4

| Mã lỗi | File đã sửa | Nguyên nhân gốc | Cách khắc phục |
| :--- | :--- | :--- | :--- |
| **BUG-01** | `RouteManagementService.java` | `ShuttleBus` nhận tọa độ `lat=999` và tốc độ âm/vô lý | Kiểm tra hữu hạn & miền `lat [-90, 90]`, `lng [-180, 180]`, `avgSpeedKmh (0, 120]` → `400` (`DEP-02`) |
| **BUG-02** | `RouteManagementService.java` | `Route.colorHex` nhận chuỗi bất kỳ gây tràn `VARCHAR(20)` (500) & nguy cơ CSS injection | Kiểm tra regex `^#[0-9A-Fa-f]{6}$` và giới hạn độ dài `routeCode`/`routeName` → `400` (`DEP-03`) |
| **BUG-03** | `TrackingAndAlertService.java` | Tiêu đề Alert > 160 ký tự gây `DataIntegrityViolationException` (500) | Giới hạn rõ ≤ 160 ký tự ở cả Driver và Admin alert → `400` (`DEP-04`) |
| **BUG-04** | `TrackingAndAlertService.java` | API Tài xế cho phép gửi `CAMPUS_NOTICE` và chưa kiểm tra lại `driver.isActive()` | Chặn `CAMPUS_NOTICE` với `403 Forbidden` và kiểm tra `driver.isActive()` (`SEC-02`) |
| **BUG-05** | `RouteManagementService.java` | Admin tạo/cập nhật tài xế chấp nhận mật khẩu < 6 ký tự | Bắt buộc mật khẩu tối thiểu 6 ký tự trước khi mã hóa `BCrypt` → `400` (`SEC-05`) |
| **BUG-06** | `student-tracker.js` | `bindTooltip()` chưa escape HTML (nguy cơ Stored XSS) & tooltip nút ghim bị cũ | Bọc `escapeHtml()` trong tooltip tuyến/trạm (`SEC-06`) và đồng bộ `title`/`aria-label` nút `#detailPinBtn` |

---

## Phần 4: Bộ Test Case Hệ Thống (End-to-End Functional & Security Testing)

Tất cả các test case dưới đây đã được kiểm thử trực tiếp trên bản build JAR chạy cùng PostgreSQL 18 và trình duyệt:

| Mã TC | Phân hệ | Mục tiêu / Yêu cầu | Tiền điều kiện | Các bước thực hiện | Kết quả mong đợi | Trạng thái |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-01** | Student Portal | Truy cập công khai, bản đồ OSM & xe chạy realtime (`FR-04`, `FR-05`, `NFR-06`) | Server đang chạy; `BUS-01` có ca `ACTIVE` trên `ROUTE-A`; chưa đăng nhập | 1. Mở `http://localhost:8080/`<br>2. Quan sát thanh navbar và bản đồ trong 8 giây | - Vào thẳng bản đồ không yêu cầu đăng nhập<br>- Hiện badge xanh **`Live Realtime`**<br>- Vẽ đủ 2 tuyến (`ROUTE-A`, `ROUTE-B`), 6 trạm ĐH Mở TP.HCM<br>- Marker **`BUS-01`** tự di chuyển mượt mỗi 4 giây | **PASS** |
| **TC-02** | Student Portal | Lọc tuyến, tìm kiếm trạm, xem Stop Detail & ghi log (`FR-06`, `FR-08`, `FR-18`) | Đang ở trang `/` | 1. Bấm chip lọc `ROUTE-A`, sau đó chọn `Tất cả`<br>2. Nhập `"Nhơn Đức"` vào ô tìm trạm, rồi xóa trắng<br>3. Bấm trạm *Cơ sở 35-37 Hồ Hảo Hớn (Q.1)* | - Lọc tuyến và tìm kiếm hiển thị đúng trạm tương ứng<br>- Panel Chi tiết Trạm hiện `BUS-01`, ETA (`X min`), khoảng cách (km), huy hiệu Crowding và lịch chạy (`T2–T6`, `Cuối tuần`)<br>- Bảng `stop_lookup_logs` ghi thêm 1 dòng | **PASS** |
| **TC-03** | Student Portal | Ghim trạm yêu thích bền vững qua `localStorage` (`FR-08`) | Đang chọn 1 trạm trên `/` | 1. Bấm nút ngôi sao `☆` để ghim trạm<br>2. Nhấn **`F5`** tải lại trang | - Trạm hiện ngôi sao vàng `★`, tooltip đổi thành `"Bỏ ghim yêu thích"`<br>- Sau khi reload, trạm vẫn nằm trong mục **Trạm yêu thích đã ghim** | **PASS** |
| **TC-04** | Student Portal | Cơ chế Offline Fallback & Auto-reconnect (`FR-09`, `NFR-07`) | Đã tải `/` và đã xem ETA của ít nhất 1 trạm | 1. Bật **Offline** trong Chrome DevTools (`F12` → Network → Offline) hoặc dừng server<br>2. Bấm Refresh ETA hoặc `F5`<br>3. Bật Online / chạy lại server | - Thanh vàng **`Chế độ Offline`** lập tức xuất hiện kèm thời điểm đồng bộ gần nhất<br>- Vẫn xem được tuyến, lịch trình và ETA lưu gần nhất (`(Cache)`) từ `localStorage`<br>- Khi có mạng lại, tự động ẩn banner và reconnect STOMP về **`Live Realtime`** | **PASS** |
| **TC-05** | Authentication & Security | Đăng nhập sai mật khẩu, SQLi & chặn truy cập ẩn danh (`FR-01`, `FR-02`, `NFR-08`) | Chưa đăng nhập | 1. Truy cập `/driver` và `/admin`<br>2. Tại `/login`, nhập `admin` / `wrongpass`<br>3. Thử nhập `admin' OR '1'='1` | - `/driver` và `/admin` đều tự động redirect về `/login`<br>- Nhập sai mật khẩu / payload SQLi đều chuyển tới `/login?error` và hiện cảnh báo đỏ | **PASS** |
| **TC-06** | Driver Mobile ↔ Student | Cập nhật mức độ đông đúc 1 chạm đẩy realtime (`FR-10`, `FR-11`, `NFR-05`) | Mở 2 cửa sổ: Student (`/`) và Driver (`/login`) | 1. Đăng nhập `driver1` / `123456` → tự vào `/driver` (chế độ mobile `412px`)<br>2. Bấm nút **`MODERATE`**, sau đó bấm nút đỏ **`FULL`**<br>3. Quan sát cửa sổ Student (`/`) | - Giao diện mobile gọn gàng, 3 nút bấm lớn không tràn ngang<br>- `PATCH /api/driver/shifts/{id}/crowding` trả `200 OK`<br>- Marker `BUS-01` và Stop Detail bên Student đổi ngay sang đỏ **`FULL • Đông khách`** | **PASS** |
| **TC-07** | Driver Mobile ↔ Student | Báo sự cố giao thông & gắn cờ ETA trễ (`FR-07`, `FR-12`) | Đang đăng nhập `driver1` ở `/driver` | 1. Bấm nút đỏ **Báo cáo sự cố (Report Incident)**<br>2. Chọn `TRAFFIC_JAM` (Kẹt xe), nhập tiêu đề & ghi chú → Gửi<br>3. Kiểm tra cửa sổ Student (`/`) | - `POST /api/driver/incidents` trả `201 Created`<br>- Banner cảnh báo đỏ hiện ngay trên cùng màn hình Student<br>- ETA của `BUS-01` tự động đổi sang định dạng **`X-(X+3) min (Delayed)`** | **PASS** |
| **TC-08** | Driver Mobile | Kết thúc ca trực & Bắt đầu ca trực mới (`FR-10`, `FR-13`) | `driver1` đang có ca `ACTIVE` | 1. Bấm **Kết thúc ca trực (End Shift)** → Xác nhận<br>2. Kiểm tra bản đồ Student (`/`)<br>3. Chọn `ROUTE-A` + `BUS-01` → bấm **Bắt đầu ca trực** | - Ca trực chuyển `ENDED`, marker `BUS-01` biến mất khỏi bản đồ live<br>- Form chọn tuyến/xe hiện ra; sau khi Start Shift (`201`), màn hình Active Trip mở lại và xe hiện lại trên bản đồ | **PASS** |
| **TC-09** | Admin Dashboard ↔ Student | Live Operations Map, Phát thông báo toàn trường & Resolve (`FR-16`, `FR-17`) | Đăng nhập `admin` / `123456` → tự vào `/admin` | 1. Quan sát Live Operations Map<br>2. Phát thông báo `CAMPUS_NOTICE`<br>3. Bấm **Resolve** trên các cảnh báo đang Active | - Live Map hiển thị đúng số xe đang chạy (`1 xe live`)<br>- Thông báo mới (`201`) hiện ngay bên Student Portal<br>- Khi bấm **Resolve** (`200`), cảnh báo chuyển `RESOLVED` và biến mất khỏi banner Student | **PASS** |
| **TC-10** | Admin Dashboard | CRUD 4 bảng dữ liệu & kiểm tra biên (`FR-15`) | Đang ở `/admin` | 1. Lần lượt ở từng tab: **Thêm mới** → **Sửa** → **Xóa** bản ghi test<br>2. Thử nhập vĩ độ `95` ở tab *Trạm dừng* | - Toàn bộ thao tác Thêm (`201`), Sửa (`200`), Xóa (`204`) thành công, không lỗi khóa ngoại `500`<br>- Dữ liệu ngoài biên (`lat = 95`) bị chặn với `400 Bad Request` | **PASS** |
| **TC-11** | Admin Dashboard & Security | CRUD Tài khoản Tài xế với mã hóa `BCrypt` & chặn mật khẩu yếu (`FR-03`, `FR-15`) | Đang ở tab **Tài xế (Drivers)** trong `/admin` | 1. Thử tạo tài xế với mật khẩu `"123"`<br>2. Tạo `driver_qa` / `qa123456` → bấm **Sửa** xem form cột trái<br>3. Đăng nhập bằng `driver_qa` / `qa123456`<br>4. Đăng nhập lại Admin và xóa `driver_qa` | - Mật khẩu yếu `< 6` ký tự bị chặn (`400`)<br>- Tài khoản mới đăng nhập thành công sang `/driver` (`BCrypt` đúng chuẩn)<br>- Xóa tài khoản sạch sẽ không lỗi | **PASS** |
| **TC-12** | Admin Dashboard & RBAC | Bật/Tắt Mock GPS Simulator & Phân quyền chéo vai trò (`FR-02`, `FR-20`, `NFR-08`) | Kiểm tra lần lượt với `admin` và `driver1` | 1. Ở `/admin`, bấm công tắc **Mock GPS** sang `TẮT (OFF)` rồi bật lại `BẬT (ON)`<br>2. Khi đang đăng nhập `admin`, truy cập `/driver`<br>3. Khi đang đăng nhập `driver1`, truy cập `/admin` | - Công tắc Simulator trả `{"enabled":false}` / `{"enabled":true}` và cập nhật UI đúng<br>- Cả hai trường hợp truy cập chéo vai trò đều bị chặn với **`HTTP 403 Forbidden`** | **PASS** |

---

## Phần 5: Kịch Bản Demo Trực Tiếp Trên Lớp (~5 Phút — Đủ Yêu Cầu Lab 4)

1. **Cửa sổ 1 — Student Portal (Chrome thường, DevTools Mobile `F12`):**
   - Mở `http://localhost:8080` → chỉ rõ bản đồ OpenStreetMap miễn phí, `Live Realtime`, 2 tuyến, 6 trạm ĐH Mở TP.HCM và `BUS-01` chạy realtime mỗi 4 giây.
   - Bấm 1 trạm trên `ROUTE-A` → xem ETA, Crowding, lịch trình → bấm ngôi sao `☆` ghim trạm yêu thích → `F5` xác nhận vẫn giữ nguyên.
   - Chuyển Network sang **Offline** → bấm Refresh ETA / `F5` để chứng minh **Offline Banner** và cache `localStorage`, sau đó bật lại Online để thấy tự reconnect `Live Realtime`.
2. **Cửa sổ 2 — Driver Mobile (Cửa sổ Ẩn danh, DevTools Mobile):**
   - Đăng nhập `driver1` / `123456` → bấm nút **`FULL`** → quay sang Cửa sổ 1 thấy `BUS-01` đổi màu đỏ `FULL` ngay lập tức.
   - Bấm **Báo cáo sự cố** → chọn `Kẹt xe (TRAFFIC_JAM)` → quay sang Cửa sổ 1 thấy banner đỏ bật lên và ETA đổi thành `(Delayed)`.
   - Thử **End Shift** (xe biến mất khỏi bản đồ) rồi **Start Shift** lại (`ROUTE-A` + `BUS-01`).
3. **Cửa sổ 3 — Admin Dashboard (Trình duyệt khác, chế độ Desktop):**
   - Đăng nhập `admin` / `123456` → xem **Live Operations Map**, bấm **Resolve** sự cố vừa báo, gạt công tắc **Mock GPS Simulator** `OFF`/`ON`.
4. **Điểm nhấn Lab 4 — Security, Boundary & Automated Tests:**
   - Đang đăng nhập Admin, gõ thẳng `http://localhost:8080/driver` → chứng minh chặn **`403 Forbidden`**.
   - Thử nhập `lat = 95` ở tab *Trạm dừng* hoặc tạo tài xế mật khẩu `"123"` → chứng minh kiểm tra biên / mật khẩu yếu chặn ngay **`400`**.
   - Mở Terminal chạy `.\mvnw.cmd test "-Dtest=DependabilityAndSecurityTest"` → chiếu **`15/15 PASS`** (và tổng **`39/39 PASS — BUILD SUCCESS`**).
