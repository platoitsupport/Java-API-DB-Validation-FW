package com.platoit.qa.apidb.model;

import java.time.LocalDate;

public record BookingRow(
        int bookingId,
        int roomId,
        String firstName,
        String lastName,
        boolean depositPaid,
        LocalDate checkin,
        LocalDate checkout
) {
}
