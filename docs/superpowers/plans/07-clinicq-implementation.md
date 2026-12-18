# ClinicQ (Đề 07) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Hoàn thiện đầy đủ các yêu cầu Đề 07 (Mục 4.1–4.4, quy tắc tự quyết trễ quá 15 phút, bằng chứng chạy thật và quy trình Git) cho hệ thống ClinicQ trên Backend Spring Boot 3, MySQL 8 và Frontend React + Vite trong khung thời gian 150 phút.

**Architecture:** Backend tuân thủ phân tách tầng `controller → service → repository → model/dto` với `GlobalExceptionHandler` trả lỗi thống nhất `{"error": "..."}`; bảng lịch sử `reschedule_histories` (có khóa ngoại tới `appointments`) được Hibernate `ddl-auto=update` tự đồng bộ khi khởi động sau `init.sql` gốc. Frontend React 18 mở rộng `appointmentsApi.js` và tách component chức năng rõ ràng dưới `src/components/`, giữ nguyên các API/UI sẵn có và không thêm thư viện ngoài.

**Tech Stack:** Java 17, Spring Boot 3.3.5 (Spring Web, Spring Data JPA), MySQL 8, JUnit 5 + Mockito + MockMvc, React 18, Vite 5, Windows PowerShell 5.1 (`.\gradlew.bat`, `curl.exe`, `npm`).

**Spec:** [07-clinicq-design.md](../specs/07-clinicq-design.md)

---

## Global Constraints

- Mọi định danh mới (`file`, `class`, `method`, `variable`, bảng/cột MySQL) viết bằng tiếng Anh có nghĩa; JSON lỗi luôn có dạng `{"error": "..."}` (`400` dữ liệu sai, `404` không tìm thấy, `409` vi phạm trạng thái/nghiệp vụ).
- Ngày hiện tại `TODAY` luôn lấy qua `AppointmentService.getToday()` (từ `CLINICQ_TODAY`), tuyệt đối không dùng `LocalDate.now()` hay hardcode `2026-12-23`, không viết cứng `id`/tên/ngày/giờ/tiền của `init.sql`.
- Mọi phép làm tròn đến nghìn đồng (`>= 500` làm tròn lên, `< 500` bỏ) dùng số nguyên: `((long) amount * percent + 50_000L) / 100_000L * 1000L`.
- Giữ `spring.jpa.open-in-view=false`: mọi `@ManyToOne(fetch = FetchType.LAZY)` phải gắn `@JsonIgnore` (hoặc trả DTO) để tránh `LazyInitializationException`.
- Cấm sửa `sample-agent.diff`, `clinicq-booking/database/init.sql`, hoặc `CLINICQ_TODAY` trong `clinicq-booking/.env`. Không đọc/in mật khẩu `.env`.
- Cấm commit `.env`, `build/`, `.gradle/`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`. Không tự ý `git push`.

## Review Focus

1. `POST /api/appointments/{id}/complete` nhận `serviceFee` dạng số thập phân (`12.5`), chuỗi (`"100"`, `"abc"`, `""`) hoặc boolean (`true`): không để Jackson tự cắt phần thập phân hay ép kiểu chuỗi thành số; phải trả `400` (kiểm ở **Task 6**).
2. `POST /api/appointments/{id}/complete` nhận `discountCode` có dấu cách hoặc sai hoa thường (`" HEALTH10"`, `"HEALTH10 "`, `"   "`, `"health10"`): không tự `trim()`, phải trả `400`, chỉ `""` hoặc `null`/không gửi mới tính giảm `0` (kiểm ở **Task 6**).
3. `POST /api/appointments/{id}/reschedule` kiểm tra trùng slot: không tính chính lịch đang đổi và bỏ qua lịch `CANCELLED`, nhưng phải chặn `BOOKED`, `CHECKED_IN`, `COMPLETED` (kiểm ở **Task 4**).
4. `RescheduleHistory` serialize JSON với `spring.jpa.open-in-view=false`: phải trả đủ `appointmentId` và không lỗi lazy proxy trong cả `POST /reschedule` lẫn `GET /history` khi nối MySQL thật (kiểm ở **Task 5**).
5. `GET /api/reports/doctors`: lọc theo `appointmentDate` (không lọc theo `completedDate`), bỏ qua `BOOKED`/`CHECKED_IN`, vẫn trả đủ mọi bác sĩ theo `id` tăng dần với chỉ số `0` khi không có lịch trong khoảng (kiểm ở **Task 7**).

---

### Task 1: Kiểm tra môi trường và chức năng gốc

**Yêu cầu đề tương ứng:** Mục 1, 2, 3, 4 (không làm hỏng chức năng có sẵn), Phụ lục 1 & 2.

**Files:**
- Read-only check: `clinicq-booking/backend/build.gradle`, `clinicq-booking/backend/src/main/resources/application.properties`, `clinicq-booking/database/init.sql`, `clinicq-booking/frontend/package.json`
- Do NOT edit `.env`, `init.sql`, `sample-agent.diff`; do NOT print `.env` contents.

**Interfaces:**
- Produces (baseline health/API verified):
  - `GET /api/health` → `{"ok":true,"today":"2026-12-23"}`
  - `GET /api/doctors` → `{"doctors":[...]}` (6 bác sĩ mẫu)
  - `GET /api/appointments` → `{"appointments":[...]}` (22 lịch mẫu)
  - `POST /api/appointments` → `201 {"appointment":{...}}`

- [ ] **Step 1: Kiểm tra trạng thái Git, tệp `.env` và công cụ hệ thống (không đọc mật khẩu `.env`)**

Run (từ root repo):
```powershell
git status; git log -n 3 --oneline; java -version; node -v; npm -v; Get-Service MySQL80 | Select-Object Status,Name
```
Expected: `MySQL80` đang `Running`; ghi nhận tệp lạ nếu có (`tarter kit*`) để dọn trước khi commit sạch (hoặc hỏi người dùng); không thấy `.env` trong danh sách tracked.

- [ ] **Step 2: Nạp dữ liệu mẫu `init.sql` vào MySQL và kiểm tra không có tiến trình cũ chiếm cổng `8080`/`5173`**

Run (tìm đường dẫn `mysql.exe` nếu chưa có trong PATH):
```powershell
$mysqlExe = if (Get-Command mysql -ErrorAction SilentlyContinue) { "mysql" } else { "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" }
Get-Content clinicq-booking/database/init.sql | & $mysqlExe -u root -p
```
Expected: Thực thi xong không báo lỗi SQL; DB `clinicq_db` có 6 dòng `doctors` và 22 dòng `appointments`.

- [ ] **Step 3: Chạy `.\gradlew.bat test` và khởi động Backend từ `clinicq-booking/backend/`**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test; Pop-Location
```
Expected: `BUILD SUCCESSFUL`. Sau đó khởi động Backend (`.\gradlew.bat bootRun` ở terminal nền hoặc daemon) và kiểm tra `GET /api/health`.

- [ ] **Step 4: Kiểm tra API gốc bằng `curl.exe` và cài đặt/build Frontend**

Run:
```powershell
curl.exe -s http://localhost:8080/api/health
curl.exe -s http://localhost:8080/api/doctors
curl.exe -s "http://localhost:8080/api/appointments?status=BOOKED"
Push-Location clinicq-booking\frontend; npm install; npm run build; Pop-Location
```
Expected: `health` trả `today: "2026-12-23"`; `doctors` trả 6 bác sĩ; `appointments?status=BOOKED` trả các lịch `BOOKED`; `npm run build` tạo bundle thành công không lỗi.

- [ ] **Step 5: Chốt mốc commit tài liệu chuẩn bị (AGENTS.md, spec, plan) nếu chưa commit**

