package com.platoit.qa.apidb.model;

public record BookingPayload(
        int roomid,
        String firstname,
        String lastname,
        boolean depositpaid,
        BookingDates bookingdates
) {
}
