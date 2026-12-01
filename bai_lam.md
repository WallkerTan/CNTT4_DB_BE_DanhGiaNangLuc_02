# Bài làm CinemaBox – Database + Backend

Họ tên: Phạm Nhật Tân
Mã sinh viên: B24DTCN443
Lớp: CNTT4

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm): p1 no ai

- [x] I1 - [x] I2 - [x] I3 - [x] Endpoint GET /api/bookings/{id}
- [x] F1 - [x] F2 - [x] F3 - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Sử dụng khoá bi quan ở mức cơ sở dữ liệu (`@Lock(LockModeType.PESSIMISTIC_WRITE)` trên `ShowtimeRepository.findByIdForUpdate`) kết hợp với `@Transactional` trong `BookingService.createBooking`. Khi nhiều request đồng thời đặt cùng một suất chiếu, các transaction sẽ xếp hàng chờ khoá dòng `showtimes` tương ứng, đọc `available_seats` mới nhất, trừ ghế và commit trước khi request tiếp theo đọc vào; đồng thời các suất chiếu khác nhau không khoá lẫn nhau. Ngoài ra, bảng `showtimes` có thêm `CHECK (available_seats >= 0)` để CSDL tự chặn nếu có sai sót. Đã kiểm chứng bằng test đa luồng `datVeDongThoi_lanThanhToanLoi_khongBanVuotGhe`.

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ luồng `createBooking` nằm trong một `@Transactional`. Hàm `paymentGateway.charge(...)` được gọi trước khi lưu vé, và nếu cổng thanh toán ném `PaymentFailedException` (unchecked `RuntimeException`), Spring tự động rollback toàn bộ transaction, giữ nguyên `available_seats` của suất chiếu và không lưu bản ghi `Booking` nào. `GlobalExceptionHandler` bắt `PaymentFailedException` và trả về HTTP `402` với mã lỗi `PAYMENT_FAILED`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

Lớp `vn.rikkei.cinemabox.BookingAndCustomerTest`:
- `xemChiTietVe_traVe7TruongVa404KhiKhongTonTai`: kiểm tra `GET /api/bookings/{id}` trả đúng 7 trường và `404 NOT_FOUND`.
- `apiKhachHang_taoXemDanhSachValidateVaLoi`: kiểm tra `POST /api/customers` (`201`, mặc định `STANDARD`, `409 CONFLICT` khi trùng email, `400 VALIDATION_FAILED` có `details`, `400 BAD_REQUEST` khi JSON hỏng), `GET /api/customers/{id}`, và `GET /api/customers` phân trang / tham số sai.
- `datVe_thanhToanBiTuChoi_hoanTacDuLieu`: kiểm tra khi `totalAmount > 1.000.000` trả `402 PAYMENT_FAILED`, `available_seats` và số dòng `bookings` không đổi.
- `datVeGoldVaHuyVe_traLaiGhe`: kiểm tra giảm giá 15% cho hạng `GOLD`, `POST /api/bookings/{id}/cancel` trả ghế về suất chiếu và trả `409 INVALID_STATE` nếu huỷ lại.
- `datVeDongThoi_lanThanhToanLoi_khongBanVuotGhe`: chạy 12 luồng đồng thời (10 luồng đặt suất 7 có 8 ghế, 2 luồng đặt suất 14 bị lỗi thanh toán) xác nhận đúng 8 vé `201`, 2 lượt `409`, 2 lượt `402` và ghế không âm.
- `kiemTraTatCaCauLenhSqlChayDungTrenH2`: kiểm tra cả 6 file SQL trong `sql/intern/` và `sql/fresher/` chạy đúng trên H2 chế độ MySQL.

### Nhật ký dùng AI

| #   | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
| --- | ------------------ | ----------- | -------------------------- |
| 1   | Kiểm tra và sửa lỗi các file SQL, DTO và service | Chỉ ra lỗi tên cột, thiếu `JOIN`/`HAVING`/`DISTINCT` trong SQL, lỗi compile ở `BookingReponse` và `BookingService` | Giữ toàn bộ phần sửa SQL và DTO; đổi tên `BookingReponse` thành `BookingDetailResponse` đúng theo đề, kiểm chứng bằng test chạy trực tiếp trên H2 |
| 2   | Thiết kế API khách hàng, xử lý lỗi tập trung và đặt vé đồng thời | Dùng `PESSIMISTIC_WRITE` lock trên `Showtime`, `@Transactional` tự rollback khi `PaymentFailedException`, bổ sung `GlobalExceptionHandler` | Giữ `PESSIMISTIC_WRITE` và thêm `CHECK (available_seats >= 0)` trong `schema.sql`, kiểm chứng bằng test đa luồng `ExecutorService` + `CountDownLatch` |
| 3   | Viết test JUnit 5 cho các tình huống khó | Viết `BookingAndCustomerTest` kiểm tra rollback, đồng thời, huỷ vé, validation | Giữ và chạy `./gradlew.bat test` thấy toàn bộ test xanh |
