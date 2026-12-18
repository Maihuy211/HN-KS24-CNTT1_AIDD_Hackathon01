# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 07
- **Họ và tên:** Mai Văn Huy
- **Lớp:** CNTT1
- **Link repository GitHub:** https://github.com/Maihuy211/HN-KS24-CNTT1_AIDD_Hackathon01  https://github.com/Maihuy211/HN-KS24-CNTT1_AIDD_Hackathon01
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 17.0.12 (Gradle toolchain; PATH mặc định `java version "23.0.1"`), Node.js `v22.18.0` (`npm 10.9.3`)

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp bệnh nhân đến trễ quá 15 phút (mục 4.3):

```text
- Quy ước dự án: AGENTS.md
- Đặc tả thiết kế: docs/superpowers/specs/07-clinicq-design.md
- Kế hoạch triển khai: docs/superpowers/plans/07-clinicq-implementation.md
- Quyết định trường hợp bệnh nhân đến trễ quá 15 phút khi check-in:
  docs/superpowers/specs/07-clinicq-design.md — Mục 5 ("Quy tắc tự quyết — Check-in khi bệnh nhân đến trễ quá 15 phút"): từ phút thứ 16 trở đi trả HTTP 409 Conflict, giữ nguyên trạng thái BOOKED (không ghi arrivalTime), không thu thêm phí (0 VND), lễ tân hướng dẫn đổi lịch theo mục 4.2 nếu đủ điều kiện.
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Tìm tên, lọc chuyên khoa, check-in)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: tìm `nguyen`, tìm có dấu cách, chuyên khoa sai, check-in trễ đúng 15 phút, check-in khác ngày hẹn, giờ đến sai, lịch không tồn tại).

```shell
# Tìm kiếm, lọc chuyên khoa & kiểm tra đặt lịch gốc
curl.exe -s "http://localhost:8080/api/appointments?patient=nguyen"
curl.exe -s "http://localhost:8080/api/appointments?patient=%20%20Nguyen%20%20"
curl.exe -s "http://localhost:8080/api/appointments?patient=%20%20%20"
curl.exe -s "http://localhost:8080/api/appointments?specialty=PEDIATRICS&status=BOOKED&patient=pham"
curl.exe -s -w " [HTTP %{http_code}]\n" "http://localhost:8080/api/appointments?specialty=CARDIOLOGY"

# Check-in (trễ đúng 15 phút, khác ngày hẹn, sai trạng thái, giờ sai, không tồn tại) & đặt lịch gốc
'{"arrivalTime":"09:15"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/2/check-in -H "Content-Type: application/json" --data-binary '@-'
'{"arrivalTime":"10:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/5/check-in -H "Content-Type: application/json" --data-binary '@-'
'{"arrivalTime":"08:30"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/3/check-in -H "Content-Type: application/json" --data-binary '@-'
'{"arrivalTime":"8:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/20/check-in -H "Content-Type: application/json" --data-binary '@-'
'{"arrivalTime":"08:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/999/check-in -H "Content-Type: application/json" --data-binary '@-'
'{"doctorId":1,"patientName":"  Le Minh Anh  ","appointmentDate":"2026-12-29","startTime":"11:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments -H "Content-Type: application/json" --data-binary '@-'
'{"doctorId":1,"patientName":"Duplicate Test","appointmentDate":"2026-12-29","startTime":"11:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments -H "Content-Type: application/json" --data-binary '@-'
```

```text
GET /api/appointments?patient=nguyen -> count=3 ids=[1,8,19]
GET /api/appointments?patient=%20%20Nguyen%20%20 -> count=3 ids=[1,8,19]
GET /api/appointments?patient=%20%20%20 -> count=22 ids=[1..22] (không lọc)
GET /api/appointments?specialty=PEDIATRICS&status=BOOKED&patient=pham -> count=1 ids=[4]
GET ?specialty=CARDIOLOGY -> {"error":"Invalid specialty filter"} [HTTP 400]

POST /api/appointments/2/check-in (09:15) -> {"appointment":{"id":2,...,"startTime":"09:00","status":"CHECKED_IN","arrivalTime":"09:15",...}} [HTTP 200]
POST /api/appointments/5/check-in -> {"error":"Check-in is only allowed on the appointment date"} [HTTP 409]
POST /api/appointments/3/check-in -> {"error":"Only BOOKED appointments can be checked in"} [HTTP 409]
POST /api/appointments/20/check-in (8:00) -> {"error":"arrivalTime must be a valid HH:mm time"} [HTTP 400]
POST /api/appointments/999/check-in -> {"error":"Appointment not found"} [HTTP 404]

