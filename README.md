# Campus Shuttle Tracker 🚌

> **Hệ thống theo dõi xe buýt nội khu theo thời gian thực (Real-Time Campus Shuttle Tracker)**  
> **Đề tài môn Công nghệ Phần mềm (Software Engineering)** — Trường Đại học Mở TP.HCM  
> **Nhóm thực hiện:** FullStackAvengers (`Nguyễn Nhật Tân`, `Nguyễn Tiến Đạt`, `Nguyễn Thiện Bình`, `Hoàng Dương Việt Anh`)

---

## 1. Giới thiệu đề tài

**Campus Shuttle Tracker** là ứng dụng web responsive giúp sinh viên, giảng viên và nhân viên Trường Đại học Mở TP.HCM theo dõi vị trí xe buýt đưa đón liên cơ sở theo thời gian thực trên bản đồ **OpenStreetMap (Leaflet.js)** miễn phí, xem thời gian dự kiến xe đến trạm (**ETA** tính theo công thức Haversine), mức độ đông đúc trên xe và các cảnh báo sự cố tức thời qua **WebSocket STOMP (SockJS)**.

**Công nghệ chính:**
- **Backend:** Java 21 (tương thích 17/21), Spring Boot `3.5.16`, Spring Data JPA, Spring Security (BCrypt & RBAC), Spring WebSocket (STOMP + SockJS), Maven Wrapper (`mvnw`).
- **Database:** PostgreSQL 18 (tương thích local PostgreSQL hoặc cloud **Neon**; profile `test` dùng H2 in-memory).
- **Frontend:** Thymeleaf, Bootstrap 5 (Responsive), Leaflet.js + OpenStreetMap, `localStorage` Offline Fallback.
- **Triển khai:** Hỗ trợ đóng gói sẵn qua `Dockerfile`.

---

## 2. Các nghiệp vụ chính

- **Sinh viên / Người dùng công khai (`/` — Không cần đăng nhập):**
  - Xem bản đồ trực tiếp với vị trí xe buýt di chuyển realtime (cập nhật mỗi 4 giây qua STOMP `/topic/shuttles`).
  - Lọc theo tuyến (`ROUTE-A`, `ROUTE-B`), tìm kiếm trạm, xem chi tiết trạm (ETA, khoảng cách, huy hiệu đông đúc `LOW` / `MODERATE` / `FULL`, lịch trình).
  - Nhận cảnh báo sự cố / thông báo toàn trường tức thời (`/topic/alerts`) và tự động gắn cờ trễ `(Delayed)` khi tuyến có kẹt xe hoặc đổi lộ trình.
  - Ghim trạm yêu thích và hỗ trợ **Chế độ Offline Fallback** (đọc tuyến, lịch trình, ETA gần nhất từ `localStorage` khi mất mạng và tự reconnect khi có mạng lại).
- **Tài xế (`/driver` — Giao diện tối ưu cho Mobile):**
  - Bắt đầu / kết thúc ca trực (`Start Shift` / `End Shift`) theo tuyến và xe được chọn (tự động chặn trùng ca).
  - Cập nhật mức độ đông đúc 1 chạm (`LOW`, `MODERATE`, `FULL`) đẩy realtime sang màn hình sinh viên.
  - Báo cáo sự cố giao thông (`TRAFFIC_JAM`, `DETOUR`, `BREAKDOWN`).
- **Quản trị viên (`/admin` — Desktop Dashboard):**
  - Theo dõi **Live Operations Map** và quản lý CRUD 5 danh mục: Tuyến xe, Trạm dừng, Xe buýt, Lịch trình và Tài khoản Tài xế (mã hóa mật khẩu `BCrypt`).
  - Phát thông báo toàn trường (`CAMPUS_NOTICE`), xử lý/đóng sự cố (`Resolve Alert`), và bật/tắt bộ giả lập GPS (**Mock GPS Simulator**).

---

## 3. Hướng dẫn Setup & Chạy chương trình

