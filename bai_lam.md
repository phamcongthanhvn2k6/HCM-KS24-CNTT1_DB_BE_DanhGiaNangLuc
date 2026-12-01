# Bài làm CinemaBox – Database + Backend

Họ tên: Phạm Công Thành
Mã sinh viên: 101095
Lớp: CNTT1

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/rooms/{id}
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có): Đã hoàn thành đầy đủ Mục 4.1 (I1, I2, I3, GET /api/rooms/{id}) và Mục 4.2 (F1, F2, F3, API khách hàng: tạo, xem chi tiết, phân trang, Bean Validation, xử lý lỗi tập trung); đã chạy kiểm thử `./gradlew test` và build `./gradlew bootJar` thành công.

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Kết hợp 3 lớp bảo vệ: (1) khóa theo từng suất chiếu (`ConcurrentHashMap<Long, ReentrantLock>` với chế độ fair) trong `BookingService` để các request vào cùng một suất chiếu tuần tự hóa trước khi lấy kết nối DB, tránh cạn pool HikariCP trong khi các suất chiếu khác vẫn xử lý song song; (2) khóa bi quan ở tầng CSDL (`@Lock(LockModeType.PESSIMISTIC_WRITE)` – `SELECT ... FOR UPDATE` qua `ShowtimeRepository.findByIdForUpdate`) bên trong transaction (`TransactionTemplate`) để đảm bảo đọc/trừ `available_seats` nhất quán; (3) ràng buộc `CHECK (available_seats >= 0)` ngay trong `schema.sql` làm chốt chặn cuối cùng ở CSDL. Cách này đảm bảo không bao giờ bán vượt ghế, không từ chối nhầm khi vẫn còn ghế, và không giữ nhiều kết nối DB bị treo khi nhiều luồng tranh chấp. Đã kiểm chứng bằng các test đồng thời trong `BookingApiTest` (`datVeDongThoiMotSuat_khongBanVuotKhongTuChoiNham`, `datVeDongThoiHaiSuat_docLapKhongBanVuot`, `datVeDongThoiLanThanhToanLoi_maTraVeVaDuLieuDung`) và test `csdlTuChanSoGheAm`.

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ bước kiểm tra ghế, trừ `available_seats` (`saveAndFlush`), gọi `paymentGateway.charge(customerId, totalAmount)` và lưu bản ghi `Booking` được đặt trong cùng một transaction do `TransactionTemplate` quản lý. Khi cổng thanh toán từ chối, `FakePaymentGateway` ném `PaymentFailedException` (là `RuntimeException`), Spring tự động rollback toàn bộ transaction nên lệnh cập nhật trừ ghế bị hoàn tác về nguyên trạng và không có bản ghi `Booking` nào được lưu; đồng thời `GlobalExceptionHandler` bắt `PaymentFailedException` và trả về HTTP `402` với mã lỗi `PAYMENT_FAILED`. Đã kiểm chứng trực tiếp qua test `thanhToanBiTuChoi_tra402VaHoanTacDuLieu` và `datVeDongThoiLanThanhToanLoi_maTraVeVaDuLieuDung`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

