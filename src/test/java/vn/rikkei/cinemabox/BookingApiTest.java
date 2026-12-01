package vn.rikkei.cinemabox;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class BookingApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private long createTestShowtime(long price, int availableSeats) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            var ps = con.prepareStatement(
                    "INSERT INTO showtimes (movie_id, room_id, start_time, price, available_seats) VALUES (1, 1, ?, ?, ?)",
                    new String[]{"id"});
            ps.setTimestamp(1, Timestamp.valueOf(LocalDateTime.of(2026, 12, 20, 20, 0)));
            ps.setLong(2, price);
            ps.setInt(3, availableSeats);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private void cleanupShowtime(long showtimeId) {
        jdbcTemplate.update("DELETE FROM bookings WHERE showtime_id = ?", showtimeId);
        jdbcTemplate.update("DELETE FROM showtimes WHERE id = ?", showtimeId);
    }

    private int getAvailableSeats(long showtimeId) {
        Integer seats = jdbcTemplate.queryForObject(
                "SELECT available_seats FROM showtimes WHERE id = ?", Integer.class, showtimeId);
        return seats != null ? seats : -1;
    }

    private int getConfirmedTicketsSum(long showtimeId) {
        Integer sum = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED'",
                Integer.class, showtimeId);
        return sum != null ? sum : 0;
    }

    private int getBookingsCountWithoutPaymentRef(long showtimeId) {
        Integer cnt = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED' AND (payment_ref IS NULL OR payment_ref = '')",
                Integer.class, showtimeId);
        return cnt != null ? cnt : 0;
    }

    @Test
    void datVeHopLe_standardVaGoldGiam20PhanTram() throws Exception {
        // Dùng giá lẻ 100003 để kiểm tra làm tròn xuống tới đồng khi giảm 20%
        long showtimeId = createTestShowtime(100003L, 10);
        try {
            // Khách id=2 là STANDARD
            mvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "customerId": 2, "showtimeId": %d, "quantity": 2 }
                                    """.formatted(showtimeId)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.customerId").value(2))
                    .andExpect(jsonPath("$.showtimeId").value(showtimeId))
                    .andExpect(jsonPath("$.quantity").value(2))
                    .andExpect(jsonPath("$.totalAmount").value(200006))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.paymentRef").isNotEmpty())
                    .andExpect(jsonPath("$.createdAt").isNotEmpty());

            // Khách id=1 là GOLD: 100003 * 1 * 80 / 100 = 80002 (làm tròn xuống)
            mvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "customerId": 1, "showtimeId": %d, "quantity": 1 }
                                    """.formatted(showtimeId)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.totalAmount").value(80002))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.paymentRef").isNotEmpty());

            assertEquals(7, getAvailableSeats(showtimeId));
            assertEquals(3, getConfirmedTicketsSum(showtimeId));
            assertEquals(0, getBookingsCountWithoutPaymentRef(showtimeId));
        } finally {
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void datVeDungBangSoGheConLai_vuotGheTra409KhongDoiDuLieu() throws Exception {
        long showtimeId = createTestShowtime(100000L, 3);
        try {
            // Vượt số ghế -> 409 NOT_ENOUGH_SEATS, dữ liệu giữ nguyên
            mvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "customerId": 2, "showtimeId": %d, "quantity": 4 }
                                    """.formatted(showtimeId)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

            assertEquals(3, getAvailableSeats(showtimeId));
            assertEquals(0, getConfirmedTicketsSum(showtimeId));

            // Đặt đúng bằng 3 ghế còn lại -> 201 Created
            mvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "customerId": 2, "showtimeId": %d, "quantity": 3 }
                                    """.formatted(showtimeId)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("CONFIRMED"));

            assertEquals(0, getAvailableSeats(showtimeId));
            assertEquals(3, getConfirmedTicketsSum(showtimeId));

            // Hết ghế -> 409 NOT_ENOUGH_SEATS
            mvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "customerId": 2, "showtimeId": %d, "quantity": 1 }
                                    """.formatted(showtimeId)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

            assertEquals(0, getAvailableSeats(showtimeId));
        } finally {
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void duLieuSaiVaKhongTonTai_tra400Va404() throws Exception {
        // quantity ngoài khoảng 1..6 và thiếu trường
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 7 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field",
                        containsInAnyOrder("customerId", "showtimeId", "quantity")));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 1, "showtimeId": 1, "quantity": 0 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        // Khách không tồn tại -> 404
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 99999, "showtimeId": 1, "quantity": 1 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        // Suất chiếu không tồn tại -> 404
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 1, "showtimeId": 99999, "quantity": 1 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void thanhToanBiTuChoi_tra402VaHoanTacDuLieu() throws Exception {
        // Giá 250.000 x 5 vé (STANDARD) = 1.250.000 > 1.000.000 -> FakePaymentGateway từ chối
        long showtimeId = createTestShowtime(250000L, 10);
        try {
            mvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "customerId": 2, "showtimeId": %d, "quantity": 5 }
                                    """.formatted(showtimeId)))
                    .andExpect(status().isPaymentRequired())
                    .andExpect(jsonPath("$.status").value(402))
                    .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

            // Dữ liệu được hoàn tác hoàn toàn: ghế giữ nguyên 10, không có vé nào được lưu
            assertEquals(10, getAvailableSeats(showtimeId));
            Integer totalBookings = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM bookings WHERE showtime_id = ?", Integer.class, showtimeId);
            assertEquals(0, totalBookings);
        } finally {
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void huyVeConfirmed_tra200VaHoanGhe_huyLanHaiTra409_khongTonTaiTra404() throws Exception {
        long showtimeId = createTestShowtime(100000L, 10);
        try {
            MvcResult created = mvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "customerId": 2, "showtimeId": %d, "quantity": 3 }
                                    """.formatted(showtimeId)))
                    .andExpect(status().isCreated())
                    .andReturn();

            JsonNode json = objectMapper.readTree(created.getResponse().getContentAsString());
            long bookingId = json.get("id").asLong();
            assertEquals(7, getAvailableSeats(showtimeId));

            // Hủy lần 1 -> 200 OK, status = CANCELLED, trả lại 3 ghế
            mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(bookingId))
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.quantity").value(3));

            assertEquals(10, getAvailableSeats(showtimeId));

            // Hủy lần 2 -> 409 INVALID_STATE, không cộng thêm ghế
            mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.error").value("INVALID_STATE"));

            assertEquals(10, getAvailableSeats(showtimeId));

            // Vé không tồn tại -> 404 NOT_FOUND
            mvc.perform(post("/api/bookings/999999/cancel"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        } finally {
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void csdlTuChanSoGheAm() {
        long showtimeId = createTestShowtime(100000L, 5);
        try {
            assertThrows(DataAccessException.class, () ->
                    jdbcTemplate.update("UPDATE showtimes SET available_seats = -1 WHERE id = ?", showtimeId));
            assertEquals(5, getAvailableSeats(showtimeId));
        } finally {
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void datVeDongThoiMotSuat_khongBanVuotKhongTuChoiNham() throws Exception {
        final int initialSeats = 5;
        final int totalRequests = 12;
        long showtimeId = createTestShowtime(100000L, initialSeats);

        ExecutorService pool = Executors.newFixedThreadPool(totalRequests);
        CountDownLatch ready = new CountDownLatch(totalRequests);
        CountDownLatch start = new CountDownLatch(1);
        List<Integer> statuses = Collections.synchronizedList(new ArrayList<>());

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < totalRequests; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await(5, TimeUnit.SECONDS);
                        MvcResult res = mvc.perform(post("/api/bookings")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                { "customerId": 2, "showtimeId": %d, "quantity": 1 }
                                                """.formatted(showtimeId)))
                                .andReturn();
                        statuses.add(res.getResponse().getStatus());
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }

            long okCount = statuses.stream().filter(s -> s == 201).count();
            long conflictCount = statuses.stream().filter(s -> s == 409).count();

            assertEquals(initialSeats, okCount);
            assertEquals(totalRequests - initialSeats, conflictCount);
            assertEquals(0, getAvailableSeats(showtimeId));
            assertEquals(initialSeats, getConfirmedTicketsSum(showtimeId));
            assertEquals(0, getBookingsCountWithoutPaymentRef(showtimeId));
        } finally {
            pool.shutdownNow();
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void datVeDongThoiHaiSuat_docLapKhongBanVuot() throws Exception {
        long showtimeA = createTestShowtime(100000L, 4);
        long showtimeB = createTestShowtime(100000L, 3);

        int threadsPerShowtime = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threadsPerShowtime * 2);
        CountDownLatch ready = new CountDownLatch(threadsPerShowtime * 2);
        CountDownLatch start = new CountDownLatch(1);
        List<Integer> statusesA = Collections.synchronizedList(new ArrayList<>());
        List<Integer> statusesB = Collections.synchronizedList(new ArrayList<>());

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threadsPerShowtime; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await(5, TimeUnit.SECONDS);
                        int status = mvc.perform(post("/api/bookings")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                { "customerId": 2, "showtimeId": %d, "quantity": 1 }
                                                """.formatted(showtimeA)))
                                .andReturn().getResponse().getStatus();
                        statusesA.add(status);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }));
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await(5, TimeUnit.SECONDS);
                        int status = mvc.perform(post("/api/bookings")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                { "customerId": 2, "showtimeId": %d, "quantity": 1 }
                                                """.formatted(showtimeB)))
                                .andReturn().getResponse().getStatus();
                        statusesB.add(status);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }

            assertEquals(4, statusesA.stream().filter(s -> s == 201).count());
            assertEquals(4, statusesA.stream().filter(s -> s == 409).count());
            assertEquals(0, getAvailableSeats(showtimeA));
            assertEquals(4, getConfirmedTicketsSum(showtimeA));

            assertEquals(3, statusesB.stream().filter(s -> s == 201).count());
            assertEquals(5, statusesB.stream().filter(s -> s == 409).count());
            assertEquals(0, getAvailableSeats(showtimeB));
            assertEquals(3, getConfirmedTicketsSum(showtimeB));
        } finally {
            pool.shutdownNow();
            cleanupShowtime(showtimeA);
            cleanupShowtime(showtimeB);
        }
    }

    @Test
    void datVeDongThoiLanThanhToanLoi_maTraVeVaDuLieuDung() throws Exception {
        // 10 ghế, giá 250.000:
        // - 3 request hợp lệ (qty=1, tổng 250.000) -> luôn thành công 201 (tổng trừ 3 ghế, còn 7 ghế)
        // - 3 request thanh toán lỗi (qty=5, tổng 1.250.000 > 1.000.000) -> luôn đủ ghế (>= 5) nhưng bị từ chối 402 và hoàn tác
        final int initialSeats = 10;
        long showtimeId = createTestShowtime(250000L, initialSeats);

        int totalThreads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        List<Integer> validStatuses = Collections.synchronizedList(new ArrayList<>());
        List<Integer> failingStatuses = Collections.synchronizedList(new ArrayList<>());

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await(5, TimeUnit.SECONDS);
                        int status = mvc.perform(post("/api/bookings")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                { "customerId": 2, "showtimeId": %d, "quantity": 1 }
                                                """.formatted(showtimeId)))
                                .andReturn().getResponse().getStatus();
                        validStatuses.add(status);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }));
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await(5, TimeUnit.SECONDS);
                        int status = mvc.perform(post("/api/bookings")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                { "customerId": 2, "showtimeId": %d, "quantity": 5 }
                                                """.formatted(showtimeId)))
                                .andReturn().getResponse().getStatus();
                        failingStatuses.add(status);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }

            assertEquals(3, validStatuses.stream().filter(s -> s == 201).count());
            assertEquals(3, failingStatuses.stream().filter(s -> s == 402).count());

            int remaining = getAvailableSeats(showtimeId);
            int sold = getConfirmedTicketsSum(showtimeId);
            assertEquals(7, remaining);
            assertEquals(3, sold);
            assertEquals(initialSeats, remaining + sold);
            assertEquals(0, getBookingsCountWithoutPaymentRef(showtimeId));
        } finally {
            pool.shutdownNow();
            cleanupShowtime(showtimeId);
        }
    }
}