```powershell
git add AGENTS.md docs/superpowers/specs/07-clinicq-design.md docs/superpowers/plans/07-clinicq-implementation.md
git commit -m "docs: add AGENTS.md, exam 07 spec, and implementation plan"
```

---

### Task 2: Sửa tìm tên và lọc chuyên khoa

**Yêu cầu đề tương ứng:** Mục 4.1 (tìm tên không phân biệt hoa thường, trim khoảng trắng hai đầu, rỗng/spaces không lọc; lọc chuyên khoa `GENERAL`, `PEDIATRICS`, `DERMATOLOGY`, kết hợp `status` + `patient`, chuyên khoa sai → 400).

**Files:**
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/service/AppointmentService.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/controller/AppointmentController.java`
- Create: `clinicq-booking/backend/src/test/java/com/clinicq/service/AppointmentServiceTest.java`
- Create: `clinicq-booking/backend/src/test/java/com/clinicq/controller/ClinicQControllerTest.java`

**Interfaces:**
- Consumes: `AppointmentRepository.findAllByOrderByIdAsc()`, `Specialty` enum (`GENERAL`, `PEDIATRICS`, `DERMATOLOGY`).
- Produces:
  - `AppointmentService.listAppointments(String statusFilter, String patientFilter, String specialtyFilter) -> List<Appointment>`
  - `GET /api/appointments?status={status}&patient={patient}&specialty={specialty}` → `200 {"appointments": [...]}` hoặc `400 {"error": "..."}`

- [ ] **Step 1: Viết unit test và controller test cho tìm tên & lọc chuyên khoa (TDD — phải fail trước khi sửa)**

Trong `AppointmentServiceTest.java` (Mockito, không đụng DB) và `ClinicQControllerTest.java` (`@WebMvcTest` cho `AppointmentController` + `GlobalExceptionHandler`):
- `listAppointments_trimsAndIgnoresCaseForPatientKeyword`: từ khóa `"  nGuYeN  "` khớp `"Nguyen Van An"`, `"Nguyen Thu Ha"`, bỏ qua `"Tran Thi Bich"`.
- `listAppointments_blankPatientKeywordDoesNotFilter`: `patient = "   "` và `patient = ""` trả đủ danh sách.
- `listAppointments_filtersBySpecialtyAndCombinesWithStatusAndPatient`: kết hợp `status = "BOOKED"`, `specialty = "PEDIATRICS"`, `patient = "pham"` chỉ trả lịch khớp cả 3 điều kiện theo `id` tăng dần.
- `listAppointments_invalidSpecialtyThrowsBadRequest`: `specialty = "CARDIOLOGY"`, `"general"`, `"   "` ném `ApiException(HttpStatus.BAD_REQUEST, ...)`.
- `getAppointments_invalidSpecialtyReturns400JsonError`: `MockMvc` kiểm tra HTTP `400` và `$.error` tồn tại.

- [ ] **Step 2: Chạy test để xác nhận fail đúng chỗ (signature 3 tham số chưa tồn tại)**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test --tests "com.clinicq.*" ; Pop-Location
```
Expected: FAIL compile vì `listAppointments(status, patient, specialty)` chưa có.

- [ ] **Step 3: Cập nhật `AppointmentService.listAppointments` và `AppointmentController.listAppointments`**

- Trong `AppointmentService.java`:
  - Đổi chữ ký `public List<Appointment> listAppointments(String statusFilter, String patientFilter, String specialtyFilter)`.
  - Giữ logic parse `statusFilter` (400 nếu sai); thêm parse `specialtyFilter` khi `specialtyFilter != null && !specialtyFilter.isEmpty()` bằng `Specialty.valueOf(specialtyFilter)` (ném `ApiException(HttpStatus.BAD_REQUEST, "Invalid specialty filter")` nếu sai).
  - Chuẩn hóa từ khóa: `String keyword = patientFilter == null ? "" : patientFilter.trim().toLowerCase(Locale.ROOT);` — chỉ lọc khi `!keyword.isEmpty()`, so sánh `a.getPatientName().toLowerCase(Locale.ROOT).contains(keyword)`.
  - Lọc tiếp `specialty` nếu khác `null`.
- Trong `AppointmentController.java`: thêm `@RequestParam(required = false) String specialty` và truyền vào service.

- [ ] **Step 4: Chạy unit/controller tests và kiểm chứng API thật với MySQL**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test; Pop-Location
```
Sau khi khởi động lại Backend (`bootRun`), chạy:
```powershell
curl.exe -s "http://localhost:8080/api/appointments?patient=%20%20nguyen%20%20"
curl.exe -s "http://localhost:8080/api/appointments?patient=%20%20%20"
curl.exe -s "http://localhost:8080/api/appointments?specialty=PEDIATRICS&status=BOOKED&patient=pham"
curl.exe -i -s "http://localhost:8080/api/appointments?specialty=CARDIOLOGY"
```
Expected: Test Gradle PASS; tìm `"  nguyen  "` trả `#1, #8, #19`; `"   "` trả đủ 22 lịch; kết hợp trả `#4`; `CARDIOLOGY` trả `400 {"error":"Invalid specialty filter"}`.

- [ ] **Step 5: Commit Task 2**

```powershell
git add clinicq-booking/backend/src/
git commit -m "fix(appointments): support case-insensitive trimmed patient search and specialty filter"
```

---

### Task 3: Check-in và quy tắc đến trễ

**Yêu cầu đề tương ứng:** Mục 4.1 (Check-in chỉ cho `BOOKED`, đúng `TODAY`, `arrivalTime` dạng `HH:mm`, sớm/đúng giờ/trễ ≤ 15p; sai trạng thái/ngày → 409, không thấy → 404, giờ sai → 400) + Mục 4.3 Quy tắc tự quyết (trễ phút 16+ → 409, giữ `BOOKED`, phí 0).

**Files:**
- Create: `clinicq-booking/backend/src/main/java/com/clinicq/dto/CheckInRequest.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/service/AppointmentService.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/controller/AppointmentController.java`
- Modify: `clinicq-booking/backend/src/test/java/com/clinicq/service/AppointmentServiceTest.java`
- Modify: `clinicq-booking/backend/src/test/java/com/clinicq/controller/ClinicQControllerTest.java`

**Interfaces:**
- Consumes: `AppointmentService.getToday()`, `AppointmentService.parseClockTime(String, String)`
- Produces:
  - `CheckInRequest { String arrivalTime }`
  - `AppointmentService.checkIn(Long appointmentId, CheckInRequest request) -> Appointment`
  - `POST /api/appointments/{id}/check-in` → `200 {"appointment": {...}}` hoặc `400/404/409 {"error": "..."}`

- [ ] **Step 1: Viết tests cho check-in thành công, các mã lỗi 404/409/400 và biên 15 vs 16 phút**

Thêm các test trong `AppointmentServiceTest.java` và `ClinicQControllerTest.java`:
- `checkIn_allowsEarlyOnTimeAndUpTo15MinutesLate`: giờ hẹn `08:00` đến `07:55`, giờ hẹn `09:00` đến `09:15` → đổi thành `CHECKED_IN` và lưu `arrivalTime`.
- `checkIn_rejectsMoreThan15MinutesLateWith409AndKeepsBooked`: giờ hẹn `10:30`, `arrivalTime = "10:46"` và `"10:50"` → ném `ApiException(CONFLICT)`, `status` giữ `BOOKED`, `arrivalTime` vẫn `null`, không gọi `save()`.
- `checkIn_nonExistentThrows404`: ID không tồn tại → `404`.
- `checkIn_nonBookedThrows409`: `CHECKED_IN`, `COMPLETED`, `CANCELLED` → `409`.
- `checkIn_differentDateThrows409`: `appointmentDate != TODAY` (quá khứ hoặc tương lai) → `409`.
- `checkIn_invalidOrMissingArrivalTimeThrows400`: `request == null`, `""`, `"8:00"`, `"25:00"`, `"08:60"` → `400`.
- `postCheckIn_endpointReturns200And409JsonError`: kiểm tra qua `MockMvc`.

