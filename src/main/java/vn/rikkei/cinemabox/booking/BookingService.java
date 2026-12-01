package vn.rikkei.cinemabox.booking;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.rikkei.cinemabox.common.InvalidStateException;
import vn.rikkei.cinemabox.common.NotEnoughSeatsException;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@Service
public class BookingService {

    private static final String STATUS_CONFIRMED = "CONFIRMED";
    private static final String STATUS_CANCELLED = "CANCELLED";
    private static final String MEMBER_GOLD = "GOLD";

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final PaymentGateway paymentGateway;
    private final TransactionTemplate transactionTemplate;
    private final ConcurrentHashMap<Long, ReentrantLock> showtimeLocks = new ConcurrentHashMap<>();

    public BookingService(
            BookingRepository bookingRepository,
            CustomerRepository customerRepository,
            ShowtimeRepository showtimeRepository,
            PaymentGateway paymentGateway,
            TransactionTemplate transactionTemplate) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.paymentGateway = paymentGateway;
        this.transactionTemplate = transactionTemplate;
    }

    public BookingResponse create(CreateBookingRequest req) {
        if (!customerRepository.existsById(req.customerId())) {
            throw new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId());
        }
        if (!showtimeRepository.existsById(req.showtimeId())) {
            throw new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId());
        }

        ReentrantLock lock = showtimeLocks.computeIfAbsent(req.showtimeId(), id -> new ReentrantLock(true));
        lock.lock();
        try {
            return transactionTemplate.execute(status -> createInsideTransaction(req));
        } finally {
            lock.unlock();
        }
    }

    private BookingResponse createInsideTransaction(CreateBookingRequest req) {
        Customer customer = customerRepository.findById(req.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId()));

        Showtime showtime = showtimeRepository.findByIdForUpdate(req.showtimeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId()));

        if (showtime.getAvailableSeats() < req.quantity()) {
            throw new NotEnoughSeatsException(
                    "Suất chiếu id=" + showtime.getId() + " chỉ còn " + showtime.getAvailableSeats() + " ghế trống");
        }

        long totalAmount = calculateTotalAmount(showtime.getPrice(), req.quantity(), customer.getMemberLevel());

        // Trừ ghế trong transaction; nếu thanh toán ném PaymentFailedException thì toàn bộ transaction sẽ rollback.
        showtime.setAvailableSeats(showtime.getAvailableSeats() - req.quantity());
        showtimeRepository.saveAndFlush(showtime);

        String paymentRef = paymentGateway.charge(customer.getId(), totalAmount);

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(req.quantity());
        booking.setTotalAmount(totalAmount);
        booking.setStatus(STATUS_CONFIRMED);
        booking.setPaymentRef(paymentRef);

        Booking saved = bookingRepository.saveAndFlush(booking);
        return BookingResponse.from(saved);
    }

    public BookingResponse cancel(Long bookingId) {
        Long showtimeId = transactionTemplate.execute(status -> bookingRepository.findById(bookingId)
                .map(b -> b.getShowtime().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + bookingId)));

        ReentrantLock lock = showtimeLocks.computeIfAbsent(showtimeId, id -> new ReentrantLock(true));
        lock.lock();
        try {
            return transactionTemplate.execute(status -> cancelInsideTransaction(bookingId, showtimeId));
        } finally {
            lock.unlock();
        }
    }

    private BookingResponse cancelInsideTransaction(Long bookingId, Long showtimeId) {
        Showtime showtime = showtimeRepository.findByIdForUpdate(showtimeId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + showtimeId));

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + bookingId));

        if (!STATUS_CONFIRMED.equals(booking.getStatus())) {
            throw new InvalidStateException(
                    "Không thể hủy vé id=" + bookingId + " vì trạng thái hiện tại là " + booking.getStatus());
        }

        booking.setStatus(STATUS_CANCELLED);
        showtime.setAvailableSeats(showtime.getAvailableSeats() + booking.getQuantity());

        showtimeRepository.saveAndFlush(showtime);
        Booking saved = bookingRepository.saveAndFlush(booking);
        return BookingResponse.from(saved);
    }

    static long calculateTotalAmount(long price, int quantity, String memberLevel) {
        long subtotal = Math.multiplyExact(price, (long) quantity);
        if (MEMBER_GOLD.equals(memberLevel)) {
            return (subtotal * 80L) / 100L;
        }
        return subtotal;
    }
}
