-- I2. Suất chiếu buổi tối còn ghế (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT m.title, r.name AS room_name, s.start_time, s.available_seats
FROM showtimes s
JOIN movies m ON m.id = s.movie_id
JOIN rooms r ON r.id = s.room_id
WHERE CAST(s.start_time AS TIME) >= TIME '18:00:00'
  AND CAST(s.start_time AS TIME) <= TIME '23:59:59'
  AND s.available_seats >= 1
ORDER BY s.start_time ASC, r.name ASC;