- [ ] **Step 2: Chạy test xác nhận fail trước khi code**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test --tests "com.clinicq.*" ; Pop-Location
```
Expected: FAIL compile vì `CheckInRequest` và `checkIn` chưa tồn tại.

- [ ] **Step 3: Cài đặt `CheckInRequest`, `AppointmentService.checkIn` và endpoint `POST /api/appointments/{id}/check-in`**

- Tạo `CheckInRequest.java` với trường `arrivalTime`.
- Trong `AppointmentService.java`, thêm helper `findAppointment(Long id)` (`404` nếu không có) và `checkIn(Long appointmentId, CheckInRequest request)`:
  1. `findAppointment(appointmentId)` → `404`.
  2. `status != BOOKED` → `409`.
  3. `!appointment.getAppointmentDate().equals(getToday())` → `409`.
  4. `LocalTime arrivalTime = parseClockTime(request != null ? request.getArrivalTime() : null, "arrivalTime");` → `400` nếu thiếu/sai.
  5. `if (arrivalTime.isAfter(appointment.getStartTime().plusMinutes(15)))` → `throw new ApiException(HttpStatus.CONFLICT, "Patient arrived more than 15 minutes late; check-in rejected. Please reschedule if eligible.");`.
  6. Cập nhật `arrivalTime`, `status = CHECKED_IN`, `return appointmentRepository.save(appointment);`.
- Trong `AppointmentController.java`: thêm `@PostMapping("/{id}/check-in")` nhận `@PathVariable Long id` và `@RequestBody(required = false) CheckInRequest request`, trả `Map.of("appointment", ...)`.

- [ ] **Step 4: Chạy Gradle tests và kiểm tra thật với Backend + MySQL**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test; Pop-Location
```
Kiểm chứng thật trên Backend đang chạy (nạp lại `init.sql` nếu cần dữ liệu sạch sau test):
```powershell
curl.exe -s -X POST http://localhost:8080/api/appointments/1/check-in -H "Content-Type: application/json" -d '{\"arrivalTime\":\"07:55\"}'
curl.exe -s -X POST http://localhost:8080/api/appointments/2/check-in -H "Content-Type: application/json" -d '{\"arrivalTime\":\"09:15\"}'
curl.exe -i -s -X POST http://localhost:8080/api/appointments/12/check-in -H "Content-Type: application/json" -d '{\"arrivalTime\":\"10:46\"}'
curl.exe -s "http://localhost:8080/api/appointments?patient=Ly%20Thanh%20Tung"
curl.exe -i -s -X POST http://localhost:8080/api/appointments/4/check-in -H "Content-Type: application/json" -d '{\"arrivalTime\":\"09:00\"}'
curl.exe -i -s -X POST http://localhost:8080/api/appointments/20/check-in -H "Content-Type: application/json" -d '{\"arrivalTime\":\"8:00\"}'
curl.exe -i -s -X POST http://localhost:8080/api/appointments/999/check-in -H "Content-Type: application/json" -d '{\"arrivalTime\":\"08:00\"}'
```
Expected: `#1`, `#2` → `200 CHECKED_IN`; `#12` với `10:46` → `409` và truy vấn lại vẫn là `BOOKED` (`arrivalTime: null`); `#4` → `409`; `#20` (`"8:00"`) → `400`; `#999` → `404`.

- [ ] **Step 5: Commit Task 3**

```powershell
git add clinicq-booking/backend/src/
git commit -m "feat(check-in): add check-in endpoint and 15-minute late rejection rule"
```

---

### Task 4: Đổi lịch, phí và kiểm tra trùng

**Yêu cầu đề tương ứng:** Mục 4.2 (điều kiện `BOOKED`, `oldDate >= TODAY`, `TODAY < newDate <= TODAY+14`, slot hợp lệ, không trùng lịch cũ, tối đa 2 lần, tránh trùng bác sĩ với `BOOKED`/`CHECKED_IN`/`COMPLETED`, bỏ qua `CANCELLED` và chính mình, phí `0%/15%/30%` làm tròn nghìn đồng, giữ bác sĩ và `consultationFee`, tăng `rescheduleCount` & cộng dồn `rescheduleFee`).

**Files:**
- Create: `clinicq-booking/backend/src/main/java/com/clinicq/dto/RescheduleRequest.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/service/AppointmentService.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/controller/AppointmentController.java`
- Modify: `clinicq-booking/backend/src/test/java/com/clinicq/service/AppointmentServiceTest.java`
- Modify: `clinicq-booking/backend/src/test/java/com/clinicq/controller/ClinicQControllerTest.java`

**Interfaces:**
- Consumes: `AppointmentRepository.findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(...)`, `parseStrictDate`, `parseSlotTime`, `getToday()`
- Produces:
  - `RescheduleRequest { String newDate; String newStartTime; }`
  - `AppointmentService.roundToNearestThousand(long scaledBy100) -> int` (hoặc helper `calculatePercentageFee(int baseAmount, int percent) -> int`)
  - `AppointmentService.rescheduleAppointment(Long appointmentId, RescheduleRequest request) -> Map<String, Object>` (trả `appointment`, `fee`, và `history` sẽ nối bảng thật ở Task 5)
  - `POST /api/appointments/{id}/reschedule` → `200 {"appointment": {...}, "fee": int, "history": [...]}`

- [ ] **Step 1: Viết tests đầy đủ cho đổi lịch, tính phí làm tròn và xung đột slot**

Trong `AppointmentServiceTest.java` & `ClinicQControllerTest.java`:
- `reschedule_notice3DaysOrMoreIsFree`: `oldDate = 2026-12-26` (3 ngày) → `fee = 0`, `rescheduleCount = 1`, giữ nguyên `doctor` và `consultationFee`.
- `reschedule_notice1Or2DaysCharges15PercentRoundedToThousand`: `230000` báo trước 1 ngày → `34500 -> 35000`; `215000` báo trước 2 ngày → `32250 -> 32000`.
- `reschedule_sameDayCharges30PercentRoundedToThousand`: `oldDate = TODAY`, `185000` → `55500 -> 56000`.
- `reschedule_secondAttemptSucceedsAndThirdThrows409`: `rescheduleCount = 1` thành công thành `2` và cộng dồn `rescheduleFee`; `rescheduleCount = 2` → `409`.
- `reschedule_ignoresCancelledSlotAndSelfSlotButBlocksHeldSlot`: slot có lịch `CANCELLED` hoặc chính lịch đó → thành công (nếu đổi ngày/giờ khác hiện tại); slot có `BOOKED`/`CHECKED_IN`/`COMPLETED` của cùng bác sĩ → `409`.
- `reschedule_rejectsInvalidStatePastDateOrInvalidNewDateTime`: `COMPLETED`/`CHECKED_IN`/`CANCELLED` → `409`; `oldDate < TODAY` → `409`; `newDate <= TODAY` hoặc `> TODAY+14` hoặc `2026-02-30` → `400`; `newStartTime = 12:00` → `400`; trùng ngày giờ cũ → `400`; ID không thấy → `404`.

