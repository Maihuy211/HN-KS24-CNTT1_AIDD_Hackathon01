# Đặc tả Thiết kế Hệ thống ClinicQ (Đề 07)

**Ngày:** 2026-12-23 (theo `CLINICQ_TODAY`)  
**Phạm vi:** Sửa lỗi tìm kiếm, bổ sung lọc chuyên khoa, check-in (kèm quy tắc tự quyết khi trễ quá 15 phút), đổi lịch tính phí & lưu lịch sử MySQL, hoàn tất khám & mã giảm giá, và báo cáo theo bác sĩ trên toàn bộ Backend (Spring Boot 3), MySQL 8 và Frontend (React + Vite).

---

## 1. Bối cảnh & Mục tiêu (Intent & Goals)

Ứng dụng nội bộ **ClinicQ** (`clinicq-booking`) đã có sẵn danh sách bác sĩ (`GET /api/doctors`), xem/tạo lịch khám (`GET/POST /api/appointments`), kiểm tra sức khỏe (`GET /api/health` trả `today = CLINICQ_TODAY`) và giao diện React cơ bản. Bảng `appointments` trong MySQL đã tạo sẵn đầy đủ cột cho vòng đời khám (`reschedule_count`, `reschedule_fee`, `arrival_time`, `service_fee`, `discount_code`, `discount_amount`, `total_amount`, `completed_date`).

**Mục tiêu thiết kế:**
1. Khắc phục lỗi tìm tên bệnh nhân và hoàn thành 3 nhóm nghiệp vụ 4.1, 4.2, 4.3 đồng bộ trên **Backend + MySQL + React**.
2. Thiết kế quy tắc tự quyết rõ ràng, nhất quán và kiểm chứng được cho trường hợp bệnh nhân đến trễ quá 15 phút khi check-in.
3. Bảo toàn 100% chức năng có sẵn, chạy tương thích hoàn toàn với `database/init.sql` gốc và các bộ dữ liệu chấm bài khác có cùng cấu trúc bảng (không viết cứng `id`, ngày, giờ hay số tiền mẫu).

---

## 2. Phạm vi KHÔNG làm (Non-Goals / Out of Scope)

- **Không sửa tệp gốc của đề:** Không chỉnh sửa `clinicq-booking/database/init.sql`, `sample-agent.diff`, hay giá trị `CLINICQ_TODAY` trong `.env`.
- **Không thêm trạng thái hoặc luồng nghiệp vụ ngoài đề:**
  - Không thêm trạng thái mới ngoài `BOOKED`, `CHECKED_IN`, `COMPLETED`, `CANCELLED`.
  - Không tự động chuyển lịch trễ quá 15 phút thành `CANCELLED`, không thêm API huỷ lịch mới ngoài phạm vi đề.
  - Không thêm CRUD bác sĩ, đăng nhập/phân quyền, thanh toán cổng trực tuyến, gửi thông báo, hay xếp hạng bác sĩ trong báo cáo.
- **Không mở rộng quy tắc chuỗi ngoài đặc tả:**
  - Tìm tên bệnh nhân chỉ `trim()` hai đầu và không phân biệt hoa/thường theo dữ liệu không dấu; không triển khai chuẩn hoá bỏ dấu tiếng Việt.
  - Mã giảm giá không tự `trim()` và không chuyển đổi chữ hoa/thường; chỉ nhận chính xác `HEALTH10` (hoặc rỗng/không gửi).
- **Không tạo dữ liệu lịch sử giả:** Không tự chèn bản ghi giả vào bảng lịch sử đổi lịch cho các lịch mẫu `#8`, `#17`, `#21` có sẵn trong `init.sql` (vốn có `reschedule_count > 0` từ dữ liệu khởi tạo); bảng lịch sử lưu các lần đổi lịch thực tế phát sinh qua hệ thống.
- **Không cài thêm thư viện nặng ngoài đề:** Giữ nguyên dependency trong `build.gradle` và `package.json`.

---

## 3. Các phương án kỹ thuật & Lựa chọn (Approaches Considered)

### 3.1. Tạo bảng lịch sử đổi lịch tương thích với `init.sql` gốc
- **Phương án A (Được chọn):** Tạo JPA `@Entity` `RescheduleHistory` ánh xạ bảng `reschedule_histories` với khóa ngoại `@ManyToOne` trỏ tới `appointments(id)`, dựa vào `spring.jpa.hibernate.ddl-auto=update` đã cấu hình sẵn trong `application.properties`. Khi chạy lại `init.sql` (xóa toàn bộ `clinicq_db` rồi nạp lại `doctors` và `appointments`) và khởi động lại Backend bằng `gradlew`, Hibernate tự tạo bảng `reschedule_histories` và ràng buộc khóa ngoại.
- **Phương án B (Loại bỏ):** Sửa `database/init.sql` hoặc tạo script SQL rời chạy tay. Vi phạm tiêu chí "Backend chạy được bằng gradlew với init.sql gốc" và thất bại khi giảng viên thay bộ dữ liệu test khác.