POST /api/appointments (BS 1, 2026-12-29 11:00) -> {"appointment":{"id":23,"patientName":"Le Minh Anh","consultationFee":150000,"status":"BOOKED",...}} [HTTP 201]
POST /api/appointments (trùng slot) -> {"error":"Doctor already has an appointment in this slot"} [HTTP 409]

Kiểm tra UI trên http://localhost:5173/: tìm "  nguyen  " hiện #1, #8, #19; "   " hiện đủ 23 dòng; lọc PEDIATRICS + BOOKED + "pham" hiện #4; check-in #20 lúc "16:10" hiện banner xanh "Đã check-in lịch #20 lúc 16:10" và đổi thành "Đã đến"; đặt lịch #24 ("UI Verify Patient", 2026-12-30 11:00) thành công và đặt trùng báo lỗi 409; 0 lỗi đỏ Console.
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Đổi lịch và lịch sử)

Ghi các ca: báo trước từ 3 ngày, báo trước 1–2 ngày (có làm tròn), đổi đúng ngày hẹn, trùng khung giờ bác sĩ, đổi vào khung giờ của lịch đã huỷ, đổi lần 3, ngày hoặc giờ mới sai, lịch đã qua, xem lịch sử.

```shell
# Trùng khung giờ bác sĩ, báo trước 3 ngày, 2 ngày (làm tròn + trùng slot CANCELLED), 0 ngày, lần 2 & lần 3
'{"newDate":"2026-12-28","newStartTime":"10:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/5/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-30","newStartTime":"10:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/5/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-27","newStartTime":"14:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/6/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-24","newStartTime":"10:30"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/12/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2027-01-03","newStartTime":"14:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/21/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2027-01-04","newStartTime":"14:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/21/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-29","newStartTime":"15:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/8/reschedule -H "Content-Type: application/json" --data-binary '@-'

# Ngày/giờ mới sai, trùng lịch cũ, lịch đã qua, sai trạng thái, xem lịch sử
'{"newDate":"2026-12-23","newStartTime":"10:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/4/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2027-01-07","newStartTime":"10:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/4/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-29","newStartTime":"12:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/4/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-28","newStartTime":"10:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/4/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-29","newStartTime":"09:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/10/reschedule -H "Content-Type: application/json" --data-binary '@-'
curl.exe -s -w " [HTTP %{http_code}]\n" http://localhost:8080/api/appointments/6/history
curl.exe -s -w " [HTTP %{http_code}]\n" http://localhost:8080/api/appointments/4/history
```

