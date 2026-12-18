# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 07
- **Họ và tên:** Mai Văn Huy
- **Lớp:** CNTT1
- **Link repository GitHub:** https://github.com/Maihuy211/HN-KS24-CNTT1_AIDD_Hackathon01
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
# Truy vấn động từ API: TODAY = 2026-12-23, chọn bác sĩ & slot trống từ GET /api/doctors và GET /api/appointments
# 1) Tìm kiếm & lọc chuyên khoa
curl.exe -s "http://localhost:8080/api/appointments?patient=nguyen"
curl.exe -s "http://localhost:8080/api/appointments?patient=NGUYEN"
curl.exe -s "http://localhost:8080/api/appointments?patient=%20%20Nguyen%20%20"
curl.exe -s "http://localhost:8080/api/appointments?patient=%20%20%20"
curl.exe -s "http://localhost:8080/api/appointments?specialty=PEDIATRICS&status=BOOKED"
curl.exe -s "http://localhost:8080/api/appointments?specialty=CARDIOLOGY"

# 2) Đặt lịch mới trên slot trống ngày TODAY (doc 1, 2026-12-23 08:30 -> #25) + chặn trùng + check-in
'{"doctorId":1,"patientName":"  Verify Patient A  ","appointmentDate":"2026-12-23","startTime":"08:30"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments -H "Content-Type: application/json" --data-binary '@-'
'{"doctorId":1,"patientName":"Dup Patient","appointmentDate":"2026-12-23","startTime":"08:30"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments -H "Content-Type: application/json" --data-binary '@-'
'{"arrivalTime":"8:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/25/check-in -H "Content-Type: application/json" --data-binary '@-'
'{"arrivalTime":"08:45"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/25/check-in -H "Content-Type: application/json" --data-binary '@-'
'{"doctorId":2,"patientName":"Verify Patient B0","appointmentDate":"2026-12-23","startTime":"08:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments -H "Content-Type: application/json" --data-binary '@-'
'{"arrivalTime":"07:55"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/26/check-in -H "Content-Type: application/json" --data-binary '@-'
'{"arrivalTime":"08:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/27/check-in -H "Content-Type: application/json" --data-binary '@-'   # #27 hẹn 2026-12-24
'{"arrivalTime":"08:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/999999/check-in -H "Content-Type: application/json" --data-binary '@-'
```

```text
GET ?patient=nguyen / ?patient=NGUYEN / ?patient=%20%20Nguyen%20%20 -> HTTP 200, count=3
GET ?patient=%20%20%20 -> HTTP 200, count=24 (không lọc)
GET ?specialty=PEDIATRICS&status=BOOKED -> HTTP 200, count=4
GET ?specialty=CARDIOLOGY -> HTTP 400 {"error":"Invalid specialty filter"}

POST /api/appointments (#25, doc 1, 2026-12-23 08:30, fee=150000) -> HTTP 201, name='Verify Patient A'
POST /api/appointments (trùng slot) -> HTTP 409 {"error":"Doctor already has an appointment in this slot"}

Check-in #25 giờ sai ("8:00") -> HTTP 400 {"error":"arrivalTime must be a valid HH:mm time"}
Check-in #25 trễ đúng 15 phút (08:45 vs 08:30) -> HTTP 200, status=CHECKED_IN, arrivalTime=08:45
Check-in #26 đến sớm (07:55 vs 08:00) -> HTTP 200, status=CHECKED_IN, arrivalTime=07:55
Check-in #27 khác ngày hẹn (2026-12-24 != 2026-12-23) -> HTTP 409 {"error":"Check-in is only allowed on the appointment date"}
Check-in #25 sau khi đã CHECKED_IN / hoặc lịch COMPLETED (#1) / CANCELLED (#7) -> HTTP 409 {"error":"Only BOOKED appointments can be checked in"}
Check-in #999999 -> HTTP 404 {"error":"Appointment not found"}

Kiểm tra UI trên http://localhost:5173/: tìm "  nguyen  " hiện 3 dòng (#1, #8, #19); "   " hiện đủ 30 dòng; lọc PEDIATRICS + BOOKED + "pham" hiện 1 dòng (#4); đặt mới #31 ("UI Flow Checkin", Doc 4, 2026-12-23 08:00) thành công (HTTP 201), đặt trùng báo lỗi đỏ 409, check-in #31 lúc "08:10" hiện banner xanh "Đã check-in lịch #31 lúc 08:10" và đổi thành "Đã đến"; 0 lỗi đỏ Console.
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Đổi lịch và lịch sử)