### 3.2. Thiết kế Endpoint & HTTP Method cho hành động nghiệp vụ
- **Phương án A (Được chọn):** Dùng các endpoint hành động theo tài nguyên con bằng `POST` và truy vấn bằng `GET`:
  - `GET /api/appointments`
  - `POST /api/appointments/{id}/check-in`
  - `POST /api/appointments/{id}/reschedule`
  - `GET /api/appointments/{id}/history`
  - `POST /api/appointments/{id}/complete`
  - `GET /api/reports/doctors?from=YYYY-MM-DD&to=YYYY-MM-DD`
  Ưu điểm: tương thích sẵn với `CorsConfig` (`GET, POST, PUT, DELETE, OPTIONS`), tách bạch rõ từng chuyển đổi trạng thái và phản hồi đặc thù (như `fee` + `history` khi đổi lịch).
- **Phương án B (Loại bỏ):** Gộp vào `PATCH /api/appointments/{id}` — không khớp danh sách method trong `CorsConfig`, khó tách validation và response đặc thù cho từng nghiệp vụ.

### 3.3. Cấu trúc mã nguồn Frontend React
- **Phương án A (Được chọn):** Mở rộng `src/api/appointmentsApi.js` và tách component chức năng rõ ràng dưới `src/components/` (`AppointmentFilters.jsx`, `AppointmentTable.jsx`, `RescheduleModal.jsx`, `HistoryPanel.jsx`, `CompleteModal.jsx`, `DoctorReportCard.jsx`), giữ `App.jsx` gọn nhẹ làm nơi quản lý state tổng và thông báo lỗi/thành công.
- **Phương án B (Loại bỏ):** Đặt toàn bộ form/modal/bảng/báo cáo vào một file `App.jsx` duy nhất — dễ phình to, khó bảo trì và kiểm tra từng phần.

---

## 4. Đặc tả Yêu cầu Nghiệp vụ

### 4.1. Mục 4.1 — Sửa lỗi tìm tên, lọc chuyên khoa và Check-in

#### 4.1.1. Tìm tên bệnh nhân và lọc kết hợp (`GET /api/appointments`)
- Tham số query tùy chọn: `status`, `patient`, `specialty`.
- **Tìm tên (`patient`):**
  - Cắt khoảng trắng hai đầu bằng `trim()`.
  - Nếu `patient == null` hoặc sau khi `trim()` thành chuỗi rỗng `""` (kể cả khi người dùng chỉ gõ toàn dấu cách `"   "`): **không lọc** theo tên bệnh nhân.
  - Ngược lại: lọc những lịch có `patientName` chứa từ khóa đã `trim()` theo so sánh không phân biệt chữ hoa/thường (`toLowerCase(Locale.ROOT)`). Ví dụ: `nguyen`, `Nguyen`, `NGUYEN`, `  Nguyen  ` đều trả `#1`, `#8`, `#19` trên dữ liệu mẫu.
- **Lọc chuyên khoa (`specialty`):**
  - Nếu `specialty == null` hoặc `specialty.isEmpty()`: **không lọc** theo chuyên khoa.
  - Chỉ chấp nhận chính xác một trong 3 giá trị `GENERAL`, `PEDIATRICS`, `DERMATOLOGY` (theo `doctor.specialty`).
  - Giá trị khác (VD `CARDIOLOGY`, `general`, chuỗi toàn khoảng trắng `"   "`): trả **HTTP 400** `{"error": "Invalid specialty filter"}`.
- **Kết hợp bộ lọc & Thứ tự:** Áp dụng đồng thời (giao/AND) cả `status`, `specialty` và `patient`. Kết quả luôn sắp xếp tăng dần theo `appointment.id`. Các lời gọi cũ không có `specialty` hoặc không tham số tiếp tục hoạt động nguyên vẹn.

#### 4.1.2. Check-in (`POST /api/appointments/{id}/check-in`)
- Đầu vào JSON: `{"arrivalTime": "HH:mm"}`.
- Quy tắc kiểm tra:
  1. Lịch `{id}` không tồn tại → **404** `{"error": "Appointment not found"}`.
  2. Trạng thái hiện tại khác `BOOKED` (`CHECKED_IN`, `COMPLETED`, `CANCELLED`) → **409** `{"error": "Only BOOKED appointments can be checked in"}`.
  3. Ngày hẹn khác ngày hệ thống (`!appointmentDate.equals(TODAY)`) → **409** `{"error": "Check-in is only allowed on the appointment date"}`.
  4. `arrivalTime` thiếu, rỗng, hoặc không đúng định dạng `HH:mm` (`^\d{2}:\d{2}$`) hoặc không phải giờ hợp lệ (`00:00`–`23:59`, VD `8:00`, `25:00`, `08:60`, `"abc"`) → **400** `{"error": "arrivalTime must be a valid HH:mm time"}`.
  5. Đến sớm (`arrivalTime < startTime`), đúng giờ (`arrivalTime == startTime`), hoặc trễ không quá 15 phút (`!arrivalTime.isAfter(startTime.plusMinutes(15))`): hợp lệ.
  6. Trễ quá 15 phút (`arrivalTime.isAfter(startTime.plusMinutes(15))`): xử lý theo **Quy tắc tự quyết ở Mục 5** (**409**).
