package com.platoit.qa.apidb;

import com.platoit.qa.apidb.api.BookingApiClient;
import com.platoit.qa.apidb.config.FrameworkConfig;
import com.platoit.qa.apidb.data.BookingDataFactory;
import com.platoit.qa.apidb.db.BookingRepository;
import com.platoit.qa.apidb.model.BookingDates;
import com.platoit.qa.apidb.model.BookingPayload;
import com.platoit.qa.apidb.model.BookingRow;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.restassured.response.Response;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Epic("Java API and Database Validation")
@Feature("Restful Booker Booking API")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BookingApiDatabaseIT {

    private static final String CREATED_BOOKING_SCHEMA = "schemas/created-booking.schema.json";

    private final List<Integer> createdBookingIds = new ArrayList<>();
    private FrameworkConfig config;
    private BookingApiClient api;
    private BookingRepository bookings;

    @BeforeAll
    void connectToLocalApplication() throws SQLException {
        config = FrameworkConfig.fromEnvironment();
        api = new BookingApiClient(config);
        bookings = new BookingRepository(config);

        Response health = api.health();
        assertEquals(
                200,
                health.statusCode(),
                "Restful Booker must be running with the booking API and H2 TCP server enabled."
        );
        bookings.verifyReady();
    }

    @AfterEach
    void removeTestBookings() throws SQLException {
        for (int bookingId : createdBookingIds) {
            bookings.deleteById(bookingId);
        }
        createdBookingIds.clear();
    }

    @AfterAll
    void closeDatabasePool() {
        if (bookings != null) {
            bookings.close();
        }
    }

    @ParameterizedTest(name = "Room {0}: API-created booking is persisted in H2")
    @ValueSource(ints = {1, 2})
    @DisplayName("Create a booking and verify its persisted database row")
    @Story("API writes are persisted")
    void createdBookingMatchesDatabaseState(int roomId) throws SQLException {
        BookingPayload payload = BookingDataFactory.validBooking(roomId);

        Response response = api.createBooking(payload);
        response.then()
                .statusCode(201)
                .body(matchesJsonSchemaInClasspath(CREATED_BOOKING_SCHEMA));

        int bookingId = response.jsonPath().getInt("bookingid");
        createdBookingIds.add(bookingId);
        assertTrue(bookingId > 0, "The API must return the generated booking identifier.");

        Optional<BookingRow> persisted = bookings.findById(bookingId);
        assertTrue(persisted.isPresent(), "The API-created booking must exist in H2.");
        assertBookingMatches(payload, persisted.orElseThrow());
    }

    @Test
    @DisplayName("Reject an invalid booking without inserting a database row")
    @Story("Request validation protects database state")
    void invalidBookingIsNotPersisted() throws SQLException {
        BookingPayload valid = BookingDataFactory.validBooking(1);
        BookingPayload invalid = new BookingPayload(
                valid.roomid(),
                "",
                valid.lastname(),
                valid.depositpaid(),
                valid.bookingdates()
        );

        Response response = api.createBooking(invalid);

        assertEquals(400, response.statusCode(), "A blank first name must be rejected.");
        assertEquals(
                0,
                bookings.countByLastName(valid.lastname()),
                "A rejected API request must not create a database row."
        );
    }

    @Test
    @DisplayName("Reject overlapping reservations without persisting the rejected booking")
    @Story("Booking conflicts preserve database integrity")
    void overlappingBookingIsNotPersisted() throws SQLException {
        BookingPayload first = BookingDataFactory.validBooking(1);
        Response firstResponse = api.createBooking(first);
        firstResponse.then()
                .statusCode(201)
                .body(matchesJsonSchemaInClasspath(CREATED_BOOKING_SCHEMA));
        createdBookingIds.add(firstResponse.jsonPath().getInt("bookingid"));

        BookingPayload candidate = BookingDataFactory.validBooking(1);
        BookingPayload overlapping = new BookingPayload(
                candidate.roomid(),
                candidate.firstname(),
                candidate.lastname(),
                candidate.depositpaid(),
                new BookingDates(first.bookingdates().checkin(), first.bookingdates().checkout())
        );

        Response conflictResponse = api.createBooking(overlapping);

        assertEquals(409, conflictResponse.statusCode(), "Overlapping dates for the same room must conflict.");
        assertEquals(
                0,
                bookings.countByLastName(overlapping.lastname()),
                "A conflicting request must not be persisted."
        );
        BookingRow firstRow = bookings.findById(firstResponse.jsonPath().getInt("bookingid"))
                .orElseThrow(() -> new AssertionError("The original booking should remain in the database."));
        assertEquals(first.lastname(), firstRow.lastName());
    }

    private static void assertBookingMatches(BookingPayload expected, BookingRow actual) {
        assertEquals(expected.roomid(), actual.roomId());
        assertEquals(expected.firstname(), actual.firstName());
        assertEquals(expected.lastname(), actual.lastName());
        assertEquals(expected.depositpaid(), actual.depositPaid());
        assertEquals(expected.bookingdates().checkin(), actual.checkin());
        assertEquals(expected.bookingdates().checkout(), actual.checkout());
    }
}
