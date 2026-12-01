package vn.rikkei.cinemabox;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
class Phase1VerificationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private String readSql(String relativePath) throws Exception {
        return Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
    }

    @Test
    @Transactional
    void sql_i1_phimThang11_columnsOrderAndBoundaries() throws Exception {
        String sql = readSql("sql/intern/i1_phim_thang_11.sql");

        jdbcTemplate.update(
                "INSERT INTO movies (title, genre, duration_min, age_rating, release_date) VALUES (?, ?, ?, ?, ?)",
                "Phim 31-10", "DRAMA", 90, "P", LocalDate.of(2026, 10, 31));
        jdbcTemplate.update(
                "INSERT INTO movies (title, genre, duration_min, age_rating, release_date) VALUES (?, ?, ?, ?, ?)",
                "Phim B 01-11", "DRAMA", 90, "P", LocalDate.of(2026, 11, 1));
        jdbcTemplate.update(
                "INSERT INTO movies (title, genre, duration_min, age_rating, release_date) VALUES (?, ?, ?, ?, ?)",
                "Phim A 01-11", "ACTION", 90, "P", LocalDate.of(2026, 11, 1));
        jdbcTemplate.update(
                "INSERT INTO movies (title, genre, duration_min, age_rating, release_date) VALUES (?, ?, ?, ?, ?)",
                "Phim 30-11", "COMEDY", 90, "P", LocalDate.of(2026, 11, 30));

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);
        assertEquals(6, rows.size());

        Set<String> cols = rows.get(0).keySet().stream().map(String::toLowerCase).collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of("title", "genre", "release_date"), cols);

        assertEquals("Phim A 01-11", rows.get(0).get("title"));
        assertEquals("Phim B 01-11", rows.get(1).get("title"));
        assertEquals("Chú Mèo Phi Hành Gia", rows.get(2).get("title"));
        assertEquals("Biệt Đội Sấm Sét", rows.get(3).get("title"));
        assertEquals("Ngôi Nhà Trong Sương", rows.get(4).get("title"));
        assertEquals("Phim 30-11", rows.get(5).get("title"));
    }

    @Test
    @Transactional
    void sql_i2_suatBuoiToi_columnsOrderAndBoundaries() throws Exception {
        String sql = readSql("sql/intern/i2_suat_buoi_toi.sql");

        jdbcTemplate.update(
                "INSERT INTO showtimes (movie_id, room_id, start_time, price, available_seats) VALUES (1, 2, '2026-12-04 17:59:59', 100000, 10)");
        jdbcTemplate.update(
                "INSERT INTO showtimes (movie_id, room_id, start_time, price, available_seats) VALUES (1, 2, '2026-12-04 18:00:00', 100000, 1)");
        jdbcTemplate.update(
                "INSERT INTO showtimes (movie_id, room_id, start_time, price, available_seats) VALUES (1, 1, '2026-12-04 18:00:00', 100000, 5)");
        jdbcTemplate.update(
                "INSERT INTO showtimes (movie_id, room_id, start_time, price, available_seats) VALUES (1, 3, '2026-12-04 18:00:00', 100000, 0)");
        jdbcTemplate.update(
                "INSERT INTO showtimes (movie_id, room_id, start_time, price, available_seats) VALUES (1, 4, '2026-12-06 23:59:59', 100000, 2)");

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);
        Set<String> cols = rows.get(0).keySet().stream().map(String::toLowerCase).collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of("title", "room_name", "start_time", "available_seats"), cols);

        assertEquals(9, rows.size());
        assertEquals("Phòng 1", rows.get(0).get("room_name"));
        assertEquals("Phòng 2", rows.get(1).get("room_name"));
        assertEquals("Phòng IMAX", rows.get(8).get("room_name"));
        for (Map<String, Object> row : rows) {
            assertTrue(((Number) row.get("available_seats")).intValue() >= 1);
        }
    }

    @Test
    @Transactional
    void sql_i3_veKhachGold_columnsAndOrder() throws Exception {
        String sql = readSql("sql/intern/i3_ve_khach_gold.sql");

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);
        assertEquals(6, rows.size());
        Set<String> cols = rows.get(0).keySet().stream().map(String::toLowerCase).collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of("booking_id", "full_name", "title", "total_amount"), cols);

        assertEquals(540000L, ((Number) rows.get(0).get("total_amount")).longValue());
        assertEquals("Vũ Ngọc Hà", rows.get(0).get("full_name"));
        assertEquals(54000L, ((Number) rows.get(5).get("total_amount")).longValue());
    }

    @Test
    void sql_f1_employees_tableAndAllConstraints() throws Exception {
        String sql = readSql("sql/fresher/f1_employees.sql");
        jdbcTemplate.execute("DROP TABLE IF EXISTS employees");
        try {
            jdbcTemplate.execute(sql);

            jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, NULL, ?)",
                    "Nguyễn Nhân Viên", "nv1@cinemabox.vn", "CASHIER", 5000000L);
            Map<String, Object> inserted = jdbcTemplate.queryForMap(
                    "SELECT id, hired_at, room_id FROM employees WHERE email = 'nv1@cinemabox.vn'");
            assertNotNull(inserted.get("id"));
            assertNotNull(inserted.get("hired_at"));
            assertEquals(null, inserted.get("room_id"));

            jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, ?, ?)",
                    "Quản Lý", "ql@cinemabox.vn", "MANAGER", 1L, 4000000L);
            jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, ?, ?)",
                    "Kỹ Thuật", "kt@cinemabox.vn", "TECHNICIAN", 2L, 8000000L);

            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES ('X', 'fk@c.vn', 'CASHIER', 9999, 5000000)"));

            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES ('X', 'role@c.vn', 'ADMIN', 5000000)"));

            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES ('X', 'sal@c.vn', 'CASHIER', 3999999)"));

            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES ('Dup', 'nv1@cinemabox.vn', 'CASHIER', 5000000)"));

            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES (NULL, 'n1@c.vn', 'CASHIER', 5000000)"));
            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES ('N2', NULL, 'CASHIER', 5000000)"));
            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES ('N3', 'n3@c.vn', NULL, 5000000)"));
            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES ('N4', 'n4@c.vn', 'CASHIER', NULL)"));
            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary, hired_at) VALUES ('N5', 'n5@c.vn', 'CASHIER', 5000000, NULL)"));
        } finally {
            jdbcTemplate.execute("DROP TABLE IF EXISTS employees");
        }
    }

    @Test
    @Transactional
    void sql_f2_veTheoTheLoai_allGenresZeroTicketsAndDistinctMovies() throws Exception {
        String sql = readSql("sql/fresher/f2_ve_theo_the_loai.sql");

        jdbcTemplate.update(
                "INSERT INTO movies (title, genre, duration_min, age_rating, release_date) VALUES ('Phim Mới', 'SCIFI', 100, 'P', '2026-12-10')");

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);
        Set<String> cols = rows.get(0).keySet().stream().map(String::toLowerCase).collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of("genre", "so_phim", "so_ve"), cols);

        Map<String, Map<String, Object>> byGenre = new java.util.HashMap<>();
        for (Map<String, Object> r : rows) {
            byGenre.put((String) r.get("genre"), r);
        }

        assertEquals(4L, ((Number) byGenre.get("ACTION").get("so_phim")).longValue());
        assertEquals(23L, ((Number) byGenre.get("ACTION").get("so_ve")).longValue());

        assertEquals(1L, ((Number) byGenre.get("SCIFI").get("so_phim")).longValue());
        assertEquals(0L, ((Number) byGenre.get("SCIFI").get("so_ve")).longValue());

        assertEquals("ACTION", rows.get(0).get("genre"));
        assertEquals("SCIFI", rows.get(rows.size() - 1).get("genre"));
    }

    @Test
    @Transactional
    void sql_f3_khachMuaNhieu_havingAndOrder() throws Exception {
        String sql = readSql("sql/fresher/f3_khach_mua_nhieu.sql");

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);
        Set<String> cols = rows.get(0).keySet().stream().map(String::toLowerCase).collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of("full_name", "email", "tong_ve"), cols);

        assertEquals(3, rows.size());
        assertEquals("binh.tran@example.com", rows.get(0).get("email"));
        assertEquals(8L, ((Number) rows.get(0).get("tong_ve")).longValue());
        assertEquals("duc.hoang@example.com", rows.get(1).get("email"));
        assertEquals(6L, ((Number) rows.get(1).get("tong_ve")).longValue());
        assertEquals("ha.vu@example.com", rows.get(2).get("email"));
        assertEquals(6L, ((Number) rows.get(2).get("tong_ve")).longValue());
    }

    @Test
    @Transactional
    void api_rooms_getById_successZeroShowtimesAndNotFound() throws Exception {
        mvc.perform(get("/api/rooms/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.name").value("Phòng IMAX"))
                .andExpect(jsonPath("$.totalSeats").value(150))
                .andExpect(jsonPath("$.showtimeCount").value(4));

        jdbcTemplate.update("INSERT INTO rooms (name, total_seats) VALUES ('Phòng Trống Test', 50)");
        Long emptyRoomId = jdbcTemplate.queryForObject(
                "SELECT id FROM rooms WHERE name = 'Phòng Trống Test'", Long.class);
        mvc.perform(get("/api/rooms/" + emptyRoomId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Phòng Trống Test"))
                .andExpect(jsonPath("$.totalSeats").value(50))
                .andExpect(jsonPath("$.showtimeCount").value(0));

        mvc.perform(get("/api/rooms/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/rooms/9999"));

        mvc.perform(get("/api/rooms/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    @Transactional
    void api_customers_createGetListAndErrors() throws Exception {
        String createBody = """
                {
                  "fullName": "  Trần Thị Thu  ",
                  "email": "thu.tran.test@example.com"
                }
                """;
        MvcResult createRes = mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.email").value("thu.tran.test@example.com"))
                .andExpect(jsonPath("$.phone").isEmpty())
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createRes.getResponse().getContentAsString());
        long createdId = createdJson.get("id").asLong();

        mvc.perform(get("/api/customers/" + createdId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("thu.tran.test@example.com"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"));

        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        mvc.perform(get("/api/customers/99999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        String invalidBody = """
                {
                  "fullName": "  A  ",
                  "email": "khong-phai-email",
                  "phone": "1234567890",
                  "memberLevel": "VIP"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field",
                        containsInAnyOrder("fullName", "email", "phone", "memberLevel")));

        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ broken json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(8))
                .andExpect(jsonPath("$.totalElements").value(9))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content", hasSize(8)))
                .andExpect(jsonPath("$.content[0].email").value("an.nguyen@example.com"));

        mvc.perform(get("/api/customers?page=1&size=8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].email").value("thu.tran.test@example.com"));

        mvc.perform(get("/api/customers?page=5&size=8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(9));

        mvc.perform(get("/api/customers?page=-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        mvc.perform(get("/api/customers?size=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        mvc.perform(get("/api/customers?size=31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        mvc.perform(get("/api/customers?page=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }
}