- Khi thành công: lưu `arrivalTime`, đổi `status = CHECKED_IN`, lưu MySQL và trả **200 OK** `{"appointment": ...}`.
- **Giao diện React:** Có ô chọn chuyên khoa ở thanh lọc (`Tất cả chuyên khoa`, `GENERAL`, `PEDIATRICS`, `DERMATOLOGY`) và nút `Check-in` kèm ô nhập giờ đến `HH:mm` trên các lịch `BOOKED`.

---

### 4.2. Mục 4.2 — Đổi lịch khám có tính phí và lưu lịch sử

#### 4.2.1. Đổi lịch (`POST /api/appointments/{id}/reschedule`)
- Đầu vào JSON: `{"newDate": "YYYY-MM-DD", "newStartTime": "HH:mm"}`.
- **Giữ nguyên:** `doctor` và `consultationFee` không đổi khi đổi lịch.
- Quy tắc kiểm tra:
  1. Lịch `{id}` không tồn tại → **404** `{"error": "Appointment not found"}`.
  2. Trạng thái hiện tại khác `BOOKED` (`CHECKED_IN`, `COMPLETED`, `CANCELLED`) → **409** `{"error": "Only BOOKED appointments can be rescheduled"}`.
  3. Lịch đã qua (`oldDate.isBefore(TODAY)`) → **409** `{"error": "Past appointments cannot be rescheduled"}`. Lưu ý: lịch đúng ngày `TODAY` (`oldDate.equals(TODAY)`) vẫn được đổi.
  4. Giới hạn số lần đổi: tối đa **2 lần** (`rescheduleCount < 2`). Nếu `rescheduleCount >= 2` → **409** `{"error": "Maximum reschedule limit (2) reached"}`.
  5. `newDate`: bắt buộc đúng `YYYY-MM-DD`, là ngày có thật trên lịch (VD `2026-02-30` → `400`), phải **sau `TODAY`** (`newDate.isAfter(TODAY)`) và **không quá 14 ngày sau `TODAY`** (`!newDate.isAfter(TODAY.plusDays(14))`, tức với `TODAY = 2026-12-23` là từ `2026-12-24` đến hết `2027-01-06`). Sai → **400**.
  6. `newStartTime`: bắt buộc thuộc khung giờ hợp lệ của phòng khám (`:00` hoặc `:30`, từ `08:00`–`11:30` hoặc `13:30`–`16:30`). Sai → **400**.
  7. Ngày và giờ mới giống hệt ngày và giờ hiện tại (`newDate.equals(oldDate) && newStartTime.equals(oldStartTime)`) → **400** `{"error": "New date and time must be different from current appointment"}`.
  8. Trùng khung giờ bác sĩ: kiểm tra bác sĩ của lịch đó vào `(newDate, newStartTime)` có lịch **khác** (`other.id != id`) ở trạng thái giữ slot (`BOOKED`, `CHECKED_IN`, `COMPLETED`) hay không. `CANCELLED` **không** giữ slot. Trùng → **409** `{"error": "Doctor already has an appointment in this slot"}`.
- **Công thức tính phí đổi lịch:**
  - `noticeDays = ChronoUnit.DAYS.between(TODAY, oldDate)` (tính từ ngày hẹn **cũ** trừ `TODAY`).
  - `noticeDays >= 3` → `0%`.
  - `1 <= noticeDays <= 2` → `15%` của `consultationFee`.
  - `noticeDays == 0` → `30%` của `consultationFee`.
  - Làm tròn đến nghìn đồng (`>= 500` làm tròn lên, `< 500` bỏ) bằng phép tính số nguyên:
    $$\text{fee} = \left\lfloor \frac{\text{consultationFee} \times \text{percent} + 50\,000}{100\,000} \right\rfloor \times 1\,000$$
    (VD: `230.000 * 15% = 34.500 -> 35.000`; `215.000 * 15% = 32.250 -> 32.000`).
- **Transaction & Lưu trữ:**
  - Cập nhật bảng `appointments` (`appointmentDate = newDate`, `startTime = newStartTime`, `rescheduleCount += 1`, `rescheduleFee += fee`) và thêm bản ghi vào bảng `reschedule_histories` (`appointment_id`, `old_date`, `old_start_time`, `new_date`, `new_start_time`, `fee`, `rescheduled_date = TODAY`) trong **cùng một `@Transactional`**.
  - Nếu ghi lịch sử hoặc lưu lịch lỗi, toàn bộ thay đổi được rollback.