- [ ] **Step 2: Chạy test xác nhận fail trước khi implement**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test --tests "com.clinicq.*" ; Pop-Location
```
Expected: FAIL compile vì `RescheduleRequest` và `rescheduleAppointment` chưa tồn tại.

- [ ] **Step 3: Cài đặt `RescheduleRequest`, logic đổi lịch & làm tròn VND trong `AppointmentService` và controller**

- Tạo `RescheduleRequest.java` (`newDate`, `newStartTime`).
- Trong `AppointmentService.java`:
  - Khai báo hằng số `MAX_RESCHEDULE_COUNT = 2`, `MAX_DAYS_AHEAD = 14`, `FREE_NOTICE_DAYS = 3`, `SHORT_NOTICE_PERCENT = 15`, `SAME_DAY_PERCENT = 30`.
  - Mở rộng `hasConflict(Long doctorId, Long ignoredAppointmentId, LocalDate date, LocalTime startTime)` lọc theo `SLOT_HOLDING_STATUSES` và `!other.getId().equals(ignoredAppointmentId)` (dùng lại cho cả `createAppointment` với `ignoredAppointmentId = -1L` và `rescheduleAppointment`).
  - Viết helper dùng chung `calculatePercentageRoundedToThousand(long baseAmount, int percent)` dùng công thức `(baseAmount * percent + 50_000L) / 100_000L * 1000L`.
  - Viết `rescheduleAppointment(Long appointmentId, RescheduleRequest request)`:
    1. Kiểm tra tồn tại (`404`), `status == BOOKED` (`409`), `!oldDate.isBefore(today)` (`409`), `rescheduleCount < MAX_RESCHEDULE_COUNT` (`409`).
    2. Parse `newDate` và `newStartTime`; kiểm tra `newDate.isAfter(today)` và `!newDate.isAfter(today.plusDays(MAX_DAYS_AHEAD))` (`400`), kiểm tra khác `(oldDate, oldStartTime)` (`400`).
    3. Kiểm tra `hasConflict(doctorId, appointment.getId(), newDate, newStartTime)` (`409`).
    4. Tính `noticeDays = ChronoUnit.DAYS.between(today, oldDate)`, chọn `percent` (`0`, `15`, `30`), tính `fee`, cập nhật `appointmentDate`, `startTime`, `rescheduleCount + 1`, `rescheduleFee + fee`, lưu `appointment`. Trả `Map.of("appointment", saved, "fee", fee, "history", List.of())` (Task 5 sẽ gắn `@Transactional` + `RescheduleHistory`).
- Thêm `@PostMapping("/{id}/reschedule")` vào `AppointmentController.java`.

- [ ] **Step 4: Chạy Gradle tests và kiểm tra thật với Backend + MySQL**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test; Pop-Location
```
Khởi động lại Backend và thử các ca API:
- `#4` (`2026-12-24`, phí `230.000`) → `2026-12-28 10:00`: trả `fee: 35000`.
- `#6` (BS 5) → `2026-12-27 14:00` (trùng `#7 CANCELLED`): trả `200`, `fee: 15% * 250000 = 38000` (2 ngày: `37500 -> 38000`).
- `#5` (BS 4) → `2026-12-24 09:00` (trùng lịch BS 4 nếu còn giữ slot đó, hoặc trùng `#4` nếu chạy trước `#4`): trả `409`.
- `#8` (đã đổi 2 lần) → `409`.
- `#21` (đã đổi 1 lần, hẹn `12-30`) → `2026-12-31 14:00`: trả `200`, `fee: 0`, `rescheduleCount: 2`; gọi đổi tiếp → `409`.
- `#10` (`2026-12-20`) → `409`; `newDate = "2026-12-23"` / `"2027-01-07"` / `newStartTime = "12:00"` → `400`.

- [ ] **Step 5: Commit Task 4**

```powershell
git add clinicq-booking/backend/src/
git commit -m "feat(reschedule): implement appointment rescheduling, fee rounding, and slot conflict checks"
```

---

### Task 5: Lưu và xem lịch sử đổi lịch

**Yêu cầu đề tương ứng:** Mục 4.2 (lưu mỗi lần đổi vào MySQL gồm ngày giờ cũ, ngày giờ mới, phí, ngày thực hiện trong cùng transaction với cập nhật lịch; phản hồi gồm `appointment`, `fee`, `history`; API xem lịch sử tương thích `init.sql` gốc).

**Files:**
- Create: `clinicq-booking/backend/src/main/java/com/clinicq/model/RescheduleHistory.java`
- Create: `clinicq-booking/backend/src/main/java/com/clinicq/repository/RescheduleHistoryRepository.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/service/AppointmentService.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/controller/AppointmentController.java`
- Modify: `clinicq-booking/backend/src/test/java/com/clinicq/service/AppointmentServiceTest.java`
- Modify: `clinicq-booking/backend/src/test/java/com/clinicq/controller/ClinicQControllerTest.java`

**Interfaces:**
- Produces:
  - Entity `RescheduleHistory` (`@Table(name = "reschedule_histories")`, FK `fk_reschedule_histories_appointment` tới `appointments(id)`, `@JsonIgnore` trên `@ManyToOne(fetch = LAZY)` + `appointmentId` đọc qua `@Column(name = "appointment_id", insertable = false, updatable = false)`, `oldDate`, `oldStartTime`, `newDate`, `newStartTime`, `fee`, `rescheduledDate`).
  - `RescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(Long appointmentId) -> List<RescheduleHistory>`
  - `AppointmentService.getRescheduleHistory(Long appointmentId) -> List<RescheduleHistory>`
  - `GET /api/appointments/{id}/history` → `200 {"appointmentId": id, "history": [...]}` hoặc `404 {"error": "..."}`

- [ ] **Step 1: Viết tests cho lưu lịch sử trong `rescheduleAppointment` và API `GET /api/appointments/{id}/history`**

Trong `AppointmentServiceTest.java` và `ClinicQControllerTest.java`:
- `reschedule_savesHistoryRecordAndReturnsSortedHistory`: kiểm tra `RescheduleHistory` được lưu với đúng `oldDate`, `oldStartTime`, `newDate`, `newStartTime`, `fee`, `rescheduledDate = TODAY` và nằm trong kết quả trả về.
- `getRescheduleHistory_returnsHistoryForExistingAppointmentAnd404ForMissing`: ID tồn tại → trả danh sách; ID không tồn tại → `404`.
- `getHistoryEndpoint_serializesWithoutLazyProxyAndReturns404`: kiểm tra `MockMvc` JSON có `appointmentId`, `oldDate`, `oldStartTime`, `newDate`, `newStartTime`, `fee`, `rescheduledDate`.

- [ ] **Step 2: Chạy test xác nhận fail trước khi implement**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test --tests "com.clinicq.*" ; Pop-Location
```
Expected: FAIL compile vì `RescheduleHistory` và `RescheduleHistoryRepository` chưa tồn tại.

- [ ] **Step 3: Tạo `RescheduleHistory`, `RescheduleHistoryRepository` và gắn `@Transactional` vào `rescheduleAppointment` + `GET /{id}/history`**

- Trong `RescheduleHistory.java`:
  - `@ManyToOne(fetch = FetchType.LAZY, optional = false)`, `@JoinColumn(name = "appointment_id", nullable = false, foreignKey = @ForeignKey(name = "fk_reschedule_histories_appointment"))`, `@JsonIgnore private Appointment appointment;`
  - `@Column(name = "appointment_id", insertable = false, updatable = false) private Long appointmentId;` — bên trong `setAppointment(Appointment appointment)` gán luôn `this.appointmentId = appointment != null ? appointment.getId() : null;` để JSON trả về có sẵn `"appointmentId"` ngay trong cùng `@Transactional` lẫn khi truy vấn lại bằng `GET /history` mà không kích hoạt lazy proxy khi `open-in-view=false`.
  - Các trường `oldDate`, `oldStartTime` (`@JsonFormat(pattern = "HH:mm")`), `newDate`, `newStartTime` (`@JsonFormat(pattern = "HH:mm")`), `fee`, `rescheduledDate`.
- Trong `AppointmentService.java`:
  - Tiêm `RescheduleHistoryRepository`.
  - Gắn `@Transactional` lên `rescheduleAppointment`: lưu `Appointment`, tạo và lưu `RescheduleHistory`, truy vấn `findByAppointmentIdOrderByIdAsc(appointmentId)` và trả `Map.of("appointment", saved, "fee", fee, "history", history)`.
  - Thêm `getRescheduleHistory(Long appointmentId)`: gọi `findAppointment(appointmentId)` (`404` nếu không có), trả `rescheduleHistoryRepository.findByAppointmentIdOrderByIdAsc(appointmentId)`.
- Trong `AppointmentController.java`: thêm `@GetMapping("/{id}/history")` trả `Map.of("appointmentId", id, "history", appointmentService.getRescheduleHistory(id))`.

- [ ] **Step 4: Chạy Gradle tests, kiểm chứng bảng & khóa ngoại trong MySQL sau khi nạp `init.sql` gốc**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test; Pop-Location
```
Dừng Backend, nạp lại `init.sql` gốc, bật lại Backend (`bootRun`) và kiểm tra:
1. Hibernate tự tạo bảng `reschedule_histories` và khóa ngoại tới `appointments(id)` (`SHOW CREATE TABLE reschedule_histories` trong `mysql.exe`).
2. Gọi `POST /api/appointments/4/reschedule` với `{"newDate":"2026-12-28","newStartTime":"10:00"}` → thấy `history` có 1 dòng.
3. Gọi `GET /api/appointments/4/history` → trả đúng bản ghi vừa lưu; kiểm tra `SELECT * FROM reschedule_histories;` trong MySQL thấy dữ liệu thật.
4. Gọi `GET /api/appointments/8/history` và `GET /api/appointments/999/history` → `#8` trả `200` với `history: []`, `#999` trả `404`.

