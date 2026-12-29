package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * Pointage après l'atelier : présente, absente, tout le monde présent.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MarkEventBookingAttendanceTest {

    @Mock EventProvider eventProvider;

    private final Instant startsAt = Instant.parse("2026-11-14T13:00:00Z");
    private final EventId eventId = new EventId("event");
    private InMemoryEventBookings bookings;
    private Event event;
    private EventBooking marie;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        event = new Event();
        event.setId(eventId);
        event.setStartsAt(startsAt);
        event.setDurationMinutes(120);
        event.setState(EventState.SCHEDULED);
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        marie = booking("marie", EventBookingState.CONFIRMED);
    }

    @Test
    void attended_isPossibleFromTheStart() {
        attendedAt(startsAt, marie);

        assertEquals(EventBookingState.ATTENDED, marie.getState());
    }

    @Test
    void attended_isRefusedBeforeTheStart() {
        assertThrows(RuntimeException.class, () -> attendedAt(startsAt.minus(Duration.ofMinutes(1)), marie));
        assertEquals(EventBookingState.CONFIRMED, marie.getState());
    }

    @Test
    void attended_correctsANoShowMarkedByMistake() {
        marie.setState(EventBookingState.NO_SHOW);

        attendedAt(startsAt.plus(Duration.ofHours(3)), marie);

        assertEquals(EventBookingState.ATTENDED, marie.getState());
    }

    @Test
    void attended_isRefusedForACancelledBooking() {
        marie.setState(EventBookingState.CANCELLED);

        assertThrows(RuntimeException.class, () -> attendedAt(startsAt.plus(Duration.ofMinutes(5)), marie));
    }

    @Test
    void noShow_isRefusedDuringTheThirtyMinutesGracePeriod() {
        assertThrows(RuntimeException.class, () -> noShowAt(startsAt.plus(Duration.ofMinutes(29)), marie));
        assertEquals(EventBookingState.CONFIRMED, marie.getState());
    }

    @Test
    void noShow_isPossibleThirtyMinutesAfterTheStart() {
        noShowAt(startsAt.plus(Duration.ofMinutes(30)), marie);

        assertEquals(EventBookingState.NO_SHOW, marie.getState());
    }

    @Test
    void noShow_isRefusedForABookingOfAnotherSession() {
        var other = booking("other", EventBookingState.CONFIRMED);
        other.setEventId(new EventId("other-event"));

        assertThrows(RuntimeException.class, () -> noShowAt(startsAt.plus(Duration.ofHours(1)), other));
    }

    @Test
    void allAttended_marksOnlyTheBookingsNotYetMarked() {
        var absent = booking("absent", EventBookingState.NO_SHOW);
        var cancelled = booking("cancelled", EventBookingState.CANCELLED);

        int marked = new MarkAllEventBookingsAttended(bookings, eventProvider,
                Clock.fixed(startsAt.plus(Duration.ofHours(2)), ZoneOffset.UTC)).handle(new MarkAllEventBookingsAttended.Command(eventId)).marked();

        assertEquals(1, marked);
        assertEquals(EventBookingState.ATTENDED, marie.getState());
        assertEquals(EventBookingState.NO_SHOW, absent.getState());
        assertEquals(EventBookingState.CANCELLED, cancelled.getState());
    }

    @Test
    void allAttended_isRefusedForACancelledSession() {
        event.setState(EventState.CANCELLED);

        assertThrows(RuntimeException.class, () -> new MarkAllEventBookingsAttended(bookings, eventProvider,
                Clock.fixed(startsAt.plus(Duration.ofHours(2)), ZoneOffset.UTC)).handle(new MarkAllEventBookingsAttended.Command(eventId)));
    }

    private void attendedAt(Instant now, EventBooking booking) {
        new MarkEventBookingAttended(bookings, eventProvider, Clock.fixed(now, ZoneOffset.UTC))
                .handle(new MarkEventBookingAttended.Command(eventId, booking.getId()));
    }

    private void noShowAt(Instant now, EventBooking booking) {
        new MarkEventBookingNoShow(bookings, eventProvider, Clock.fixed(now, ZoneOffset.UTC))
                .handle(new MarkEventBookingNoShow.Command(eventId, booking.getId()));
    }

    private EventBooking booking(String id, EventBookingState state) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(id));
        booking.setEventId(eventId);
        booking.setEmail(id + "@example.com");
        booking.setState(state);
        booking.setCreatedAt(startsAt.minus(Duration.ofDays(3)));
        return bookings.write(booking);
    }

}