- **Phản hồi thành công (200 OK):**
  `{"appointment": <updatedAppointment>, "fee": <fee>, "history": [<RescheduleHistory>, ...]}` (danh sách lịch sử sắp xếp theo `id` tăng dần).

#### 4.2.2. Xem lịch sử đổi lịch (`GET /api/appointments/{id}/history`)
- Nếu `{id}` không tồn tại → **404** `{"error": "Appointment not found"}`.
- **Phản hồi thành công (200 OK):**
  `{"appointmentId": id, "history": [<RescheduleHistory>, ...]}` (sắp xếp theo `id` tăng dần; trả `history: []` nếu lịch chưa có bản ghi lịch sử nào trong `reschedule_histories`, kể cả các lịch mẫu `#8`, `#17`, `#21` có `reschedule_count > 0` từ `init.sql` gốc).
- **Giao diện React:** Có nút `Đổi lịch` cho lịch `BOOKED` (chọn `newDate` và `newStartTime`), nút `Lịch sử` cho từng lịch khám để xem danh sách lịch sử đổi lịch từ MySQL; tải lại trang và mở lại vẫn còn đầy đủ dữ liệu.

---

### 4.3. Mục 4.3 — Hoàn tất khám, Mã giảm giá và Báo cáo theo bác sĩ

#### 4.3.1. Hoàn tất khám (`POST /api/appointments/{id}/complete`)
- Đầu vào JSON (tùy chọn): `{"serviceFee": 0, "discountCode": ""}`.
- Quy tắc kiểm tra:
  1. Lịch `{id}` không tồn tại → **404** `{"error": "Appointment not found"}`.
  2. Trạng thái hiện tại khác `CHECKED_IN` (`BOOKED`, `COMPLETED`, `CANCELLED`) → **409** `{"error": "Only CHECKED_IN appointments can be completed"}`.
  3. `serviceFee`: không bắt buộc; nếu thiếu hoặc `null` thì mặc định `0`. Nếu có mặt trong payload, bắt buộc phải là **số nguyên JSON không âm** (`>= 0`, trong phạm vi `int`). Nếu là chuỗi (kể cả `""`, `"100"`, `"abc"`), boolean, object/array, số thập phân có phần lẻ (VD `12.5`), hoặc số âm (`< 0`) → **400** `{"error": "serviceFee must be a non-negative integer"}`.
  4. `discountCode`: không bắt buộc. Nếu không gửi, `null`, hoặc chuỗi rỗng `""` (`isEmpty()`) → không giảm giá (`discountCode = null`, `discountAmount = 0`). Ngược lại, **chỉ chấp nhận chính xác `"HEALTH10"`** (phân biệt hoa/thường, **không `trim()`**). Các giá trị khác như `"health10"`, `" HEALTH10"`, `"HEALTH10 "`, `"   "`, `"VIP50"` → **400** `{"error": "Invalid discountCode"}`.
- **Công thức tính tiền:**
  - Nếu dùng mã `"HEALTH10"`:
    - `discountBase = (long) consultationFee + serviceFee` (không giảm trên `rescheduleFee`).
    - Tính 10% và làm tròn đến nghìn đồng:
      $$\text{roundedDiscount} = \left\lfloor \frac{\text{discountBase} \times 10 + 50\,000}{100\,000} \right\rfloor \times 1\,000$$
    - Áp trần tối đa: `discountAmount = Math.min(roundedDiscount, 50_000)`.
  - Nếu không có mã: `discountAmount = 0`.
  - Tổng thu: `totalAmount = consultationFee + rescheduleFee + serviceFee - discountAmount`.
- **Lưu trữ & Ràng buộc sau hoàn tất:**
  - Lưu `serviceFee`, `discountCode` (`"HEALTH10"` hoặc `null`), `discountAmount`, `totalAmount`, chuyển `status = COMPLETED`, ghi `completedDate = TODAY`.
  - Phản hồi **200 OK**: `{"appointment": <updatedAppointment>}`.
  - Sau khi `COMPLETED`, gọi `check-in`, `reschedule` hoặc `complete` tiếp trên lịch đó đều trả **409**.

#### 4.3.2. Báo cáo theo bác sĩ (`GET /api/reports/doctors?from=YYYY-MM-DD&to=YYYY-MM-DD`)
- Tham số query: `from` (bắt buộc), `to` (bắt buộc).
- Kiểm tra tham số: thiếu `from` hoặc `to`, rỗng, sai định dạng `YYYY-MM-DD`, ngày không tồn tại trên lịch, hoặc `from.isAfter(to)` → **400** `{"error": "..."}`.
- Quy tắc tổng hợp:
  - Lọc các lịch khám có `appointmentDate` nằm trong khoảng `[from, to]` (tính cả ngày `from` và ngày `to`; **không** lọc theo `completedDate`), rồi nhóm theo bác sĩ (`doctor.id`) thành **một dòng tổng hợp cho mỗi bác sĩ** trên toàn khoảng ngày.
  - Liệt kê **đầy đủ tất cả bác sĩ** trong bảng `doctors` theo thứ tự **`id` tăng dần** (không xếp hạng theo doanh thu). Bác sĩ không có lịch nào phù hợp trong khoảng trả các chỉ số bằng `0`.
  - Với mỗi bác sĩ:
    - `completedCount`: số lịch trạng thái `COMPLETED` có `appointmentDate` trong `[from, to]`.
    - `cancelledCount`: số lịch trạng thái `CANCELLED` có `appointmentDate` trong `[from, to]`.
    - `revenue`: tổng `totalAmount` của các lịch `COMPLETED` có `appointmentDate` trong `[from, to]`.
    - Các lịch `BOOKED` và `CHECKED_IN` **không** tính vào bất kỳ chỉ số nào.
