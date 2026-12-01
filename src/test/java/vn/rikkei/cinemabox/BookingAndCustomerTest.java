package vn.rikkei.cinemabox;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookingAndCustomerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void xemChiTietVe_traVe7TruongVa404KhiKhongTonTai() throws Exception {
        mvc.perform(get("/api/bookings/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.customerName").value("Nguyễn Văn An"))
                .andExpect(jsonPath("$.movieTitle").value("Hành Tinh Cát Đỏ"))
                .andExpect(jsonPath("$.startTime").value("2026-12-04T20:30:00"))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(180000))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mvc.perform(get("/api/bookings/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void apiKhachHang_taoXemDanhSachValidateVaLoi() throws Exception {
        String createBody = """
                {
                  "fullName": "Trần Thị Thu",
                  "email": "thu.tran.test@example.com",
                  "phone": "0912345678"
                }
                """;
        MvcResult created = mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andReturn();

        long newId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(get("/api/customers/" + newId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("thu.tran.test@example.com"));

        // Trùng email -> 409 CONFLICT
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Dữ liệu sai -> 400 VALIDATION_FAILED kèm details
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "   ",
                                  "email": "not-an-email",
                                  "phone": "123",
                                  "memberLevel": "VIP"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.length()").value(4));

        // JSON hỏng -> 400 BAD_REQUEST
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        // Phân trang hợp lệ & sai tham số
        mvc.perform(get("/api/customers?page=0&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.content.length()").value(5));

        mvc.perform(get("/api/customers?page=99&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        mvc.perform(get("/api/customers?page=-1&size=25"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void datVe_thanhToanBiTuChoi_hoanTacDuLieu() throws Exception {
        // Suất chiếu 14 có giá 250.000 đ/vé, 40 ghế trống. Đặt 5 vé = 1.250.000 > 1.000.000 -> PAYMENT_FAILED.
        long showtimeId = 14L;
        int seatsBefore = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
        long bookingCountBefore = bookingRepository.count();

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 14, "quantity": 5 }
                                """))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        int seatsAfter = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
        long bookingCountAfter = bookingRepository.count();

        assertEquals(seatsBefore, seatsAfter);
        assertEquals(bookingCountBefore, bookingCountAfter);
    }

    @Test
    void datVeGoldVaHuyVe_traLaiGhe() throws Exception {
        // Suất chiếu 13: giá 85.000, 19 ghế trống. Khách hàng 1 hạng GOLD giảm 15%: 85.000 * 2 * 85 / 100 = 144.500
        long showtimeId = 13L;
        int seatsBefore = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();

        MvcResult res = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 1, "showtimeId": 13, "quantity": 2 }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(144500))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty())
                .andReturn();

        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        long bookingId = json.get("id").asLong();

        assertEquals(seatsBefore - 2, showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats());

        // Huỷ vé -> 200 CANCELLED, hoàn 2 ghế
        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(seatsBefore, showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats());

        // Huỷ lại lần 2 -> 409 INVALID_STATE
        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
    }

    @Test
    void datVeDongThoi_lanThanhToanLoi_khongBanVuotGhe() throws Exception {
        // Suất chiếu 7: giá 90.000, 8 ghế trống.
        // 10 luồng đặt mỗi luồng 1 vé (90.000 <= 1.000.000) -> tối đa 8 thành công (201), 2 hết ghế (409).
        // Kèm 2 luồng đặt suất chiếu 14 với 5 vé (1.250.000 > 1.000.000) -> 402 PAYMENT_FAILED.
        long showtime7 = 7L;
        int seats7Before = showtimeRepository.findById(showtime7).orElseThrow().getAvailableSeats();
        int seats14Before = showtimeRepository.findById(14L).orElseThrow().getAvailableSeats();

        int totalThreads = 12;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < 10; i++) {
            Callable<Integer> task = () -> {
                ready.countDown();
                start.await();
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        { "customerId": 2, "showtimeId": 7, "quantity": 1 }
                                        """))
                        .andReturn().getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }

        for (int i = 0; i < 2; i++) {
            Callable<Integer> task = () -> {
                ready.countDown();
                start.await();
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        { "customerId": 2, "showtimeId": 14, "quantity": 5 }
                                        """))
                        .andReturn().getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }

        ready.await();
        start.countDown();

        int count201 = 0;
        int count409 = 0;
        int count402 = 0;
        for (Future<Integer> f : futures) {
            int code = f.get();
            if (code == 201) count201++;
            else if (code == 409) count409++;
            else if (code == 402) count402++;
        }
        pool.shutdown();

        assertEquals(seats7Before, count201);
        assertEquals(10 - seats7Before, count409);
        assertEquals(2, count402);

        int seats7After = showtimeRepository.findById(showtime7).orElseThrow().getAvailableSeats();
        int seats14After = showtimeRepository.findById(14L).orElseThrow().getAvailableSeats();
        assertEquals(0, seats7After);
        assertEquals(seats14Before, seats14After);
    }

    @Test
    void kiemTraTatCaCauLenhSqlChayDungTrenH2() throws Exception {
        List<Map<String, Object>> i1 = jdbcTemplate.queryForList(Files.readString(Path.of("sql/intern/i1_phim_dai.sql"), StandardCharsets.UTF_8));
        assertTrue(i1.stream().allMatch(r -> ((Number) r.get("duration_min")).intValue() >= 100));

        List<Map<String, Object>> i2 = jdbcTemplate.queryForList(Files.readString(Path.of("sql/intern/i2_suat_theo_gia.sql"), StandardCharsets.UTF_8));
        assertTrue(i2.stream().allMatch(r -> {
            long p = ((Number) r.get("price")).longValue();
            return p >= 90000 && p <= 110000 && r.get("room_name") != null;
        }));

        List<Map<String, Object>> i3 = jdbcTemplate.queryForList(Files.readString(Path.of("sql/intern/i3_ve_da_huy.sql"), StandardCharsets.UTF_8));
        assertEquals(2, i3.size());
        assertNotNull(i3.get(0).get("booking_id"));

        List<Map<String, Object>> f2 = jdbcTemplate.queryForList(Files.readString(Path.of("sql/fresher/f2_doanh_thu_theo_phong.sql"), StandardCharsets.UTF_8));
        assertEquals(4, f2.size());
        assertNotNull(f2.get(0).get("room_name"));

        List<Map<String, Object>> f3 = jdbcTemplate.queryForList(Files.readString(Path.of("sql/fresher/f3_phim_ban_chay.sql"), StandardCharsets.UTF_8));
        assertTrue(f3.stream().allMatch(r -> ((Number) r.get("so_luot_dat")).longValue() >= 2));

        jdbcTemplate.execute("DROP TABLE IF EXISTS promotions");
        jdbcTemplate.execute(Files.readString(Path.of("sql/fresher/f1_promotions.sql"), StandardCharsets.UTF_8));
        jdbcTemplate.update("INSERT INTO promotions (code, discount_percent, movie_id, valid_from, valid_to) VALUES ('TET2026', 20, NULL, '2026-01-01', '2026-01-01')");
        assertThrows(DataAccessException.class, () ->
                jdbcTemplate.update("INSERT INTO promotions (code, discount_percent, movie_id, valid_from, valid_to) VALUES ('BAD', 60, NULL, '2026-01-01', '2026-01-02')"));
        jdbcTemplate.execute("DROP TABLE IF EXISTS promotions");
    }
}