### 3.1. Yêu cầu môi trường
- **JDK 21** (hoặc JDK 17). Không cần cài Maven vì đã có sẵn **Maven Wrapper** (`mvnw.cmd` / `mvnw`).
- **PostgreSQL** chạy cục bộ (hoặc database miễn phí trên [Neon](https://neon.tech)).

### 3.2. Chuẩn bị Database
1. Mở `pgAdmin 4` (hoặc `psql`) và tạo một database trống tên `campus_shuttle`.
2. **Không cần chạy tay script SQL:** Khi ứng dụng khởi động lần đầu, Hibernate (`ddl-auto=update`) sẽ tự động tạo đủ 9 bảng và `DataInitializer` sẽ tự seed dữ liệu mẫu (3 tài khoản, 6 trạm ĐH Mở TP.HCM, 2 tuyến, 14 lịch trình, 2 xe buýt và 1 ca trực `ACTIVE`).  
   *(File SQL tham khảo nằm tại [`Database/CreateTable.sql`](Database/CreateTable.sql)).*

### 3.3. Chạy ứng dụng trên Windows (PowerShell / VS Code Terminal)
```powershell
# 1. Clone repo và đi vào thư mục dự án
git clone https://github.com/Manueldat/campus-shuttle-tracker.git
cd campus-shuttle-tracker

# 2. Trỏ JAVA_HOME về JDK 21 (nếu máy cài nhiều phiên bản Java)
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.5.11-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

# 3. Khai báo biến môi trường kết nối PostgreSQL
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/campus_shuttle'
$env:SPRING_DATASOURCE_USERNAME = 'postgres'
$env:SPRING_DATASOURCE_PASSWORD = '<mat-khau-postgres-cua-ban>'

# 4. Khởi chạy server
.\mvnw.cmd spring-boot:run
```

### 3.4. Chạy ứng dụng trên macOS / Linux
```bash
export SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/campus_shuttle"
export SPRING_DATASOURCE_USERNAME="postgres"
export SPRING_DATASOURCE_PASSWORD="<mat-khau-postgres-cua-ban>"
./mvnw spring-boot:run
```

### 3.5. Chạy bằng Docker
```bash
docker build -t campus-shuttle-tracker .
docker run -p 8080:8080 \
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://<host>:5432/<db>?sslmode=require" \
  -e SPRING_DATASOURCE_USERNAME="<user>" \
  -e SPRING_DATASOURCE_PASSWORD="<password>" \
  campus-shuttle-tracker
```

Khi console hiện `Tomcat started on port 8080 (http)`, mở trình duyệt tại **`http://localhost:8080/`**.

### 3.6. Chạy bộ kiểm thử tự động (Không cần PostgreSQL)
```powershell
# Chạy toàn bộ 39 bài test tự động (JUnit 5 + Mockito + MockMvc trên H2)
.\mvnw.cmd clean test

# Chạy riêng 15 bài test Dependability, Boundary, Fault Injection & Security (Lab 4)
.\mvnw.cmd test "-Dtest=DependabilityAndSecurityTest"
```

---

## 4. Bảng tài khoản đăng nhập mẫu

| Phân hệ | Đường dẫn (URL) | Username | Password | Vai trò (`Role`) | Ghi chú |
| :--- | :--- | :---: | :---: | :---: | :--- |
| **Student Portal** | `http://localhost:8080/` | *(Không cần)* | — | Public | Truy cập trực tiếp không cần đăng nhập |
| **Trang Đăng nhập** | `http://localhost:8080/login` | — | — | Public | Tự điều hướng theo vai trò sau khi đăng nhập |
| **Driver Mobile Web** | `http://localhost:8080/driver` | `driver1` | `123456` | `ROLE_DRIVER` | Đang có sẵn ca trực `ACTIVE` (`BUS-01` – `ROUTE-A`) |
| **Driver Mobile Web** | `http://localhost:8080/driver` | `driver2` | `123456` | `ROLE_DRIVER` | Tài xế dự phòng để test tạo ca trực mới |
| **Admin Dashboard** | `http://localhost:8080/admin` | `admin` | `123456` | `ROLE_ADMIN` | Toàn quyền CRUD, phát thông báo & bật/tắt Simulator |

> **Mẹo demo song song 3 vai trò:** Mở **Student** ở cửa sổ thường, **Driver** ở cửa sổ Ẩn danh và **Admin** ở trình duyệt/profile khác để quan sát cập nhật realtime cùng lúc.

---

## 5. Danh sách Test Case

Chi tiết kịch bản và hướng dẫn demo xem thêm tại [`TEST_CASE_VA_HUONG_DAN_CHAY.md`](TEST_CASE_VA_HUONG_DAN_CHAY.md).

### 5.1. Bộ Test Tự Động (`39/39 PASS`)

| Nhóm kiểm thử | File Test | Số lượng | Nội dung chính | Kết quả |
| :--- | :--- | :---: | :--- | :---: |
| **Core & Smoke** | `ShuttleTrackerApplicationTests.java` | 7 | Context load, `DataInitializer` idempotent, 9 Repositories, Form Login `BCrypt`, RBAC, `/ws/info` | **7/7 PASS** |
| **ETA & Student** | `EtaAndSecurityTest.java` | 8 | Haversine (`R = 6371 km`), ETA + cờ `delayWarning`, bộ lọc nhiễu GPS 250 m, `stop_lookup_logs`, RBAC | **8/8 PASS** |
| **Driver & Admin Ops** | `DriverAndAdminOpsTest.java` | 9 | Start/End Shift, chống trùng ca, STOMP `/topic/shuttles` & `/topic/alerts`, Admin CRUD 5 bảng, Simulator toggle | **9/9 PASS** |
| **Dependability & Security** | `DependabilityAndSecurityTest.java` | 15 | Boundary (`DEP-01..05`), Fault Injection (`FLT-01..04`), Security chống IDOR, SQLi, XSS, lộ hash & mật khẩu yếu (`SEC-01..06`) | **15/15 PASS** |

### 5.2. Bộ Test Case Hệ Thống (End-to-End)

| Mã TC | Phân hệ | Nội dung kiểm thử | Kết quả mong đợi | Trạng thái |
| :--- | :--- | :--- | :--- | :---: |
| **TC-01** | Student Portal | Truy cập `/` không cần login, bản đồ OSM & marker `BUS-01` chạy realtime | Hiện `Live Realtime`, vẽ 2 tuyến, 6 trạm và `BUS-01` tự di chuyển mỗi 4 giây | **PASS** |
| **TC-02** | Student Portal | Lọc tuyến, tìm kiếm trạm, xem Stop Detail & ghi `stop_lookup_logs` | Hiển thị đúng ETA, khoảng cách, Crowding, lịch trình và ghi log vào DB | **PASS** |
| **TC-03** | Student Portal | Ghim trạm yêu thích và tải lại trang (`F5`) | Trạm vẫn giữ trạng thái ghim `★` bền vững qua `localStorage` | **PASS** |
| **TC-04** | Student Portal | Bật Offline trong DevTools → xem dữ liệu cache → bật lại Online | Hiện thanh vàng `Chế độ Offline`, đọc cache `(Cache)` và tự reconnect STOMP | **PASS** |
| **TC-05** | Auth & Security | Chưa đăng nhập truy cập `/admin`, `/driver`; thử sai mật khẩu & SQLi | Redirect về `/login`; sai mật khẩu hoặc payload SQLi đều bị chặn (`/login?error`) | **PASS** |
| **TC-06** | Driver ↔ Student | `driver1` cập nhật Crowding sang `MODERATE` / `FULL` | `PATCH` trả `200 OK`; marker & Stop Detail bên Student đổi màu realtime | **PASS** |
| **TC-07** | Driver ↔ Student | `driver1` báo sự cố `TRAFFIC_JAM` | Banner đỏ hiện tức thời bên Student và ETA đổi sang `X-(X+3) min (Delayed)` | **PASS** |
| **TC-08** | Driver Mobile | Kết thúc ca trực (`End Shift`) rồi bắt đầu ca trực mới (`Start Shift`) | Xe ẩn khỏi bản đồ khi kết thúc và xuất hiện lại ngay khi mở ca mới | **PASS** |
| **TC-09** | Admin ↔ Student | Xem Live Map, phát thông báo `CAMPUS_NOTICE` và bấm `Resolve` | Thông báo hiện ngay bên Student và biến mất khi Admin bấm `Resolve` | **PASS** |
| **TC-10** | Admin Dashboard | CRUD Tuyến, Trạm, Xe, Lịch trình & nhập biên sai (`lat = 95.5`) | Thêm (`201`), Sửa (`200`), Xóa (`204`) thành công; dữ liệu ngoài biên bị chặn `400` | **PASS** |
| **TC-11** | Admin & Security | CRUD Tài khoản Tài xế (`BCrypt`), chặn mật khẩu yếu `< 6` ký tự | Mật khẩu `"123"` bị chặn `400`; tài khoản mới đăng nhập được; API không lộ `passwordHash` | **PASS** |
| **TC-12** | Admin & RBAC | Bật/Tắt Mock GPS Simulator & kiểm tra truy cập chéo vai trò | Công tắc đổi `enabled` đúng; `admin -> /driver` và `driver1 -> /admin` bị chặn `403 Forbidden` | **PASS** |