- Phản hồi **200 OK**: `{"from": "YYYY-MM-DD", "to": "YYYY-MM-DD", "doctors": [...]}`.
- **Giao diện React:** Có nút `Hoàn tất` cho lịch `CHECKED_IN` (nhập `serviceFee`, `discountCode`) và khu vực `Báo cáo theo bác sĩ` (nhập `from`, `to`, xem bảng thống kê theo `id` bác sĩ tăng dần).

---

## 5. Quy tắc tự quyết — Check-in khi bệnh nhân đến trễ quá 15 phút

- **Câu hỏi nghiệp vụ:** Khi bệnh nhân của lịch `BOOKED` đúng ngày hẹn `TODAY` đến check-in trễ hơn 15 phút so với `startTime` (từ phút thứ 16 trở đi, VD lịch `#12` hẹn `10:30` nhưng đến `10:46` hoặc `10:50`), hệ thống có cho check-in không, lịch chuyển sang trạng thái nào, có tính phí không và lễ tân làm gì tiếp theo?
- **Quyết định chính thức:**
  - **Không cho phép check-in** từ phút thứ 16 trở đi (`arrivalTime.isAfter(startTime.plusMinutes(15))`): API trả **HTTP 409 Conflict** với `{"error": "Patient arrived more than 15 minutes late; check-in is rejected. Please guide the patient to reschedule if eligible."}`.
  - **Trạng thái lịch hẹn:** Giữ nguyên trạng thái **`BOOKED`** (không tự chuyển sang `CHECKED_IN` hay `CANCELLED`, không ghi `arrivalTime`).
  - **Phí thu thêm khi bị từ chối check-in:** **0 VND** (không phát sinh phụ phí check-in trễ).
- **Việc lễ tân làm tiếp theo:** Thông báo từ chối check-in cho bệnh nhân và hướng dẫn **đổi lịch** sang khung giờ khác (`POST /api/appointments/{id}/reschedule` nếu `rescheduleCount < 2` và có slot trống trong 14 ngày tới; khi đổi đúng ngày hẹn `TODAY`, phí đổi lịch 30% của quy tắc 4.2 sẽ áp dụng tự động), hoặc hỗ trợ đặt lịch mới ngoài quy trình nếu đã hết lượt đổi.
- **Lý do lựa chọn:**
  1. Mỗi lượt khám chỉ kéo dài 30 phút; việc giữ trần trễ 15 phút bảo vệ đúng tiến độ cho các bệnh nhân đặt slot kế tiếp.
  2. Giữ trạng thái `BOOKED` và không thu phí phạt phát sinh tránh làm sai lệch số liệu `CANCELLED` trên báo cáo 4.3, đồng thời cho phép sử dụng nguyên vẹn luồng đổi lịch trong ngày (Mục 4.2) đã có sẵn quy tắc tính phí 30%.
- **Ca kiểm thử bắt buộc (trên lịch `#12`: `2026-12-23`, `10:30`, `BOOKED`):**
  - *Biên đạt:* Check-in `#12` với `arrivalTime = "10:45"` (trễ đúng 15 phút) → **200 OK**, `status = CHECKED_IN`, `arrivalTime = "10:45"`.
  - *Biên từ chối (tự quyết):* Check-in `#12` với `arrivalTime = "10:46"` (và ca đề nêu `10:50`) → **409 Conflict**, `{"error": "..."}`, trạng thái trong MySQL vẫn là `BOOKED`, `arrivalTime` vẫn là `null`, `rescheduleFee` vẫn là `0`.

---

## 6. Thiết kế Kỹ thuật Chi tiết

### 6.1. Đặc tả API Contracts