- Lớp `BookingApiTest` (`src/test/java/vn/rikkei/cinemabox/BookingApiTest.java`):
  - `datVeHopLe_standardVaGoldGiam20PhanTram`: kiểm tra đặt vé `201`, giảm 20% làm tròn xuống tới đồng cho khách `GOLD`, trừ ghế và lưu `paymentRef`.
  - `datVeDungBangSoGheConLai_vuotGheTra409KhongDoiDuLieu`: kiểm tra đặt vượt ghế trả `409 NOT_ENOUGH_SEATS` không đổi dữ liệu, đặt đúng bằng số ghế còn lại thành công (`available_seats = 0`).
  - `duLieuSaiVaKhongTonTai_tra400Va404`: kiểm tra Bean Validation (`quantity` ngoài `1..6`, thiếu trường -> `400 VALIDATION_FAILED`) và khách/suất chiếu không tồn tại (`404 NOT_FOUND`).
  - `thanhToanBiTuChoi_tra402VaHoanTacDuLieu`: kiểm tra giao dịch vượt 1.000.000 đồng bị từ chối `402 PAYMENT_FAILED`, `available_seats` giữ nguyên và không có vé nào được tạo.
  - `huyVeConfirmed_tra200VaHoanGhe_huyLanHaiTra409_khongTonTaiTra404`: kiểm tra `POST /api/bookings/{id}/cancel` chuyển `CANCELLED` và trả ghế (`200`), hủy lần 2 trả `409 INVALID_STATE`, không tồn tại trả `404 NOT_FOUND`.
  - `csdlTuChanSoGheAm`: kiểm tra ràng buộc `CHECK (available_seats >= 0)` trong `schema.sql` trực tiếp chặn cập nhật ghế âm ở mức CSDL.
  - `datVeDongThoiMotSuat_khongBanVuotKhongTuChoiNham`: 12 luồng đặt cùng lúc vào 1 suất 5 ghế; đúng 5 yêu cầu `201`, 7 yêu cầu `409`, `available_seats = 0`, mọi vé `CONFIRMED` đều có `payment_ref`.
  - `datVeDongThoiHaiSuat_docLapKhongBanVuot`: 16 luồng đặt đồng thời vào 2 suất chiếu khác nhau; không suất nào bán vượt, số ghế khớp tổng vé đã bán.
  - `datVeDongThoiLanThanhToanLoi_maTraVeVaDuLieuDung`: chạy song song request hợp lệ và request vượt hạn mức thanh toán trên cùng một suất; tất cả request hợp lệ nhận `201`, request vượt hạn mức nhận `402`, số ghế còn lại + tổng vé `CONFIRMED` bằng đúng số ghế ban đầu.
- Lớp `Phase1VerificationTest` (`src/test/java/vn/rikkei/cinemabox/Phase1VerificationTest.java`): kiểm tra toàn bộ các tệp SQL I1–I3, F1–F3 (biên ngày, ràng buộc `employees`, `LEFT JOIN`, `HAVING`) và các API `GET /api/rooms/{id}`, `/api/customers`.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Cách chống bán vượt ghế khi nhiều request đặt vé đồng thời và cổng thanh toán mất ~80ms, lẫn request thanh toán lỗi | AI gợi ý 2 phương án: (a) tách 2 transaction giữ ghế trước – thanh toán ngoài transaction – bù ghế khi lỗi; (b) khóa bi quan `SELECT ... FOR UPDATE` kết hợp khóa theo `showtimeId` (`ReentrantLock`) và `TransactionTemplate` | **Bỏ** phương án (a) vì khi request thanh toán lỗi tạm giữ ghế trong 80ms sẽ làm request hợp lệ đến cùng lúc bị từ chối nhầm `409 NOT_ENOUGH_SEATS`. **Giữ** phương án (b) nhưng **sửa** để dùng `TransactionTemplate` thay cho gọi nội bộ `@Transactional` (tránh lỗi self-invocation của Spring AOP) và kiểm tra tồn tại `customer`/`showtime` trước khi tạo lock. Đã kiểm chứng bằng `datVeDongThoiLanThanhToanLoi_maTraVeVaDuLieuDung` (`./gradlew test` xanh). |
| 2 | Cách tính giảm giá 20% cho khách `GOLD` làm tròn xuống tới đồng và tránh sai số dấu phẩy động | AI gợi ý dùng `Math.floor(price * quantity * 0.8)` hoặc phép chia nguyên `(subtotal * 80L) / 100L` | **Bỏ** `double`/`Math.floor` để tránh sai số dấu phẩy động, **giữ** phép tính số nguyên `(Math.multiplyExact(price, quantity) * 80L) / 100L`. Đã kiểm chứng với giá lẻ `100003` trong test `datVeHopLe_standardVaGoldGiam20PhanTram` cho kết quả đúng `80002`. |
| 3 | Thiết kế API hủy vé `POST /api/bookings/{id}/cancel` an toàn khi gọi đồng thời và ràng buộc CSDL chống ghế âm | AI gợi ý thêm `CHECK (available_seats >= 0)` vào bảng `showtimes` trong `schema.sql` và dùng cùng khóa `showtimeId` + `findByIdForUpdate` khi hủy vé | **Giữ** ràng buộc `CHECK` trong `schema.sql` (không đổi tên hay xóa cột có sẵn) và **giữ** cơ chế khóa chung `showtimeLocks` giữa đặt vé và hủy vé để tránh hủy trùng hoàn ghế 2 lần. Đã kiểm chứng qua `csdlTuChanSoGheAm` và `huyVeConfirmed_tra200VaHoanGhe_huyLanHaiTra409_khongTonTaiTra404` (`./gradlew test` xanh). |