```text
#5 -> slot #4 (2026-12-28 10:00, cùng BS 4) -> {"error":"Doctor already has an appointment in this slot"} [HTTP 409]
#5 (2026-12-26 -> 2026-12-30 10:00, báo trước 3 ngày) -> fee=0, rescheduleCount=1, history=[{"id":2,"appointmentId":5,"oldDate":"2026-12-26","oldStartTime":"10:00","newDate":"2026-12-30","newStartTime":"10:00","fee":0,"rescheduledDate":"2026-12-23"}] [HTTP 200]
#6 (2026-12-25 -> 2026-12-27 14:00, slot #7 CANCELLED, 250000*15%=37500->38000) -> fee=38000, rescheduleFee=38000, history=[{"id":3,"appointmentId":6,...,"fee":38000}] [HTTP 200]
#12 (2026-12-23 -> 2026-12-24 10:30, 0 ngày, 150000*30%=45000) -> fee=45000, rescheduleCount=1, rescheduleFee=45000 [HTTP 200]
#21 lần 2 (2026-12-30 -> 2027-01-03 14:00) -> fee=0, rescheduleCount=2, rescheduleFee=35000 [HTTP 200]
#21 lần 3 & #8 lần 3 -> {"error":"Maximum reschedule limit (2) reached"} [HTTP 409]

#4 newDate=2026-12-23 / 2027-01-07 -> {"error":"newDate must be after today and within 14 days from today"} [HTTP 400]
#4 newStartTime=12:00 -> {"error":"newStartTime must be a slot at :00 or :30, 08:00-11:30 or 13:30-16:30"} [HTTP 400]
#4 trùng ngày giờ cũ (2026-12-28 10:00) -> {"error":"New date and time must be different from current appointment"} [HTTP 400]
#10 (2026-12-20, lịch đã qua) -> {"error":"Past appointments cannot be rescheduled"} [HTTP 409]

GET /api/appointments/6/history -> {"history":[{"id":3,"appointmentId":6,"oldDate":"2026-12-25","oldStartTime":"14:00","newDate":"2026-12-27","newStartTime":"14:00","fee":38000,"rescheduledDate":"2026-12-23"}],"appointmentId":6} [HTTP 200]
GET /api/appointments/4/history -> {"history":[{"id":1,"appointmentId":4,"oldDate":"2026-12-24","oldStartTime":"09:00","newDate":"2026-12-28","newStartTime":"10:00","fee":35000,"rescheduledDate":"2026-12-23"}],"appointmentId":4} [HTTP 200]

Kiểm tra UI + tải lại trang: đổi #11 (2026-12-29 08:00 -> 2026-12-30 09:30, phí 0 VND), bấm F5 tải lại trang, mở "Lịch sử" ở #11 vẫn hiển thị (2026-12-29 08:00 -> 2026-12-30 09:30, 0 VND, 2026-12-23) và ở #6 vẫn hiển thị (2026-12-25 14:00 -> 2026-12-27 14:00, 38.000 VND).
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Hoàn tất khám và báo cáo)

Ghi các ca: hoàn tất không mã, mã giảm dưới trần, mã chạm trần, phí dịch vụ sai, mã sai, hoàn tất lịch chưa check-in, bệnh nhân đến trễ quá 15 phút (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
# Bệnh nhân đến trễ > 15 phút trên #12 (10:30, trước khi đổi lịch #12)
'{"arrivalTime":"10:46"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/12/check-in -H "Content-Type: application/json" --data-binary '@-'
'{"arrivalTime":"10:50"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/12/check-in -H "Content-Type: application/json" --data-binary '@-'

# Lỗi phí dịch vụ, mã giảm giá, sai trạng thái, không tồn tại
'{"serviceFee":-1,"discountCode":""}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/1/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":12.5,"discountCode":""}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/1/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":0,"discountCode":"health10"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/1/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":0,"discountCode":" HEALTH10"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/1/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":0}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/5/complete -H "Content-Type: application/json" --data-binary '@-'

# Hoàn tất không mã (#2), mã dưới trần (#1), chặn check-in/đổi lịch sau COMPLETED (#1) & báo cáo bác sĩ
'{"serviceFee":50000,"discountCode":""}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/2/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":25000,"discountCode":"HEALTH10"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/1/complete -H "Content-Type: application/json" --data-binary '@-'
'{"arrivalTime":"08:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/1/check-in -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-29","newStartTime":"08:00"}' | curl.exe -s -w " [HTTP %{http_code}]\n" -X POST http://localhost:8080/api/appointments/1/reschedule -H "Content-Type: application/json" --data-binary '@-'
curl.exe -s -w " [HTTP %{http_code}]\n" "http://localhost:8080/api/reports/doctors?from=2026-12-01&to=2026-12-31"
curl.exe -s -w " [HTTP %{http_code}]\n" "http://localhost:8080/api/reports/doctors?from=2026-12-25&to=2026-12-25"
curl.exe -s -w " [HTTP %{http_code}]\n" "http://localhost:8080/api/reports/doctors?from=2026-12-31&to=2026-12-01"
curl.exe -s -w " [HTTP %{http_code}]\n" "http://localhost:8080/api/reports/doctors?from=2026-12-01"
```

