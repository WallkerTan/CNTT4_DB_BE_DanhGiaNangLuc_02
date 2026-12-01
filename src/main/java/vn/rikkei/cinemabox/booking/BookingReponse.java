package vn.rikkei.cinemabox.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;

public record BookingReponse(
        Long id,
        String customerName,
        String movieTitle,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime startTime,
        Integer quantity,
        Long totalAmount,
        String status) {
    public static BookingReponse from(Booking booking) {
        return new BookingReponse(
                booking.getId(),
                booking.getCustomerName(),
                booking.getMovieTitle(),
                booking.getStartTime(),
                booking.getQuantity(),
                booking.getTotalAmount(),
                booking.getStatus());
    }
}