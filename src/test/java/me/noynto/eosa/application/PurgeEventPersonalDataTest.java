package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PurgeEventPersonalDataTest {

    @Mock EventProvider eventProvider;

    // Atelier passé : samedi 14 novembre 2026, 14 h 00 – 16 h 00 à Paris.
    private final EventId pastSessionId = new EventId("past");
    private final Instant pastStartsAt = Instant.parse("2026-11-14T13:00:00Z");
    private final Instant pastEndsAt = Instant.parse("2026-11-14T15:00:00Z");
    // Atelier à venir.
    private final EventId upcomingEventId = new EventId("upcoming");
    private InMemoryEventBookings bookings;
    private InMemoryEventWaitlistEntries waitlist;
    private Event upcoming;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        waitlist = new InMemoryEventWaitlistEntries();
        when(eventProvider.read(pastSessionId)).thenReturn(Optional.of(event(pastSessionId, pastStartsAt)));
        upcoming = event(upcomingEventId, Instant.parse("2028-01-10T13:00:00Z"));
        when(eventProvider.read(upcomingEventId)).thenReturn(Optional.of(upcoming));
    }

    @Test
    void handle_deletesBookingsOneYearAfterTheEventIncludingNoShows() {
        booking("attended", pastSessionId, EventBookingState.ATTENDED);
        booking("no-show", pastSessionId, EventBookingState.NO_SHOW);
        booking("future", upcomingEventId, EventBookingState.CONFIRMED);

        // Un an jour pour jour après la fin de l'atelier.
        var result = purgeAt(Instant.parse("2027-11-14T15:00:00Z"));

        assertEquals(2, result.deletedBookings());
        assertEquals(1, bookings.all().size());
        assertEquals("future", bookings.all().getFirst().getId().value());
    }

    @Test
    void handle_anonymizesABookingThatPaidOnlineInsteadOfDeletingIt() {
        var paid = booking("paid", pastSessionId, EventBookingState.ATTENDED);
        paid.setEmail("marie@example.com");
        paid.setFirstName("Marie");
        paid.setLastName("Curie");
        paid.setPhone("0612345678");
        paid.setSeats(2);
        paid.setUnitBookingAmountCents(1000);
        paid.setStripeCheckoutSessionId("cs_paid");
        paid.setConfirmedAt(Instant.parse("2026-10-01T10:00:00Z"));
        booking("free", pastSessionId, EventBookingState.ATTENDED);

        var result = purgeAt(Instant.parse("2027-11-14T15:00:00Z"));
        purgeAt(Instant.parse("2027-11-15T15:00:00Z"));

        assertEquals(1, result.deletedBookings());
        assertEquals(1, result.anonymizedBookings());
        assertEquals(1, bookings.all().size());
        // Plus rien qui identifie la personne, mais les montants et la session Stripe restent.
        assertEquals("Anonyme", paid.getFirstName());
        assertEquals("paid@anonyme.invalid", paid.getEmail());
        assertEquals(null, paid.getPhone());
        assertEquals("anonymized-paid", paid.getToken());
        assertEquals(2000, paid.totalCents());
        assertEquals("cs_paid", paid.getStripeCheckoutSessionId());
    }

    @Test
    void handle_waitsForARefundStillDueBeforeAnonymizing() {
        var paid = booking("paid", pastSessionId, EventBookingState.CANCELLED);
        paid.setUnitBookingAmountCents(1000);
        paid.setConfirmedAt(Instant.parse("2026-10-01T10:00:00Z"));
        paid.requestRefund(Instant.parse("2027-11-14T14:00:00Z"));

        purgeAt(Instant.parse("2027-11-14T15:00:00Z"));

        assertEquals("paid", paid.getId().value());
        assertEquals(false, paid.isAnonymized());
    }

    @Test
    void handle_keepsBookingsDuringTheYearAfterTheEvent() {
        booking("no-show", pastSessionId, EventBookingState.NO_SHOW);

        var result = purgeAt(Instant.parse("2027-11-14T14:59:00Z"));

        assertEquals(0, result.deletedBookings());
        assertEquals(1, bookings.all().size());
    }

    @Test
    void handle_deletesWaitlistEntriesOnceTheEventIsOver() {
        entry("past-waiting", pastSessionId, null);

        var result = purgeAt(pastEndsAt.plus(Duration.ofMinutes(1)));

        assertEquals(1, result.deletedWaitlistEntries());
        assertTrue(waitlist.all().isEmpty());
    }

    @Test
    void handle_deletesWaitlistEntriesThatNoLongerWaitAndThoseOfCancelledSessions() {
        var now = Instant.parse("2027-01-10T10:00:00Z");
        entry("left", upcomingEventId, now.minus(Duration.ofDays(1)));
        entry("waiting", upcomingEventId, null);

        assertEquals(1, purgeAt(now).deletedWaitlistEntries());
        assertEquals("waiting", waitlist.all().getFirst().getFirstName());

        upcoming.setState(EventState.CANCELLED);
        assertEquals(1, purgeAt(now).deletedWaitlistEntries());
        assertTrue(waitlist.all().isEmpty());
    }

    private PurgeEventPersonalData.Result purgeAt(Instant now) {
        return new PurgeEventPersonalData(eventProvider, bookings, waitlist, Clock.fixed(now, ZoneOffset.UTC)).handle();
    }

    private Event event(EventId id, Instant startsAt) {
        var event = new Event();
        event.setId(id);
        event.setStartsAt(startsAt);
        event.setDurationMinutes(120);
        event.setState(EventState.SCHEDULED);
        return event;
    }

    private EventBooking booking(String id, EventId eventId, EventBookingState state) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(id));
        booking.setEventId(eventId);
        booking.setState(state);
        booking.setCreatedAt(pastStartsAt.minus(Duration.ofDays(3)));
        return bookings.write(booking);
    }

    private void entry(String firstName, EventId eventId, Instant removedAt) {
        var entry = new EventWaitlistEntry();
        entry.setEventId(eventId);
        entry.setFirstName(firstName);
        entry.setCreatedAt(pastStartsAt.minus(Duration.ofDays(3)).plus(Duration.ofMinutes(waitlist.all().size())));
        entry.setRemovedAt(removedAt);
        waitlist.write(entry);
    }

}
