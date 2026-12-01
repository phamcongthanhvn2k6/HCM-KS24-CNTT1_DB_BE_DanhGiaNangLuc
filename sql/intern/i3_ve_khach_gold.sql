-- I3. Vé đã xác nhận của khách GOLD (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT b.id AS booking_id, c.full_name, m.title, b.total_amount
FROM bookings b
JOIN customers c ON c.id = b.customer_id
JOIN showtimes s ON s.id = b.showtime_id
JOIN movies m ON m.id = s.movie_id
WHERE b.status = 'CONFIRMED'
  AND c.member_level = 'GOLD'
ORDER BY b.total_amount DESC, b.id ASC;
