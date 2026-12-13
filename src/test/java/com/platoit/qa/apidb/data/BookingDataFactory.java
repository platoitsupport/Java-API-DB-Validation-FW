package com.platoit.qa.apidb.data;

import com.platoit.qa.apidb.model.BookingDates;
import com.platoit.qa.apidb.model.BookingPayload;

import java.time.LocalDate;
import java.util.UUID;

public final class BookingDataFactory {

    private BookingDataFactory() {
    }

    public static BookingPayload validBooking(int roomId) {
        if (roomId < 1) {
            throw new IllegalArgumentException("roomId must be a positive integer.");
        }

        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        LocalDate checkin = LocalDate.now().plusDays(60);

        return new BookingPayload(
                roomId,
                "QaGuest" + suffix.substring(0, 4),
                "QaTest" + suffix,
                true,
                new BookingDates(checkin, checkin.plusDays(2))
        );
    }
}