| Endpoint | Method | Đầu vào | Phản hồi thành công | Mã lỗi |
|---|---|---|---|---|
| `/api/appointments` | `GET` | Query: `status`, `patient`, `specialty` (tùy chọn) | `200`: `{"appointments": [...]}` | `400`: `status` hoặc `specialty` sai |
| `/api/appointments/{id}/check-in` | `POST` | JSON: `{"arrivalTime": "HH:mm"}` | `200`: `{"appointment": {...}}` | `400`: sai `arrivalTime`<br>`404`: không thấy `{id}`<br>`409`: sai trạng thái, khác `TODAY`, hoặc trễ > 15 phút |
| `/api/appointments/{id}/reschedule` | `POST` | JSON: `{"newDate": "YYYY-MM-DD", "newStartTime": "HH:mm"}` | `200`: `{"appointment": {...}, "fee": int, "history": [...]}` | `400`: `newDate`/`newStartTime` sai, ngoài `(TODAY, TODAY+14]`, hoặc trùng ngày giờ cũ<br>`404`: không thấy `{id}`<br>`409`: khác `BOOKED`, `oldDate < TODAY`, đã đổi `>= 2` lần, hoặc trùng slot bác sĩ |
| `/api/appointments/{id}/history` | `GET` | Path: `{id}` | `200`: `{"appointmentId": id, "history": [...]}` | `404`: không thấy `{id}` |
| `/api/appointments/{id}/complete` | `POST` | JSON (tùy chọn): `{"serviceFee": int>=0, "discountCode": string}` | `200`: `{"appointment": {...}}` | `400`: `serviceFee` âm/không phải số nguyên hoặc `discountCode` sai<br>`404`: không thấy `{id}`<br>`409`: trạng thái khác `CHECKED_IN` |
| `/api/reports/doctors` | `GET` | Query: `from`, `to` (`YYYY-MM-DD`, bắt buộc) | `200`: `{"from": "...", "to": "...", "doctors": [{"doctorId", "doctorName", "specialty", "completedCount", "cancelledCount", "revenue"}]}` | `400`: thiếu/sai `from`/`to` hoặc `from > to` |

### 6.2. Thiết kế Bảng CSDL Lịch sử Đổi lịch (`reschedule_histories`)

Bảng được Hibernate `ddl-auto=update` tự động tạo mới khi Backend khởi động sau `init.sql` gốc:

```sql
CREATE TABLE reschedule_histories (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  appointment_id BIGINT NOT NULL,
  old_date DATE NOT NULL,
  old_start_time TIME NOT NULL,
  new_date DATE NOT NULL,
  new_start_time TIME NOT NULL,
  fee INT NOT NULL,
  rescheduled_date DATE NOT NULL,
  CONSTRAINT fk_reschedule_histories_appointment
    FOREIGN KEY (appointment_id) REFERENCES appointments(id)
);
```

- **Chi tiết ánh xạ JPA & `open-in-view=false`:**
  - Trong `RescheduleHistory`: trường `appointment` dùng `@ManyToOne(fetch = FetchType.LAZY, optional = false)`, `@JoinColumn(name = "appointment_id", nullable = false, foreignKey = @ForeignKey(name = "fk_reschedule_histories_appointment"))` và đánh dấu **`@JsonIgnore`** để Jackson không chạm proxy lazy ngoài session Hibernate (`open-in-view=false`). Đồng thời khai báo trường đọc `@Column(name = "appointment_id", insertable = false, updatable = false) private Long appointmentId;` và đồng bộ `this.appointmentId = appointment != null ? appointment.getId() : null;` bên trong `setAppointment(...)` (vừa giữ khóa ngoại chuẩn trong MySQL, vừa trả `"appointmentId"` đầy đủ ngay trong cùng `@Transactional` lẫn khi truy vấn lại qua `GET /history` mà tuyệt đối không gặp `LazyInitializationException`).
  - Trường `oldStartTime`, `newStartTime` gắn `@JsonFormat(pattern = "HH:mm")`.

### 6.3. Thay đổi các lớp Backend (`clinicq-booking/backend/src/main/java/com/clinicq`)

| Tầng | Tệp | Thay đổi / Thêm mới |
|---|---|---|
| `model` | `RescheduleHistory.java` (mới) | Entity lưu lịch sử đổi lịch với FK `appointments(id)`, `oldDate`, `oldStartTime`, `newDate`, `newStartTime`, `fee`, `rescheduledDate` |
| `dto` | `CheckInRequest.java` (mới) | `arrivalTime` (`String`) |
| `dto` | `RescheduleRequest.java` (mới) | `newDate` (`String`), `newStartTime` (`String`) |
| `dto` | `CompleteAppointmentRequest.java` (mới) | `serviceFee` (`Object` hoặc custom validator để chặn string/float không hợp lệ trả `400`), `discountCode` (`String`) |
| `dto` | `DoctorReportRow.java` (mới) | `doctorId`, `doctorName`, `specialty`, `completedCount`, `cancelledCount`, `revenue` (`long`) |
| `repository` | `RescheduleHistoryRepository.java` (mới) | `List<RescheduleHistory> findByAppointmentIdOrderByIdAsc(Long appointmentId)` |
| `repository` | `AppointmentRepository.java` (sửa) | Giữ nguyên hàm cũ; thêm `List<Appointment> findByAppointmentDateBetween(LocalDate from, LocalDate to)` |
| `service` | `AppointmentService.java` (sửa) | Sửa `listAppointments(status, patient, specialty)`; thêm `checkIn`, `rescheduleAppointment` (`@Transactional`), `getRescheduleHistory`, `completeAppointment`, `getDoctorReport`; giữ `createAppointment`, `listDoctors`, `getToday` |
| `controller` | `AppointmentController.java` (sửa) | Thêm `@RequestParam specialty`, `POST /{id}/check-in`, `POST /{id}/reschedule`, `GET /{id}/history`, `POST /{id}/complete` |
| `controller` | `ReportController.java` (mới) | `GET /api/reports/doctors` nhận `from`, `to` |
| `exception` | `GlobalExceptionHandler.java` (sửa) | Giữ xử lý `ApiException`, `HttpMessageNotReadableException`; bổ sung xử lý `MissingServletRequestParameterException` và `MethodArgumentTypeMismatchException` trả `400 {"error":"..."}` |

