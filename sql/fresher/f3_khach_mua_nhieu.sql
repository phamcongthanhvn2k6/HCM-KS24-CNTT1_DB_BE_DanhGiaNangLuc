-- F3. Khách mua nhiều vé (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT
    c.full_name,
    c.email,
    SUM(b.quantity) AS tong_ve
FROM customers c
JOIN bookings b ON b.customer_id = c.id
WHERE b.status = 'CONFIRMED'
GROUP BY c.id, c.full_name, c.email
HAVING SUM(b.quantity) >= 6
ORDER BY tong_ve DESC, c.email ASC;
