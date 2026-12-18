# AGENTS.md — ClinicQ Project Conventions

Tài liệu quy ước kỹ thuật bắt buộc cho mọi agent và lập trình viên làm việc trên repository dự án **ClinicQ** (`clinicq-booking`).

---

## 1. Kiến trúc & Ngăn xếp công nghệ (Tech Stack)

- **Backend:** Java 17 (Gradle toolchain `17`), Spring Boot `3.3.5`, Spring Web, Spring Data JPA, MySQL Connector/J (`clinicq-booking/backend/`). Chạy qua Gradle Wrapper (`.\gradlew.bat` trên Windows, `./gradlew` trên macOS/Linux) từ thư mục `clinicq-booking/backend/`.
- **Database:** MySQL 8 (`clinicq_db`). Kết nối và `CLINICQ_TODAY` nạp qua `clinicq-booking/.env` (đọc bởi `spring.config.import=optional:file:../.env[.properties]` trong `application.properties`). Schema tự đồng bộ bảng mới qua `spring.jpa.hibernate.ddl-auto=update`.
- **Frontend:** React 18 + Vite 5 (`clinicq-booking/frontend/`), gọi Backend qua proxy `/api` (cấu hình trong `vite.config.js`). Không cài thêm thư viện ngoài khi không cần thiết.

---

## 2. Phân tách tầng & Quy tắc đặt tên

- **Phân tách tầng bắt buộc ở Backend (`com.clinicq`):**
  - `controller`: Chỉ nhận request, giải nén path/query/body DTO, gọi `Service` và trả HTTP response (`ResponseEntity` hoặc `Map`). Không chứa logic nghiệp vụ hay truy vấn DB trực tiếp.
  - `service`: Xử lý toàn bộ nghiệp vụ, kiểm tra đầu vào, kiểm tra quy tắc trạng thái, tính phí/giảm giá/báo cáo, quản lý transaction (`@Transactional`).
  - `repository`: Interface kế thừa `JpaRepository` chỉ làm nhiệm vụ truy cập dữ liệu.
  - `model`: JPA `@Entity` và `enum`.
  - `dto`: Request/Response POJO thuần, tường minh.
  - `exception`: `ApiException` và `GlobalExceptionHandler`.
- **Quy tắc đặt tên:** Mọi tệp, class, interface, enum, hàm, biến, bảng CSDL và cột mới phải đặt **bằng tiếng Anh có nghĩa**, nhất quán với codebase hiện có (`CamelCase` cho Java/React components, `camelCase` cho biến/hàm/JSON key, `snake_case` cho tên bảng/cột MySQL).

---

## 3. Quy ước API, Dữ liệu & Nghiệp vụ

- **Định dạng lỗi thống nhất:** Mọi lỗi API trả JSON đúng dạng `{"error": "..."}` qua `ApiErrorResponse` và `GlobalExceptionHandler`:
  - `400 Bad Request`: Dữ liệu đầu vào thiếu, sai định dạng, ngoài miền giá trị, hoặc tham số lọc/mã giảm giá không hợp lệ.
  - `404 Not Found`: Không tìm thấy bản ghi (lịch khám hoặc bác sĩ).
  - `409 Conflict`: Vi phạm trạng thái hiện tại, ngày đã qua, giới hạn số lần đổi lịch, trùng khung giờ, hoặc quy tắc nghiệp vụ (bao gồm trễ quá 15 phút khi check-in).
- **Ngày nghiệp vụ (`TODAY`):** Luôn lấy qua `AppointmentService.getToday()` (đọc từ `CLINICQ_TODAY` / `clinicq.today`). **Cấm** dùng `LocalDate.now()` hoặc gán cứng ngày `2026-12-23` trong code nghiệp vụ. **Không sửa** `CLINICQ_TODAY` trong `.env`.
- **Không hardcode dữ liệu mẫu:** Cấm viết cứng `id`, tên bác sĩ/bệnh nhân, ngày, giờ hay số tiền từ `init.sql` trong code xử lý nghiệp vụ hoặc truy vấn. Mã phải chạy đúng trên mọi bộ dữ liệu khác có cùng cấu trúc bảng.
- **Tính tiền VND:** Mọi số tiền là số nguyên VND (`int` hoặc `long`). Quy tắc làm tròn đến nghìn đồng: phần lẻ `>= 500` làm tròn lên, `< 500` bỏ; ưu tiên phép tính số nguyên (`(scaled + 50_000L) / 100_000L * 1000L`) để tránh sai số dấu phẩy động.
- **JPA / Lazy Loading:** `spring.jpa.open-in-view=false` đang bật; không để Jackson serialize trực tiếp các quan hệ `FetchType.LAZY` (dùng `@JsonIgnore` hoặc trả DTO/field rõ ràng).
- **Khớp nối toàn stack:** Mọi chức năng mới phải hoạt động xuyên suốt **Backend + MySQL + React** (không làm API mồ côi hoặc UI mock giả).

---

## 4. Bảo toàn mã gốc & Tệp cấm sửa / cấm đọc

- **Giữ nguyên tệp mẫu và dữ liệu gốc:**
  - Không sửa `sample-agent.diff`.
  - Không sửa `clinicq-booking/database/init.sql`.
  - Không sửa `CLINICQ_TODAY` trong `clinicq-booking/.env`.
- **Không làm hỏng chức năng có sẵn:** `GET /api/health`, `GET /api/doctors`, `GET /api/appointments` (mặc định và lọc `status`), `POST /api/appointments` (đặt lịch, lấy phí bác sĩ, chặn trùng slot) và giao diện đặt lịch/lọc trạng thái hiện có phải tiếp tục hoạt động đúng.
- **Bảo mật & Bí mật:** Không đọc, in ra log, chép vào tài liệu/commit bất kỳ mật khẩu hay biến môi trường thật nào từ `clinicq-booking/.env`.

---

## 5. Kỷ luật kiểm chứng & Git

- **Kiểm chứng thực tế sau mỗi bước:**
  - Backend: chạy `.\gradlew.bat test` (hoặc `./gradlew test`) và kiểm tra API thật bằng `curl.exe` / HTTP client trên Backend đang nối MySQL thật.
  - Frontend: chạy `npm run build` trong `clinicq-booking/frontend/` phải thành công không lỗi, và kiểm tra thao tác trên trình duyệt không lỗi đỏ Console, tải lại trang dữ liệu vẫn còn.
  - Chỉ báo cáo kết quả đã trực tiếp quan sát được từ lệnh vừa chạy; không bịa hay sao chép kết quả giả.
- **Quy tắc Git:**
  - Commit đầu tiên là starter-kit nguyên bản. Commit gọn theo từng bước tiến độ.
  - **Cấm commit:** `.env`, `build/`, `.gradle/`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`, tệp log hoặc IDE config.
  - Kiểm tra `git status` và `git diff --stat` sạch trước khi kết thúc; **không tự ý `git push` lên GitHub** nếu người dùng chưa yêu cầu.