- [ ] **Step 5: Commit Task 5**

```powershell
git add clinicq-booking/backend/src/
git commit -m "feat(reschedule-history): persist reschedule history in MySQL with transaction and expose history API"
```

---

### Task 6: Hoàn tất khám và giảm giá

**Yêu cầu đề tương ứng:** Mục 4.3 (chỉ `CHECKED_IN`, `serviceFee >= 0` số nguyên không bắt buộc mặc định `0`, `discountCode` rỗng/không gửi hoặc chính xác `HEALTH10` không trim/không đổi hoa thường, giảm 10% trên `consultationFee + serviceFee` làm tròn nghìn rồi trần `50.000`, không giảm trên `rescheduleFee`, `totalAmount`, lưu `completedDate = TODAY` + `COMPLETED`, sau `COMPLETED` không cho check-in hoặc đổi lịch).

**Files:**
- Create: `clinicq-booking/backend/src/main/java/com/clinicq/dto/CompleteAppointmentRequest.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/service/AppointmentService.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/controller/AppointmentController.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/exception/GlobalExceptionHandler.java`
- Modify: `clinicq-booking/backend/src/test/java/com/clinicq/service/AppointmentServiceTest.java`
- Modify: `clinicq-booking/backend/src/test/java/com/clinicq/controller/ClinicQControllerTest.java`

**Interfaces:**
- Consumes: `calculatePercentageRoundedToThousand`, `getToday()`, `findAppointment`
- Produces:
  - `CompleteAppointmentRequest { Object serviceFee; String discountCode; }` (dùng `Object` hoặc `JsonNode` cho `serviceFee` để phân biệt chính xác số nguyên với chuỗi/thập phân/boolean)
  - `AppointmentService.completeAppointment(Long appointmentId, CompleteAppointmentRequest request) -> Appointment`
  - `POST /api/appointments/{id}/complete` → `200 {"appointment": {...}}` hoặc `400/404/409 {"error": "..."}`

- [ ] **Step 1: Viết tests cho hoàn tất khám, làm tròn/trần mã giảm giá, và chặn các kiểu dữ liệu `serviceFee`/`discountCode` sai**

