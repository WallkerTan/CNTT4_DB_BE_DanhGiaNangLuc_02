-- F3. Phim bán chạy (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT m.title,
    COALESCE(COUNT(b.id), 0) AS so_luot_dat,
    COALESCE(SUM(b.quantity), 0) AS tong_ve
FROM movies m
LEFT JOIN showtimes s ON m.id = s.movie_id
LEFT JOIN bookings b ON s.id = b.showtime_id AND b.status = 'CONFIRMED'
GROUP BY m.id, m.title
ORDER BY tong_ve DESC, m.title ASC;