```text
#12 đến 10:46 & 10:50 -> {"error":"Patient arrived more than 15 minutes late; check-in is rejected. Please guide the patient to reschedule if eligible."} [HTTP 409]; truy vấn lại #12 vẫn status=BOOKED, arrivalTime=null, rescheduleFee=0.

#1 serviceFee=-1 / 12.5 -> {"error":"serviceFee must be a non-negative integer"} [HTTP 400]
#1 discountCode="health10" / " HEALTH10" -> {"error":"Invalid discountCode"} [HTTP 400]
#5 (BOOKED) hoàn tất -> {"error":"Only CHECKED_IN appointments can be completed"} [HTTP 409]

#2 không mã (185000 + 50000) -> status=COMPLETED, discountAmount=0, totalAmount=235000, completedDate="2026-12-23" [HTTP 200]
#1 HEALTH10 dưới trần (150000 + 25000 = 175000 -> 10%=17500->18000) -> discountCode="HEALTH10", discountAmount=18000, totalAmount=157000, completedDate="2026-12-23" [HTTP 200]
#1 sau COMPLETED gọi check-in -> {"error":"Only BOOKED appointments can be checked in"} [HTTP 409]; gọi reschedule -> {"error":"Only BOOKED appointments can be rescheduled"} [HTTP 409]

UI #20 HEALTH10 chạm trần (320000 + 300000 = 620000 -> 62000 -> trần 50000): check-in #20 16:16 báo lỗi 409, check-in 16:10 thành công, hoàn tất #20 với serviceFee=300000 và discountCode=HEALTH10 hiện banner "Đã hoàn tất lịch #20 · Giảm giá: 50.000 VND · Tổng thu: 570.000 VND" (F5 tải lại trang vẫn giữ "Khám xong" và "570.000 VND").
Ghi chú: ca kết hợp rescheduleFee > 0 với HEALTH10 (không giảm trên rescheduleFee) đã kiểm chứng qua unit test AppointmentServiceTest.complete_health10RoundsToThousandUnderCapAndExcludesRescheduleFee (35/35 pass), vì trên dữ liệu thực tế lúc TODAY=2026-12-23 mọi lịch đổi đều có appointmentDate > TODAY nên không thể check-in trực tiếp nếu chưa qua ngày mới.

Báo cáo 2026-12-01..2026-12-31 (sau hoàn tất #1, #2 và trước hoàn tất #20): BS 1..6 theo thứ tự ID: (1,1,157000), (4,0,995000), (2,1,800000), (1,0,580000), (1,1,250000), (1,0,368000) [HTTP 200]. Sau hoàn tất #20 trên UI, BS 6 cập nhật thành (2,0,938.000 VND) hiển thị đúng trên UI (0 lỗi Console).
Báo cáo 2026-12-25..2026-12-25 (chỉ có lịch BOOKED): đủ 6 bác sĩ với chỉ số (0, 0, 0) [HTTP 200].
Báo cáo from > to -> {"error":"from date must not be after to date"} [HTTP 400]; thiếu to -> {"error":"to must be a valid YYYY-MM-DD date"} [HTTP 400].
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `if (appointment.getRescheduleCount() > MAX_RESCHEDULE_COUNT)` (dòng 354 trong `sample-agent.diff`, với `MAX_RESCHEDULE_COUNT = 2`) | Cho phép đổi lịch thêm lần thứ 3 thay vì tối đa 2 lần, vì khi `rescheduleCount` đang bằng `2` thì điều kiện `2 > 2` vẫn sai nên không chặn. Ví dụ trong `init.sql`, lịch `#8` (`Nguyen Thu Ha`, bác sĩ `6`, `2026-12-28 15:00`, đang có `reschedule_count = 2`) vẫn đổi tiếp được thành 3 lần thay vì bị chặn lỗi `409`. | Đổi dấu `>` thành `>=`: `if (appointment.getRescheduleCount() >= MAX_RESCHEDULE_COUNT)`. |
| 2 | `appointmentRepository.findByDoctorIdAndAppointmentDateAndStartTime(doctorId, newDate, newStartTime)` (dòng 358–360 trong `sample-agent.diff`) | Khi kiểm tra trùng giờ của bác sĩ, code chỉ loại chính lịch đang đổi mà không bỏ qua các lịch có trạng thái `CANCELLED`, nên lịch đã huỷ vẫn bị tính là đang giữ chỗ. Ví dụ trong `init.sql`, đổi lịch `#6` (`Vu Ngoc Mai`, bác sĩ `5`) sang `2026-12-27 14:00` sẽ bị chặn `409` do đụng lịch `#7` (`Bui Quang Huy`, bác sĩ `5`, `2026-12-27 14:00`) dù lịch `#7` đã `CANCELLED`. | Chỉ kiểm tra trùng với các trạng thái giữ chỗ (`BOOKED`, `CHECKED_IN`, `COMPLETED`) qua `findByDoctorIdAndAppointmentDateAndStartTimeAndStatusIn(...)` và bỏ qua chính lịch đang đổi. |
| 3 | `int fee = appointment.getConsultationFee() * percent / 100 / 1000 * 1000;` (dòng 367 trong `sample-agent.diff`) | Phép chia số nguyên cắt bỏ toàn bộ phần lẻ dưới `1.000` (luôn làm tròn xuống), trái quy tắc đề là phần lẻ `>= 500` làm tròn lên nghìn đồng. Ví dụ trong `init.sql`, lịch `#4` (`Pham Minh Chau`, `consultation_fee = 230000`, ngày hẹn `2026-12-24` cách `TODAY = 2026-12-23` đúng 1 ngày nên chịu phí `15%`): `230.000 × 15% = 34.500` phải làm tròn thành `35.000`, nhưng code sai lại ra `34.000`. | Dùng công thức làm tròn lên khi phần lẻ `>= 500`: `(int) (((long) appointment.getConsultationFee() * percent + 50_000L) / 100_000L * 1000L)`. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
> git log --oneline (trước commit cập nhật link GitHub trong submission.md)
5ab7133 docs: complete submission evidence and sample-agent.diff review
2dc4dae fix(frontend): remove duplicate handler declarations in App.jsx
a0b9ad1 feat: add completion discounts and doctor reports
4a3bcb1 feat: add rescheduling fees and persistent history
0f8a7a9 feat(frontend): add specialty filter and check-in UI
71da629 feat(check-in): add check-in endpoint and 15-minute late rejection rule
f645987 fix(appointments): support case-insensitive trimmed patient search and specialty filter
6def510 docs: add project rules specification and plan
4050cdc chore: initial starter kit