### 6.4. Thành phần React Frontend (`clinicq-booking/frontend/src`)

- **`api/appointmentsApi.js`:** Mở rộng `fetchAppointments({ status, patient, specialty })`; thêm `checkInAppointment(id, arrivalTime)`, `rescheduleAppointment(id, payload)`, `fetchAppointmentHistory(id)`, `completeAppointment(id, payload)`, `fetchDoctorReport({ from, to })`.
- **`components/AppointmentFilters.jsx`:** Thanh lọc gồm `<select>` trạng thái, `<select>` chuyên khoa (`GENERAL`, `PEDIATRICS`, `DERMATOLOGY`), `<input>` tìm tên bệnh nhân.
- **`components/AppointmentTable.jsx`:** Hiển thị danh sách lịch hẹn kèm chuyên khoa, giờ đến, số lần/phí đổi lịch, tổng tiền và cột Thao tác:
  - Dòng `BOOKED`: ô nhập giờ đến (`HH:mm`) + nút `Check-in`, nút `Đổi lịch`.
  - Dòng `CHECKED_IN`: nút `Hoàn tất`.
  - Mọi dòng (hoặc dòng có lịch sử / bất kỳ lịch): nút `Lịch sử` để xem lịch sử đổi lịch từ MySQL.
- **`components/RescheduleModal.jsx`:** Hộp nhập `newDate`, `newStartTime` (theo slot hợp lệ), gửi API đổi lịch, cập nhật bảng và mở xem lịch sử ngay với phí vừa tính.
- **`components/HistoryPanel.jsx`:** Hiển thị bảng lịch sử đổi lịch (`oldDate`, `oldStartTime`, `newDate`, `newStartTime`, `fee`, `rescheduledDate`) cho lịch được chọn; đồng bộ trực tiếp từ API để khi F5 và mở lại vẫn còn nguyên.
- **`components/CompleteModal.jsx`:** Nhập `serviceFee` (mặc định `0`) và `discountCode` (VD `HEALTH10`), gửi API hoàn tất và cập nhật dòng lịch hẹn.
- **`components/DoctorReportCard.jsx`:** Chọn `from`, `to`, bấm `Xem báo cáo`, hiển thị bảng thống kê theo `id` bác sĩ tăng dần (`completedCount`, `cancelledCount`, `revenue`).
- **`App.jsx` & `styles.css`:** Kết nối các component, giữ form đặt lịch hiện có hoạt động đúng, hiển thị `banner` xanh/đỏ rõ ràng cho mọi kết quả thành công và thông báo lỗi từ Backend.

### 6.5. Trường hợp biên & Thứ tự ưu tiên mã HTTP

1. **ID không tồn tại:** Luôn kiểm tra `findById` đầu tiên cho `/check-in`, `/reschedule`, `/history`, `/complete` → **404**.
2. **Sai trạng thái trước dữ liệu payload:** Với `/check-in` (cần `BOOKED` và `appointmentDate == TODAY`), `/reschedule` (cần `BOOKED`, `oldDate >= TODAY`, `rescheduleCount < 2`), `/complete` (cần `CHECKED_IN`), kiểm tra điều kiện tài nguyên (**409**) trước khi kiểm tra giá trị payload (**400**). Lưu ý: JSON lỗi cú pháp (malformed JSON) trả **400** từ `GlobalExceptionHandler`.
3. **`serviceFee` dạng đặc biệt:** `null` / không gửi → `0`; `0` → hợp lệ; `12.5`, `"100"`, `""`, `"abc"`, `true`, `-1` → **400**.
4. **`discountCode` dạng đặc biệt:** Không gửi / `null` / `""` → không giảm; `"HEALTH10"` → giảm 10% làm tròn nghìn, tối đa `50.000`; `"health10"`, `" HEALTH10"`, `"HEALTH10 "`, `"   "`, `"VIP50"` → **400**.
5. **Làm tròn 500đ:** `185.000 * 10% = 18.500 -> 19.000`; `230.000 * 15% = 34.500 -> 35.000`; `32.250 -> 32.000`; `335.000 * 10% = 33.500 -> 34.000`; `600.000 * 10% = 60.000 -> 50.000` (chạm trần sau làm tròn).
6. **Không sửa giá trị `rescheduleCount` hay `consultationFee` khi chỉ check-in bị 409 hoặc đổi lịch lỗi.**
7. **Không đếm `BOOKED` / `CHECKED_IN` trong báo cáo:** Khoảng ngày chỉ có `BOOKED`/`CHECKED_IN` vẫn liệt kê đủ toàn bộ bác sĩ theo `id` tăng dần với các chỉ số `0`.

