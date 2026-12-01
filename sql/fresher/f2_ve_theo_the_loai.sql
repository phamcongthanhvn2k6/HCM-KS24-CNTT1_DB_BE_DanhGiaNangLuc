-- F2. Số phim và số vé theo thể loại (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT
    m.genre,
    COUNT(DISTINCT m.id) AS so_phim,
    COALESCE(SUM(b.quantity), 0) AS so_ve
FROM movies m
LEFT JOIN showtimes s ON s.movie_id = m.id
LEFT JOIN bookings b ON b.showtime_id = s.id AND b.status = 'CONFIRMED'
GROUP BY m.genre
ORDER BY so_ve DESC, m.genre ASC;
