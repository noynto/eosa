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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JoinEventWaitlistTest {

    @Mock EventProvider eventProvider;

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final EventId eventId = new EventId("event");
    private InMemoryEventBookings bookings;
    private InMemoryEventWaitlistEntries waitlist;
    private Event event;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        waitlist = new InMemoryEventWaitlistEntries();
        event = new Event();
        event.setId(eventId);
        event.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setCapacity(1);
        event.setState(EventState.SCHEDULED);
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        booking("ada@example.com", EventBookingState.CONFIRMED);
    }

    @Test
    void handle_addsAWaitingEntryWhenTheSessionIsFull() {
        var entry = joinEventWaitlist().handle(new JoinEventWaitlist.Command(eventId, " Rosa ", "rosa@example.com")).entry();

        assertEquals("Rosa", entry.getFirstName());
        assertTrue(entry.isWaiting());
        assertNotNull(entry.getToken());
        assertEquals(now, entry.getCreatedAt());
    }

    @Test
    void handle_keepsTheExistingEntryForTheSameEmail() {
        var first = joinEventWaitlist().handle(new JoinEventWaitlist.Command(eventId, "Rosa", "rosa@example.com")).entry();

        var second = joinEventWaitlist().handle(new JoinEventWaitlist.Command(eventId, "Rosa", "ROSA@example.com")).entry();

        assertSame(first, second);
        assertEquals(1, waitlist.all().size());
    }

    @Test
    void handle_acceptsAnEntryBeforeTheBookingOpeningEvenWithFreePlaces() {
        // Atelier le 28 novembre : réservations ouvertes le 21, on est le 10.
        event.setStartsAt(Instant.parse("2026-11-28T13:00:00Z"));
        event.setCapacity(8);

        var entry = joinEventWaitlist().handle(new JoinEventWaitlist.Command(eventId, "Rosa", "rosa@example.com")).entry();

        assertTrue(entry.isWaiting());
    }

    @Test
    void handle_refusesAStartedSession() {
        event.setStartsAt(now.minus(Duration.ofMinutes(5)));

        assertThrows(RuntimeException.class, () ->
                joinEventWaitlist().handle(new JoinEventWaitlist.Command(eventId, "Rosa", "rosa@example.com")));
    }

    @Test
    void handle_refusesWhenPlacesAreAvailable() {
        event.setCapacity(2);

        assertThrows(RuntimeException.class, () ->
                joinEventWaitlist().handle(new JoinEventWaitlist.Command(eventId, "Rosa", "rosa@example.com")));
    }

    @Test
    void handle_refusesSomeoneWhoAlreadyHasAPlace() {
        assertThrows(RuntimeException.class, () ->
                joinEventWaitlist().handle(new JoinEventWaitlist.Command(eventId, "Ada", "ada@example.com")));
    }

    @Test
    void handle_refusesAnEmailMarkedAsNoShow() {
        var noShow = booking("rosa@example.com", EventBookingState.NO_SHOW);
        noShow.setEventId(new EventId("an-old-event"));

        assertThrows(RuntimeException.class, () ->
                joinEventWaitlist().handle(new JoinEventWaitlist.Command(eventId, "Rosa", "rosa@example.com")));
    }

    @Test
    void handle_refusesAnInvalidEmail() {
        assertThrows(RuntimeException.class, () ->
                joinEventWaitlist().handle(new JoinEventWaitlist.Command(eventId, "Rosa", "rosa")));
    }

    private JoinEventWaitlist joinEventWaitlist() {
        return new JoinEventWaitlist(eventProvider, bookings, waitlist, Clock.fixed(now, ZoneOffset.UTC));
    }

    private EventBooking booking(String email, EventBookingState state) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(email));
        booking.setEventId(eventId);
        booking.setEmail(email);
        booking.setState(state);
        booking.setCreatedAt(now.minus(Duration.ofDays(1)));
        return bookings.write(booking);
    }

}
