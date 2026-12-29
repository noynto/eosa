package me.noynto.eosa.service;

import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EventPlacesTest {

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");

    @Test
    void occupied_countsTheBookingsThatHoldAPlace() {
        var bookings = List.of(
                booking(EventBookingState.CONFIRMED, now.minus(Duration.ofDays(2))),
                booking(EventBookingState.ATTENDED, now.minus(Duration.ofDays(2))),
                booking(EventBookingState.NO_SHOW, now.minus(Duration.ofDays(2))),
                booking(EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(10))),
                booking(EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(40))),
                booking(EventBookingState.CANCELLED, now.minus(Duration.ofDays(2))),
                booking(EventBookingState.EXPIRED, now.minus(Duration.ofDays(2)))
        );

        // Seule la demande encore dans son délai de confirmation compte, avec les trois réservations confirmées.
        assertEquals(4, EventPlaces.occupied(bookings, now));
    }

    @Test
    void free_subtractsTheOccupiedPlacesFromTheCapacity() {
        var bookings = List.of(booking(EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1))));

        assertEquals(1, EventPlaces.free(eventOfCapacity(2), bookings, now));
    }

    @Test
    void free_neverGoesBelowZero() {
        var bookings = List.of(
                booking(EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1))),
                booking(EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1)))
        );

        assertEquals(0, EventPlaces.free(eventOfCapacity(1), bookings, now));
    }

    @Test
    void occupied_countsEverySeatOfAReservation() {
        var group = booking(EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1)));
        group.setSeats(3);
        var cancelledGroup = booking(EventBookingState.CANCELLED, now.minus(Duration.ofDays(1)));
        cancelledGroup.setSeats(4);

        assertEquals(3, EventPlaces.occupied(List.of(group, cancelledGroup), now));
        assertEquals(1, EventPlaces.free(eventOfCapacity(4), List.of(group, cancelledGroup), now));
    }

    private static EventBooking booking(EventBookingState state, Instant createdAt) {
        var booking = new EventBooking();
        booking.setState(state);
        booking.setCreatedAt(createdAt);
        return booking;
    }

    private static Event eventOfCapacity(int capacity) {
        var event = new Event();
        event.setCapacity(capacity);
        return event;
    }

}