Trong `AppointmentServiceTest.java` và `ClinicQControllerTest.java`:
- `complete_withoutDiscountIncludesRescheduleFeeAndServiceFee`: `consultationFee=200000`, `rescheduleFee=48000`, `serviceFee=50000`, không mã → `discountAmount=0`, `totalAmount=298000`, `status=COMPLETED`, `completedDate=TODAY`.
- `complete_health10RoundsToThousandUnderCapAndExcludesRescheduleFee`: `185000 + 150000` với `HEALTH10` → `33500 -> 34000`, `totalAmount=301000`; ca có `rescheduleFee=48000` không được giảm trên `48000`.
- `complete_health10CapsDiscountAt50000`: `200000 + 400000` với `HEALTH10` → `discountAmount=50000`, `totalAmount=550000`.
- `complete_defaultsMissingServiceFeeAndEmptyDiscountCode`: `{}` hoặc `discountCode = ""` → `serviceFee=0`, `discountCode=null`, `discountAmount=0`.
- `complete_rejectsInvalidServiceFeeTypesAndNegativeValues` (**Review Focus #1**): `-1`, `12.5`, `"100"`, `""`, `"abc"`, `true` → `400`.
- `complete_rejectsWhitespaceOrWrongCaseDiscountCode` (**Review Focus #2**): `"health10"`, `" HEALTH10"`, `"HEALTH10 "`, `"   "`, `"VIP50"` → `400`.
- `complete_rejectsNonCheckedInAndBlocksSubsequentActions`: `BOOKED`/`COMPLETED`/`CANCELLED` → `409`; `404` nếu không tồn tại; gọi `checkIn` hoặc `rescheduleAppointment` trên lịch vừa `COMPLETED` → `409`.

- [ ] **Step 2: Chạy test xác nhận fail trước khi implement**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test --tests "com.clinicq.*" ; Pop-Location
```
Expected: FAIL compile vì `CompleteAppointmentRequest` và `completeAppointment` chưa tồn tại.

- [ ] **Step 3: Cài đặt `CompleteAppointmentRequest`, `completeAppointment` và hoàn thiện `GlobalExceptionHandler`**

- Trong `CompleteAppointmentRequest.java`: `private Object serviceFee; private String discountCode;` (hoặc dùng `JsonNode` / `Object` kèm helper `parseNonNegativeInt(Object raw, String fieldName)` chỉ chấp nhận `Integer`/`Long`/`BigInteger` trong `[0, Integer.MAX_VALUE]`, từ chối `Double`/`Float`/`BigDecimal` có phần lẻ, `String`, `Boolean`).
- Trong `AppointmentService.java`:
  - Hằng số `DISCOUNT_CODE = "HEALTH10"`, `DISCOUNT_PERCENT = 10`, `MAX_DISCOUNT_AMOUNT = 50_000`.
  - `completeAppointment(Long appointmentId, CompleteAppointmentRequest request)`:
    1. `findAppointment(appointmentId)` → `404`.
    2. `status != CHECKED_IN` → `409`.
    3. `int serviceFee = parseNonNegativeInt(request != null ? request.getServiceFee() : null, "serviceFee");` → `400`.
    4. Validate `discountCode`: nếu `null` hoặc `isEmpty()` → `appliedCode = null`; nếu bằng `"HEALTH10"` → `appliedCode = "HEALTH10"`; ngược lại → `400`.
    5. Tính `discountAmount` (`appliedCode != null ? Math.min(calculatePercentageRoundedToThousand((long) consultationFee + serviceFee, DISCOUNT_PERCENT), MAX_DISCOUNT_AMOUNT) : 0`) và `totalAmount = consultationFee + rescheduleFee + serviceFee - discountAmount`.
    6. Cập nhật `serviceFee`, `discountCode = appliedCode`, `discountAmount`, `totalAmount`, `status = COMPLETED`, `completedDate = getToday()`, lưu và trả về.
- Trong `AppointmentController.java`: thêm `@PostMapping("/{id}/complete")` với `@RequestBody(required = false) CompleteAppointmentRequest request`.
- Trong `GlobalExceptionHandler.java`: bổ sung handler cho `MissingServletRequestParameterException` và `MethodArgumentTypeMismatchException` để mọi lỗi tham số HTTP luôn trả `400 {"error":"..."}`.

- [ ] **Step 4: Chạy Gradle tests và kiểm tra thật với Backend + MySQL**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test; Pop-Location
```
Khởi động Backend và kiểm chứng trên dữ liệu thật:
- `#9` (`185.000`, `CHECKED_IN`) hoàn tất với `serviceFee: 150000`, `discountCode: "HEALTH10"` → `discountAmount: 34000`, `totalAmount: 301000`, `status: COMPLETED`, `completedDate: "2026-12-23"`.
- `#3` (`200.000`, `CHECKED_IN`) hoàn tất với `serviceFee: 400000`, `discountCode: "HEALTH10"` → `discountAmount: 50000`, `totalAmount: 550000`.
- Gọi lại `check-in` hoặc `reschedule` trên `#9` / `#3` → `409`.
- Gửi `serviceFee: -1`, `serviceFee: 12.5`, `serviceFee: "abc"`, `discountCode: "health10"`, `discountCode: " HEALTH10"` trên một lịch `CHECKED_IN` → `400`; trên `#1` (`BOOKED`) → `409`.

- [ ] **Step 5: Commit Task 6**

```powershell
git add clinicq-booking/backend/src/
git commit -m "feat(complete): implement appointment completion, HEALTH10 discount cap, and strict fee validation"
```

---

### Task 7: Báo cáo bác sĩ

**Yêu cầu đề tương ứng:** Mục 4.3 (báo cáo theo khoảng `from`..`to` gồm hai đầu; thiếu ngày/ngày sai/`from > to` → 400; lọc theo `appointmentDate`; hiện đủ mọi bác sĩ theo `id` tăng dần; không có lịch → số `0`; không xếp hạng; đếm `COMPLETED`, `CANCELLED`; `revenue` = tổng `totalAmount` của `COMPLETED`; bỏ qua `BOOKED` và `CHECKED_IN`).

**Files:**
- Create: `clinicq-booking/backend/src/main/java/com/clinicq/dto/DoctorReportRow.java`
- Create: `clinicq-booking/backend/src/main/java/com/clinicq/controller/ReportController.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/repository/AppointmentRepository.java`
- Modify: `clinicq-booking/backend/src/main/java/com/clinicq/service/AppointmentService.java`
- Modify: `clinicq-booking/backend/src/test/java/com/clinicq/service/AppointmentServiceTest.java`
- Modify: `clinicq-booking/backend/src/test/java/com/clinicq/controller/ClinicQControllerTest.java`

**Interfaces:**
- Consumes: `DoctorRepository.findAllByOrderByIdAsc()`, `AppointmentRepository.findByAppointmentDateBetween(LocalDate, LocalDate)`, `parseStrictDate`
- Produces:
  - `DoctorReportRow { Long doctorId; String doctorName; Specialty specialty; int completedCount; int cancelledCount; long revenue; }`
  - `AppointmentService.getDoctorReport(String rawFrom, String rawTo) -> Map<String, Object>`
  - `GET /api/reports/doctors?from={from}&to={to}` → `200 {"from": "...", "to": "...", "doctors": [...]}` hoặc `400 {"error": "..."}`

- [ ] **Step 1: Viết tests cho báo cáo bác sĩ và kiểm tra tham số ngày**

Trong `AppointmentServiceTest.java` và `ClinicQControllerTest.java`:
- `getDoctorReport_aggregatesByAppointmentDateAcrossAllDoctorsOrderedByIdAsc` (**Review Focus #5**): gồm bác sĩ có `COMPLETED` + `CANCELLED`, bác sĩ chỉ có `BOOKED`/`CHECKED_IN` (chỉ số = `0`), bác sĩ không có lịch (chỉ số = `0`), kiểm tra thứ tự đúng `doctorId` tăng dần dù doanh thu khác nhau (không xếp hạng).
- `getDoctorReport_includesBoundaryDatesAndIgnoresCompletedDateOutsideAppointmentRange`: lịch có `appointmentDate` nằm đúng `from` hoặc `to` được tính.
- `getDoctorReport_invalidOrMissingDatesOrReversedRangeThrows400`: thiếu `from`, thiếu `to`, `2026-02-30`, `from > to` → `400`.
- `getDoctorReportEndpoint_returnsJsonReportAnd400Error`: kiểm tra qua `MockMvc`.

- [ ] **Step 2: Chạy test xác nhận fail trước khi implement**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test --tests "com.clinicq.*" ; Pop-Location
```
Expected: FAIL compile vì `DoctorReportRow`, `ReportController` và `getDoctorReport` chưa tồn tại.

- [ ] **Step 3: Cài đặt `DoctorReportRow`, query repository, `getDoctorReport` và `ReportController`**

- Trong `AppointmentRepository.java`: thêm `List<Appointment> findByAppointmentDateBetween(LocalDate from, LocalDate to);` (Spring Data JPA `Between` bao gồm cả hai đầu `[from, to]`).
- Trong `DoctorReportRow.java`: các trường `doctorId`, `doctorName`, `specialty`, `completedCount`, `cancelledCount`, `revenue`.
- Trong `AppointmentService.java`:
  - `getDoctorReport(String rawFrom, String rawTo)`: parse `from` và `to` qua `parseStrictDate`; nếu `from.isAfter(to)` → `400`.
  - Nạp `doctorRepository.findAllByOrderByIdAsc()`, khởi tạo map giữ thứ tự theo `doctor.getId()`.
  - Duyệt `appointmentRepository.findByAppointmentDateBetween(from, to)`:
    - Nếu `COMPLETED` → tăng `completedCount` và cộng `totalAmount` vào `revenue`.
    - Nếu `CANCELLED` → tăng `cancelledCount`.
    - `BOOKED` / `CHECKED_IN` → bỏ qua.
  - Trả `Map.of("from", from.toString(), "to", to.toString(), "doctors", rows)`.
- Trong `ReportController.java`: `@RestController @RequestMapping("/api/reports")` với `@GetMapping("/doctors")` nhận `@RequestParam(required = false) String from, @RequestParam(required = false) String to`.

- [ ] **Step 4: Chạy Gradle tests và kiểm chứng API báo cáo thật trên MySQL**

Run:
```powershell
Push-Location clinicq-booking\backend; .\gradlew.bat test; Pop-Location
```
Khởi động Backend trên dữ liệu `init.sql` sạch (hoặc đối chiếu các ca vừa hoàn tất):
```powershell
curl.exe -s "http://localhost:8080/api/reports/doctors?from=2026-12-01&to=2026-12-31"
curl.exe -s "http://localhost:8080/api/reports/doctors?from=2026-12-23&to=2026-12-23"
curl.exe -i -s "http://localhost:8080/api/reports/doctors?from=2026-12-31&to=2026-12-01"
curl.exe -i -s "http://localhost:8080/api/reports/doctors?from=2026-12-01"
```
Expected: trên `init.sql` gốc `2026-12-01..2026-12-31`, BS 1..6 theo thứ tự ID:
- BS1 `(0, 1, 0)`, BS2 `(2, 0, 459000)`, BS3 `(1, 1, 250000)`, BS4 `(1, 0, 580000)`, BS5 `(1, 1, 250000)`, BS6 `(1, 0, 368000)`.
- `2026-12-23..2026-12-23`: đủ 6 bác sĩ với `(0, 0, 0)`.
- Tham số sai → `400 {"error":"..."}`.

- [ ] **Step 5: Commit Task 7**

```powershell
git add clinicq-booking/backend/src/
git commit -m "feat(reports): implement doctor revenue and status report endpoint"
```

---

### Task 8: Hoàn thiện React cho mọi thao tác

**Yêu cầu đề tương ứng:** Mục 4.1 (ô chọn chuyên khoa, nút Check-in nhập giờ đến), Mục 4.2 (nút Đổi lịch, xem lịch sử từng lịch, tải lại trang lịch sử vẫn còn), Mục 4.3 (nút Hoàn tất nhập phí dịch vụ & mã giảm giá, xem báo cáo theo bác sĩ), không cài thêm thư viện ngoài, `npm run build` không lỗi, không lỗi đỏ Console.

**Files:**
- Modify: `clinicq-booking/frontend/src/api/appointmentsApi.js`
- Create: `clinicq-booking/frontend/src/components/AppointmentFilters.jsx`
- Create: `clinicq-booking/frontend/src/components/AppointmentTable.jsx`
- Create: `clinicq-booking/frontend/src/components/RescheduleModal.jsx`
- Create: `clinicq-booking/frontend/src/components/HistoryPanel.jsx`
- Create: `clinicq-booking/frontend/src/components/CompleteModal.jsx`
- Create: `clinicq-booking/frontend/src/components/DoctorReportCard.jsx`
- Modify: `clinicq-booking/frontend/src/App.jsx`
- Modify: `clinicq-booking/frontend/src/styles.css`

**Interfaces:**
- Consumes API endpoints từ Tasks 2–7:
  - `GET /api/appointments?status=&patient=&specialty=`
  - `POST /api/appointments/{id}/check-in`
  - `POST /api/appointments/{id}/reschedule`
  - `GET /api/appointments/{id}/history`
  - `POST /api/appointments/{id}/complete`
  - `GET /api/reports/doctors?from=&to=`
- Produces:
  - Export functions trong `appointmentsApi.js`: `fetchAppointments`, `checkInAppointment`, `rescheduleAppointment`, `fetchAppointmentHistory`, `completeAppointment`, `fetchDoctorReport`.
  - Giao diện React đầy đủ thao tác 4.1–4.3 và giữ nguyên form đặt lịch cũ.

- [ ] **Step 1: Mở rộng `clinicq-booking/frontend/src/api/appointmentsApi.js`**

- Cập nhật `fetchAppointments({ status = "", patient = "", specialty = "" } = {})`: chỉ đính kèm `status` và `specialty` khi khác `""`, đính kèm `patient` khi `patient !== ""` (để Backend tự xử lý trim/rỗng).
- Thêm `checkInAppointment(id, arrivalTime)`, `rescheduleAppointment(id, { newDate, newStartTime })`, `fetchAppointmentHistory(id)`, `completeAppointment(id, { serviceFee, discountCode })` (khi `serviceFee === ""` hoặc `null` gửi `null`, nếu là chuỗi số nguyên hợp lệ gửi `Number(...)`, còn chuỗi sai gửi nguyên chuỗi để Backend trả `400` đồng nhất), và `fetchDoctorReport({ from, to })`.

- [ ] **Step 2: Tạo các component React cho 4.1, 4.2, 4.3 và nối trong `App.jsx` + `styles.css`**

- `AppointmentFilters.jsx`: giữ select `status` + input `patient`, thêm select `specialty` (`""`, `GENERAL`, `PEDIATRICS`, `DERMATOLOGY`).
- `AppointmentTable.jsx`: hiển thị `ID`, `Bác sĩ` + `Chuyên khoa`, `Bệnh nhân`, `Ngày hẹn`, `Giờ`, `Phí khám`, `Đã đổi / Phí đổi`, `Giờ đến`, `Tổng thu`, `Trạng thái`, và `Thao tác`:
  - `BOOKED`: ô nhập `HH:mm` + nút `Check-in`, nút `Đổi lịch`.
  - `CHECKED_IN`: nút `Hoàn tất`.
  - Mọi dòng: nút `Lịch sử`.
- `RescheduleModal.jsx`: chọn `newDate` (`type="date"`) và `newStartTime` (`SLOT_TIMES`), xác nhận gọi `rescheduleAppointment`, hiển thị phí đổi lịch trên banner và tự mở/cập nhật `HistoryPanel`.
- `HistoryPanel.jsx`: hiển thị bảng lịch sử đổi lịch (`oldDate`, `oldStartTime`, `newDate`, `newStartTime`, `fee`, `rescheduledDate`) từ API `GET /api/appointments/{id}/history`.
- `CompleteModal.jsx`: nhập `serviceFee` (mặc định `0`) và `discountCode` (tùy chọn, không tự `.trim()` ở Frontend!), xác nhận gọi `completeAppointment`, cập nhật bảng và thông báo `totalAmount` + `discountAmount`.
- `DoctorReportCard.jsx`: nhập `from`, `to` (mặc định khoảng ngày quanh `today` hoặc để người dùng chọn tự do), nút `Xem báo cáo`, hiển thị bảng `ID`, `Bác sĩ`, `Chuyên khoa`, `Lượt khám xong`, `Lịch bị huỷ`, `Doanh thu`.

- [ ] **Step 3: Chạy `npm run build` kiểm tra biên dịch không lỗi**

Run:
```powershell
Push-Location clinicq-booking\frontend; npm run build; Pop-Location
```
Expected: `vite build` hoàn tất, exit code `0`, không có warning/error làm hỏng build.

- [ ] **Step 4: Kiểm thử thao tác thật trên trình duyệt (UI + Reload + Console)**

Chạy Backend (`bootRun`) + Frontend (`npm run dev`), mở `http://localhost:5173`:
1. Kiểm tra lọc `specialty = PEDIATRICS`, gõ `  nguyen  `, kết hợp `status`.
2. Đặt lịch mới (chức năng cũ), check-in `#1` (`07:55`), check-in `#12` (`10:46` thấy banner lỗi `409` và trạng thái vẫn `BOOKED`).
3. Đổi lịch `#4` sang `2026-12-28 10:00`, xem lịch sử hiện phí `35.000`, bấm **F5 tải lại trang**, bấm `Lịch sử` ở `#4` thấy dữ liệu vẫn còn.
4. Hoàn tất `#9` với `serviceFee = 150000`, `discountCode = HEALTH10` thấy `301.000 VND`.
5. Xem báo cáo bác sĩ `2026-12-01` đến `2026-12-31`, kiểm tra số liệu cập nhật khớp.
6. Mở DevTools Console: **0 lỗi đỏ Console** và **0 uncaught page error**.

- [ ] **Step 5: Commit Task 8**

```powershell
git add clinicq-booking/frontend/src/
git commit -m "feat(frontend): add specialty filter, check-in, reschedule history, completion, and doctor report UI"
```

---

### Task 9: Test tích hợp và kiểm tra hồi quy

**Yêu cầu đề tương ứng:** Mục 4 & 5 (hạng mục 4 "Ghép nối và chạy": giữ chức năng cũ, chạy bằng `gradlew` với `init.sql` gốc, tương thích bộ dữ liệu khác không hardcode).

**Files:**
- Optional verify/extend: `clinicq-booking/backend/src/test/java/com/clinicq/service/AppointmentServiceTest.java` (thêm test chứng minh chạy với `configuredToday` khác `2026-12-23` và bộ dữ liệu bác sĩ/giá tiền hoàn toàn khác mẫu)
- No modification to `init.sql`, `.env`, `sample-agent.diff`.

- [ ] **Step 1: Bổ sung test không phụ thuộc dữ liệu mẫu (`TODAY` khác và giá/ID khác)**

Thêm 2 test trong `AppointmentServiceTest.java`:
- dùng `configuredToday = "2027-03-10"` với `doctorId = 99`, `consultationFee = 215000`, kiểm tra đổi lịch (`2027-03-12`, báo trước 2 ngày → `32000`) và check-in đúng `2027-03-10`.
- kiểm tra báo cáo với tập bác sĩ ID không liên tục (`10`, `25`) vẫn xếp tăng dần theo ID và trả `0` cho bác sĩ trống.

- [ ] **Step 2: Rà soát mã nguồn chống hardcode và kiểm tra full Gradle tests + Vite build**

Run (từ root):
```powershell
Get-ChildItem -Recurse -File clinicq-booking/backend/src/main, clinicq-booking/frontend/src | Select-String -Pattern "2026-12-23|LocalDate\.now|150000|185000|230000|Nguyen Van An"
Push-Location clinicq-booking\backend; .\gradlew.bat test; Pop-Location
Push-Location clinicq-booking\frontend; npm run build; Pop-Location
```
Expected: Không có hardcode ngày/tên/số tiền mẫu hay `LocalDate.now()` trong code nghiệp vụ (chỉ có fallback `@Value("${clinicq.today:2026-12-23}")` vốn có sẵn của starter-kit); `.\gradlew.bat test` và `npm run build` PASS 100%.

- [ ] **Step 3: Khôi phục sạch `init.sql` gốc và chạy nghiệm thu toàn trình E2E trên hệ thống thật**

1. Dừng Backend, chạy lại `clinicq-booking/database/init.sql` gốc.
2. Bật lại Backend bằng `.\gradlew.bat bootRun` (xác nhận Hibernate tạo lại `reschedule_histories` sạch sẽ không cần chạy SQL tay).
3. Chạy kịch bản xác minh cuối cùng cho cả API (`curl.exe`) và UI (`http://localhost:5173`), lưu lại đầu vào + kết quả thực tế (stdout/JSON/MySQL) để ghi vào `submission.md` ở Task 10.
4. Kiểm tra hồi quy API gốc: `GET /api/health`, `GET /api/doctors`, `GET /api/appointments`, `POST /api/appointments` tạo mới và chặn trùng khung giờ.

- [ ] **Step 4: Commit Task 9 (nếu có bổ sung test ở Step 1)**

```powershell
git add clinicq-booking/backend/src/test/
git commit -m "test: verify non-hardcoded TODAY and unseen dataset compatibility"
```

---

### Task 10: Phản biện `sample-agent.diff`, ghi `submission.md` và kiểm tra Git

**Yêu cầu đề tương ứng:** Mục 4.4 (3 lỗi trong `sample-agent.diff`), Mục 4.5 (điền đầy đủ `submission.md`, kiểm tra Git sạch, không sửa ngoài phạm vi, không commit `.env`/build/`node_modules`, không tự `git push`).

**Files:**
- Read-only: `sample-agent.diff` (tuyệt đối không sửa)
- Modify: `submission.md`

- [ ] **Step 1: Phân tích đối chiếu 3 lỗi nghiệp vụ trong `sample-agent.diff`**

Kiểm tra lại từng đoạn mã lỗi trong `sample-agent.diff` để điền bảng Mục 5 của `submission.md`:
1. **Giới hạn số lần đổi lịch (dòng 354 của `sample-agent.diff`):**
   - Đoạn mã lỗi: `if (appointment.getRescheduleCount() > MAX_RESCHEDULE_COUNT)`
   - Hậu quả + ví dụ: Cho phép đổi lịch lần thứ 3 thay vì tối đa 2 lần; trên dữ liệu mẫu, lịch `#8` (`Nguyen Thu Ha`, đã có `reschedule_count = 2`) vẫn đổi tiếp được thành 3 lần thay vì bị chặn `409`.
   - Cách sửa đúng: Đổi thành `>= MAX_RESCHEDULE_COUNT`.
2. **Kiểm tra trùng khung giờ khi đổi lịch (dòng 358–360 của `sample-agent.diff`):**
   - Đoạn mã lỗi: `appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTime(doctorId, newDate, newStartTime)`
   - Hậu quả + ví dụ: Tính cả lịch `CANCELLED` là giữ slot; trên dữ liệu mẫu, đổi lịch `#6` (`Vu Ngoc Mai`, BS `5`) sang `2026-12-27 14:00` (trùng lịch `#7` `Bui Quang Huy` của BS `5` đã `CANCELLED`) bị trả `409` sai quy tắc, dù đáng lẽ phải đổi được.
   - Cách sửa đúng: Dùng `hasConflict(doctorId, appointment.getId(), newDate, newStartTime)` với `findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(..., SLOT_HOLDING_STATUSES)` chỉ tính `BOOKED`, `CHECKED_IN`, `COMPLETED`.
3. **Làm tròn phí đổi lịch đến nghìn đồng (dòng 367 của `sample-agent.diff`):**
   - Đoạn mã lỗi: `int fee = appointment.getConsultationFee() * percent / 100 / 1000 * 1000;`
   - Hậu quả + ví dụ: Chia nguyên làm cụt bỏ toàn bộ phần lẻ `< 1000` thay vì làm tròn lên từ `>= 500`; trên dữ liệu mẫu, đổi `#4` (`Pham Minh Chau`, `consultationFee = 230.000`, hẹn `2026-12-24` báo trước 1 ngày → `15% × 230.000 = 34.500`) ra `34.000` thay vì `35.000`.
   - Cách sửa đúng: Dùng làm tròn đến nghìn đồng với ngưỡng `>= 500`: `(int) (((long) appointment.getConsultationFee() * percent + 50_000L) / 100_000L * 1000L)`.

- [ ] **Step 2: Điền đầy đủ các mục 1–6 trong `submission.md` bằng kết quả chạy thật**

- Điền thông tin đầu phiếu (giữ `Họ và tên`, `Lớp` hiện có; điền `Hệ điều hành: Windows`, phiên bản Java & Node.js thực tế; link GitHub để người dùng điền/cập nhật khi tạo repo).
- Mục 1: Đường dẫn `AGENTS.md`, `docs/superpowers/specs/07-clinicq-design.md`, `docs/superpowers/plans/07-clinicq-implementation.md` và trỏ rõ `Mục 5` của `07-clinicq-design.md` cho quy tắc trễ quá 15 phút.
- Mục 2, 3, 4: Dán lệnh chạy thật (`curl.exe` / thao tác UI) và kết quả thật vừa quan sát ở Task 9 (đủ cả ca thành công và ca lỗi cho 4.1, 4.2, 4.3). Không chép kết quả giả.
- Mục 5: Điền bảng 3 lỗi `sample-agent.diff` từ Step 1.

- [ ] **Step 3: Kiểm tra Git, chạy `npm run build` và dán bằng chứng cuối vào Mục 6 của `submission.md`**

Run (từ root):
```powershell
git log --oneline
$firstCommit = git rev-list --max-parents=0 HEAD
git diff --stat $firstCommit HEAD
git status
Push-Location clinicq-booking\frontend; npm run build; Pop-Location
```
- Xác nhận:
  - Commit đầu là `chore: initial starter kit`, có `>= 3` commit theo tiến độ.
  - `sample-agent.diff` và `clinicq-booking/database/init.sql` không có trong `git diff`.
  - Không có `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/` trong lịch sử commit hoặc staging (`git ls-files | Select-String -Pattern "\.env$|build/|node_modules|\.gradle"` trả rỗng).
  - Xử lý tệp untracked `tarter kit*` (xóa hoặc di chuyển theo xác nhận của người dùng) để `git status` sạch hoàn toàn sau khi commit `submission.md`.
- Dán kết quả thực tế của 4 lệnh trên + nhận xét phạm vi sửa (1–2 câu) vào Mục 6 của `submission.md`.

- [ ] **Step 4: Commit cuối cùng cho `submission.md` (KHÔNG tự ý `git push`)**

```powershell
git add submission.md
git commit -m "docs: complete submission evidence and sample-agent.diff review"
git status
```
Expected: `nothing to commit, working tree clean` (trừ khi giữ lại tệp lạ ngoài repo chưa dọn theo yêu cầu). Dừng lại và báo cáo kết quả cho người dùng tự review và `git push`.
