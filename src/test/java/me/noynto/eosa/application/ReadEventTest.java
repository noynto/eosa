package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntry;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReadEventTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final EventId eventId = new EventId("event");
    private final InMemoryEventBookings bookings = new InMemoryEventBookings();
    private final InMemoryEventWaitlistEntries waitlist = new InMemoryEventWaitlistEntries();
    private Event event;
    private Collaborator collaborator;

    @BeforeEach
    void setUp() {
        event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(new CollaboratorId("collaborator"));
        collaborator = new Collaborator();
        collaborator.setName("Café des Arts");
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        when(collaboratorProvider.read(event.getCollaboratorId())).thenReturn(Optional.of(collaborator));
    }

    @Test
    void handle_returnsTheSessionItsCollaboratorItsOccupiedPlacesAndItsWaitlist() {
        booking("confirmed", EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1)));
        booking("awaiting", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(5)));
        booking("stale", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofHours(2)));
        booking("cancelled", EventBookingState.CANCELLED, now.minus(Duration.ofDays(2)));
        waiting("rosa@example.com", null);
        waiting("gone@example.com", now.minus(Duration.ofHours(1)));

        var result = readEvent().handle(new ReadEvent.Command(eventId));

        assertSame(event, result.event());
        assertSame(collaborator, result.collaborator());
        // La demande expirée et la réservation annulée ne comptent pas.
        assertEquals(2, result.occupiedPlaces());
        assertEquals(1, result.waitlistCount());
    }

    @Test
    void handle_returnsWhatIsLeftToPayTheCollaboratorOnceTheEventIsOver() {
        event.setStartsAt(now.minus(Duration.ofDays(1)));
        event.setDurationMinutes(120);
        event.setActivityName("Yoga");
        booking("paid", EventBookingState.CONFIRMED, now.minus(Duration.ofDays(3)));
        var paid = bookings.read(new EventBookingId("paid")).orElseThrow();
        paid.setConfirmedAt(now.minus(Duration.ofDays(3)));
        paid.setSeats(2);
        paid.setUnitActivityAmountCents(1500);

        assertEquals(3000, readEvent().handle(new ReadEvent.Command(eventId)).dueCents());

        event.setStartsAt(now.plus(Duration.ofDays(1)));
        assertEquals(0, readEvent().handle(new ReadEvent.Command(eventId)).dueCents());
    }

    @Test
    void handle_throwsWhenTheSessionDoesNotExist() {
        var unknown = new EventId("unknown");
        when(eventProvider.read(unknown)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> readEvent().handle(new ReadEvent.Command(unknown)));
    }

    @Test
    void handle_requiresASessionId() {
        assertThrows(RuntimeException.class, () -> readEvent().handle(new ReadEvent.Command(null)));
    }

    private ReadEvent readEvent() {
        return new ReadEvent(eventProvider, collaboratorProvider, bookings, waitlist,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    private void booking(String id, EventBookingState state, Instant createdAt) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(id));
        booking.setEventId(eventId);
        booking.setState(state);
        booking.setCreatedAt(createdAt);
        bookings.write(booking);
    }

    private void waiting(String email, Instant removedAt) {
        var entry = new EventWaitlistEntry();
        entry.setEventId(eventId);
        entry.setEmail(email);
        entry.setCreatedAt(now.minus(Duration.ofDays(1)));
        entry.setRemovedAt(removedAt);
        waitlist.write(entry);
    }

}