> git diff --stat 4050cdc HEAD
 AGENTS.md                                          |  62 ++
 clinicq-booking/backend/build.gradle               |   1 +
 .../clinicq/controller/AppointmentController.java  |  36 +-
 .../com/clinicq/controller/ReportController.java   |  25 +
 .../main/java/com/clinicq/dto/CheckInRequest.java  |  13 +
 .../clinicq/dto/CompleteAppointmentRequest.java    |  22 +
 .../main/java/com/clinicq/dto/DoctorReportRow.java |  60 ++
 .../java/com/clinicq/dto/RescheduleRequest.java    |  22 +
 .../java/com/clinicq/model/RescheduleHistory.java  | 115 ++++
 .../clinicq/repository/AppointmentRepository.java  |   2 +
 .../repository/RescheduleHistoryRepository.java    |   9 +
 .../com/clinicq/service/AppointmentService.java    | 243 +++++++-
 .../clinicq/controller/ClinicQControllerTest.java  | 268 ++++++++
 .../clinicq/service/AppointmentServiceTest.java    | 621 ++++++++++++++++++
 clinicq-booking/frontend/src/App.jsx               | 178 ++++--
 .../frontend/src/api/appointmentsApi.js            |  53 +-
 .../frontend/src/components/AppointmentFilters.jsx |  40 ++
 .../frontend/src/components/AppointmentTable.jsx   | 110 ++++
 .../frontend/src/components/CompleteModal.jsx      |  50 ++
 .../frontend/src/components/DoctorReportCard.jsx   |  57 ++
 .../frontend/src/components/HistoryPanel.jsx       |  46 ++
 .../frontend/src/components/RescheduleModal.jsx    |  51 ++
 clinicq-booking/frontend/src/styles.css            |  29 +
 .../superpowers/plans/07-clinicq-implementation.md | 693 +++++++++++++++++++++
 docs/superpowers/specs/07-clinicq-design.md        | 268 ++++++++
 submission.md                                      | 186 +++++-
 26 files changed, 3199 insertions(+), 61 deletions(-)

> git status (ở bước 5ab7133, trước commit cập nhật link GitHub)
On branch main
nothing to commit, working tree clean

> .\gradlew.bat test --rerun-tasks (trong clinicq-booking/backend/)
BUILD SUCCESSFUL in 56s
ClinicQControllerTest: 10 tests, 0 failures, 0 errors, 0 skipped
AppointmentServiceTest: 25 tests, 0 failures, 0 errors, 0 skipped

> npm run build (trong clinicq-booking/frontend/)
vite v5.4.21 building for production...
✓ 38 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-_xWe9Wj2.css    1.84 kB │ gzip:  0.75 kB
dist/assets/index-BuLpFTvw.js   155.70 kB │ gzip: 49.53 kB
✓ built in 1.40s

Nhận xét phạm vi sửa: Mọi thay đổi đều nằm gọn trong tài liệu chuẩn bị (AGENTS.md, docs/superpowers/), mã nguồn Backend/Frontend mục 4.1–4.3, bài test tương ứng và submission.md; ngoài 1 dòng testRuntimeOnly 'org.junit.platform:junit-platform-launcher' trong build.gradle để chạy JUnit 5 trên Gradle 9.7.1, không sửa tệp ngoài phạm vi (sample-agent.diff và database/init.sql giữ nguyên 100%, không commit .env, build/, .gradle/, node_modules/ hay dist/).
```