Ghi các ca: báo trước từ 3 ngày, báo trước 1–2 ngày (có làm tròn), đổi đúng ngày hẹn, trùng khung giờ bác sĩ, đổi vào khung giờ của lịch đã huỷ, đổi lần 3, ngày hoặc giờ mới sai, lịch đã qua, xem lịch sử.

```shell
# Tạo các lịch trống qua API để kiểm thử không hardcode:
# #27 (Doc 2, fee=185000, hẹn 2026-12-24 08:00 — báo trước 1 ngày)
# #28 (Doc 3, fee=200000, hẹn 2026-12-23 08:00 — đổi đúng ngày hẹn 0 ngày)
# #29 (Doc 3, fee=200000, hẹn 2026-12-26 08:00 — báo trước 3 ngày)
'{"newDate":"2026-12-23","newStartTime":"10:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/27/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2027-01-07","newStartTime":"10:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/27/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-02-30","newStartTime":"10:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/27/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-27","newStartTime":"12:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/27/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-24","newStartTime":"08:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/27/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-27","newStartTime":"08:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/27/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-28","newStartTime":"08:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/27/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-29","newStartTime":"08:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/27/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-25","newStartTime":"08:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/28/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-29","newStartTime":"08:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/29/reschedule -H "Content-Type: application/json" --data-binary '@-'
'{"newDate":"2026-12-29","newStartTime":"08:00"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/28/reschedule -H "Content-Type: application/json" --data-binary '@-'
curl.exe -s -w "`n%{http_code}" http://localhost:8080/api/appointments/27/history
```

```text
#27 ngày/giờ mới sai (2026-12-23, 2027-01-07, 2026-02-30, 12:00, trùng lịch cũ 2026-12-24 08:00) -> đều HTTP 400.
#27 lần 1 (2026-12-24 -> 2026-12-27, 1 ngày: 185000*15%=27750->28000) -> HTTP 200, fee=28000, count=1, totalResFee=28000, histLen=1.
#27 lần 2 (2026-12-27 -> 2026-12-28, >=3 ngày -> 0%) -> HTTP 200, fee=0, count=2, totalResFee=28000, histLen=2.
#27 lần 3 -> HTTP 409 {"error":"Maximum reschedule limit (2) reached"}.
#28 đổi đúng ngày hẹn (2026-12-23 -> 2026-12-25, 0 ngày: 200000*30%=60000) -> HTTP 200, fee=60000.
#29 báo trước 3 ngày (2026-12-26 -> 2026-12-29 08:00) -> HTTP 200, fee=0.
#28 trùng slot #29 (Doc 3, 2026-12-29 08:00) -> HTTP 409 {"error":"Doctor already has an appointment in this slot"}.
Lịch đã qua (#10, 2026-12-20) -> HTTP 409 {"error":"Past appointments cannot be rescheduled"}; lịch không tồn tại (#999) -> HTTP 404.
GET /api/appointments/27/history -> HTTP 200, count=2.

Kiểm tra UI + tải lại trang: đặt lịch #32 ("UI Flow Resched", Doc 5 250.000 VND, 2026-12-24 08:00), bấm "Đổi lịch" sang 2026-12-27 08:30 -> banner xanh "Đã đổi lịch #32 sang 2026-12-27 08:30 · Phí đổi: 38.000 VND" (250.000*15%=37.500->38.000) và mở bảng lịch sử; bấm F5 tải lại trang, bấm "Lịch sử" ở #32 vẫn thấy bản ghi (2026-12-24 08:00 -> 2026-12-27 08:30, 38.000 VND, 2026-12-23) từ MySQL.

Ghi chú phạm vi môi trường: Ca "đổi vào slot của lịch đã huỷ (CANCELLED)" không thể tạo lịch CANCELLED mới trong DB hiện tại do không có API huỷ lịch và không reset init.sql (trong DB hiện tại lịch #6 đã ở sẵn tại slot 2026-12-27 14:00 cùng lịch #7 CANCELLED, và logic loại trừ CANCELLED đã kiểm chứng qua AppointmentServiceTest.reschedule_ignoresCancelledAndSelfButBlocksHeldSlot).
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Hoàn tất khám và báo cáo)

Ghi các ca: hoàn tất không mã, mã giảm dưới trần, mã chạm trần, phí dịch vụ sai, mã sai, hoàn tất lịch chưa check-in, bệnh nhân đến trễ quá 15 phút (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
# Đến trễ > 15 phút trên #25 (08:30 -> gửi 08:46) trước khi check-in hợp lệ
'{"arrivalTime":"08:46"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/25/check-in -H "Content-Type: application/json" --data-binary '@-'

# Phí dịch vụ sai & mã giảm giá sai trên #25 (CHECKED_IN)
'{"serviceFee":-1,"discountCode":""}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/25/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":12.5,"discountCode":""}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/25/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":"abc","discountCode":""}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/25/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":0,"discountCode":"health10"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/25/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":0,"discountCode":" HEALTH10"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/25/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":0,"discountCode":"VIP50"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/25/complete -H "Content-Type: application/json" --data-binary '@-'

# Hoàn tất dưới trần (#25), chạm trần (#26), không mã (#30), lịch chưa check-in (#29) & kiểm tra báo cáo
'{"serviceFee":25000,"discountCode":"HEALTH10"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/25/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":400000,"discountCode":"HEALTH10"}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/26/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":50000,"discountCode":""}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/30/complete -H "Content-Type: application/json" --data-binary '@-'
'{"serviceFee":0}' | curl.exe -s -w "`n%{http_code}" -X POST http://localhost:8080/api/appointments/29/complete -H "Content-Type: application/json" --data-binary '@-'
curl.exe -s "http://localhost:8080/api/reports/doctors?from=2026-12-23&to=2026-12-23"
curl.exe -s "http://localhost:8080/api/reports/doctors?from=2027-01-12&to=2027-01-12"
curl.exe -s "http://localhost:8080/api/reports/doctors?from=2026-12-28&to=2026-12-24"
curl.exe -s "http://localhost:8080/api/reports/doctors?from=2026-12-23"
```

```text
#25 đến 08:46 (trễ 16p) -> HTTP 409 {"error":"Patient arrived more than 15 minutes late; check-in is rejected. Please guide the patient to reschedule if eligible."}; kiểm tra DB vẫn status=BOOKED, arrivalTime=null.

#25 serviceFee=-1 / 12.5 / "abc" -> HTTP 400 {"error":"serviceFee must be a non-negative integer"}
#25 discountCode="health10" / " HEALTH10" / "VIP50" -> HTTP 400 {"error":"Invalid discountCode"}
#25 hoàn tất dưới trần (150000+25000=175000 -> giảm 18000) -> HTTP 200, discount=18000, total=157000, completedDate=2026-12-23.
Sau COMPLETED gọi check-in & reschedule trên #25 -> đều HTTP 409.
#26 hoàn tất chạm trần (185000+400000=585000 -> 10%=58500 -> trần 50000) -> HTTP 200, discount=50000, total=535000.
#30 hoàn tất không mã (200000+50000) -> HTTP 200, discount=0, total=250000.
#29 (BOOKED) hoàn tất -> HTTP 409; #999999 hoàn tất -> HTTP 404.

Báo cáo 2026-12-23..2026-12-23 (6 bác sĩ theo ID 1..6, sau hoàn tất #25, #26, #30):
  Doc 1: 1->2 completed, rev 157000->314000; Doc 2: 2->3 completed, rev 536000->1071000; Doc 3: 1->2 completed, rev 550000->800000; Doc 4: 0->0; Doc 5: 0->0; Doc 6: 1->1, rev 570000->570000.
Báo cáo khoảng trống 2027-01-12..2027-01-12 -> HTTP 200, revs=[0,0,0,0,0,0].
Báo cáo from > to -> HTTP 400 {"error":"from date must not be after to date"}; thiếu to -> HTTP 400 {"error":"to must be a valid YYYY-MM-DD date"}.

Kiểm tra UI: trên #31 check-in 08:16 lỗi 409 (giữ "Đã đặt"), check-in 08:10 thành công, hoàn tất với serviceFee=100000 & HEALTH10 -> banner xanh "Đã hoàn tất lịch #31 · Giảm giá: 33.000 VND · Tổng thu: 297.000 VND"; reload F5 #31 vẫn "Khám xong" 297.000 VND; xem báo cáo 2026-12-23..2026-12-23 thấy Doc 4 tăng lên 1 completed / 297.000 VND; gửi 2026-12-23..2026-12-20 hiện banner đỏ "from date must not be after to date"; 0 lỗi đỏ Console.
Ghi chú phạm vi môi trường: ca hoàn tất có sẵn rescheduleFee > 0 kết hợp HEALTH10 (không giảm trên rescheduleFee) đã xác minh qua unit test AppointmentServiceTest.complete_health10RoundsToThousandUnderCapAndExcludesRescheduleFee (35/35 pass), vì khi TODAY=2026-12-23 mọi lịch đổi qua API đều có appointmentDate > TODAY nên không thể check-in trực tiếp nếu không nạp lại init.sql.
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
# Lưu ý: các kết quả git log / git diff --stat / git status bên dưới được chụp ngay trước commit cập nhật bằng chứng này trong submission.md:

> git log --oneline
030338c docs: add GitHub repository link to submission.md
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
 submission.md                                      | 187 +++++-
 26 files changed, 3199 insertions(+), 62 deletions(-)

> git status (chụp trước commit tài liệu mới nhất)
On branch main
Your branch is up to date with 'origin/main'.

nothing to commit, working tree clean

> .\gradlew.bat test --rerun-tasks (trong clinicq-booking/backend/)
BUILD SUCCESSFUL in 22s
ClinicQControllerTest: 10 tests, 0 failures, 0 errors, 0 skipped
AppointmentServiceTest: 25 tests, 0 failures, 0 errors, 0 skipped

> npm run build (trong clinicq-booking/frontend/)
vite v5.4.21 building for production...
✓ 38 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-_xWe9Wj2.css    1.84 kB │ gzip:  0.75 kB
dist/assets/index-BuLpFTvw.js   155.70 kB │ gzip: 49.53 kB
✓ built in 1.55s

Nhận xét phạm vi sửa: Mọi thay đổi đều nằm gọn trong tài liệu chuẩn bị (AGENTS.md, docs/superpowers/), mã nguồn Backend/Frontend mục 4.1–4.3, bài test tương ứng và submission.md; ngoài 1 dòng testRuntimeOnly 'org.junit.platform:junit-platform-launcher' trong build.gradle để chạy JUnit 5 trên Gradle 9.7.1, không sửa tệp ngoài phạm vi (sample-agent.diff và database/init.sql giữ nguyên 100%, không commit .env, build/, .gradle/, node_modules/ hay dist/).
```