---

## 7. Ma trận Yêu cầu → Cách kiểm tra

| Mục đề | Yêu cầu cốt lõi | Cách kiểm tra tự động & thực tế |
|---|---|---|
| 4.1 Tìm tên | Không phân biệt hoa/thường, trim 2 đầu, rỗng/spaces không lọc | Unit/Integration test + `curl "GET /api/appointments?patient=%20%20nguyen%20%20"` → `#1, #8, #19`; `?patient=%20%20%20` → đủ 22 lịch |
| 4.1 Lọc chuyên khoa | `GENERAL`/`PEDIATRICS`/`DERMATOLOGY`, kết hợp `status` & `patient`, sai → 400 | Test + `curl` kết hợp `specialty=PEDIATRICS&status=BOOKED&patient=pham` → `#4`; `specialty=CARDIOLOGY` → `400` |
| 4.1 Check-in | `BOOKED` + `TODAY`, `HH:mm`, trễ ≤ 15p OK, sai ngày/trạng thái → 409, không thấy → 404, giờ sai → 400 | `#1` (`07:55`) → `200`; `#2` (`09:15`) → `200`; `#4` (ngày mai) → `409`; `#3` (đã check-in) → `409`; `#999` → `404`; `#20` (`8:00`) → `400` |
| 4.3 Tự quyết trễ > 15p | Từ phút 16 trở đi → `409`, giữ `BOOKED`, phí `0` | `#12` (`10:30`): `10:45` → `200 CHECKED_IN`; trước khi chạy lại hoặc trên lịch khác: `10:46` / `10:50` → `409`, kiểm tra MySQL vẫn `BOOKED`, `arrival_time IS NULL` |
| 4.2 Đổi lịch | `BOOKED`, `oldDate >= TODAY`, `TODAY < newDate <= TODAY+14`, slot hợp lệ, không trùng cũ, tối đa 2 lần, tránh trùng trừ `CANCELLED` | `#4` → `2026-12-28 10:00`: phí `35.000`; `#6` → `2026-12-27 14:00` (trùng `#7 CANCELLED`): `200`; `#5` → `2026-12-24 09:00`: `409`; `#8` (đổi lần 3): `409`; `#21` (đổi lần 2): `200`, đổi tiếp → `409`; `#10` (quá khứ): `409`; `2026-12-23` / `2027-01-07` / `12:00` → `400` |
| 4.2 Lịch sử | Lưu MySQL trong cùng transaction, trả trong response & `GET /{id}/history`, F5 còn | Sau đổi lịch `#4`, truy vấn MySQL bảng `reschedule_histories`, gọi `GET /api/appointments/4/history`, F5 trên React mở lại lịch sử vẫn thấy bản ghi |
| 4.3 Hoàn tất | Chỉ `CHECKED_IN`, `serviceFee >= 0`, `HEALTH10` 10% làm tròn nghìn trần `50.000`, không giảm `rescheduleFee`, sau `COMPLETED` chặn check-in/đổi lịch | `#9` (`150.000`, `HEALTH10`) → giảm `34.000`, tổng `301.000`; `#3` (`400.000`, `HEALTH10`) → giảm `50.000`, tổng `550.000`; lịch có `rescheduleFee` + `HEALTH10`; `serviceFee=-1` / `12.5` / `"abc"` → `400`; `"health10"` / `" HEALTH10"` → `400`; `#1` (`BOOKED`) → `409`; check-in/đổi lịch sau `COMPLETED` → `409` |
| 4.3 Báo cáo | Khoảng `[from, to]` theo `appointmentDate`, đủ bác sĩ theo `id` tăng dần, số `0` khi rỗng, sai tham số → 400 | `from=2026-12-01&to=2026-12-31` → kiểm tra 6 bác sĩ `id 1..6` khớp dữ liệu; `from=2026-12-23&to=2026-12-23` → đủ 6 bác sĩ với số `0`; thiếu `to` hoặc `from > to` → `400` |
| Ghép nối & Gốc | Giữ chức năng cũ, chạy với `init.sql` gốc, `npm run build` sạch, không lỗi console | Nạp `init.sql` gốc, khởi động Backend bằng `.\gradlew.bat bootRun`, chạy `npm run build`, thao tác toàn bộ 4.1–4.3 trên UI và kiểm tra DevTools Console |
