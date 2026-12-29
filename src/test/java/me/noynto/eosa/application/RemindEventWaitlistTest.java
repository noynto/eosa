package me.noynto.eosa.application;

import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RemindEventWaitlistTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock MailProvider mailProvider;

    // La session du 28 novembre : ses réservations ont ouvert le 14 novembre.
    private final Instant now = Instant.parse("2026-11-21T12:00:00Z");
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
        event.setCollaboratorId(new CollaboratorId("collaborator"));
        event.setStartsAt(Instant.parse("2026-11-28T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setCapacity(2);
        event.setState(EventState.SCHEDULED);
        var collaborator = new Collaborator();
        collaborator.setName("Café des Arts");
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        when(collaboratorProvider.read(event.getCollaboratorId())).thenReturn(Optional.of(collaborator));
    }

    @Test
    void handle_emailsEveryWaitingPersonAndRecordsTheDate() {
        var rosa = waiting("rosa@example.com");
        var lise = waiting("lise@example.com");
        book("b1");

        var result = remind().handle(new RemindEventWaitlist.Command(eventId));

        assertEquals(2, result.notified());
        assertEquals(0, result.skipped());
        assertEquals(1, result.freePlaces());
        var mails = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider, times(2)).send(mails.capture());
        assertEquals("event-waitlist-reminder", mails.getAllValues().get(0).template());
        assertEquals("il reste une place", mails.getAllValues().get(0).model().get("placesLabel"));
        assertEquals(now, rosa.getLastNotifiedAt());
        assertEquals(now, lise.getLastNotifiedAt());
    }

    @Test
    void handle_skipsAWaitingPersonWarnedLessThanSixHoursAgo() {
        var recent = waiting("recent@example.com");
        recent.setLastNotifiedAt(now.minus(Duration.ofHours(1)));
        var old = waiting("old@example.com");
        old.setLastNotifiedAt(now.minus(Duration.ofHours(7)));

        var result = remind().handle(new RemindEventWaitlist.Command(eventId));

        assertEquals(1, result.notified());
        assertEquals(1, result.skipped());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("old@example.com", mail.getValue().to());
        assertEquals(now.minus(Duration.ofHours(1)), recent.getLastNotifiedAt());
    }

    @Test
    void handle_refusesACompleteSession() {
        waiting("rosa@example.com");
        book("b1");
        book("b2");

        assertThrows(RuntimeException.class, () -> remind().handle(new RemindEventWaitlist.Command(eventId)));
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_refusesACancelledSession() {
        waiting("rosa@example.com");
        event.setState(EventState.CANCELLED);

        assertThrows(RuntimeException.class, () -> remind().handle(new RemindEventWaitlist.Command(eventId)));
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_refusesASessionThatHasStarted() {
        waiting("rosa@example.com");
        event.setStartsAt(now.minus(Duration.ofMinutes(5)));

        assertThrows(RuntimeException.class, () -> remind().handle(new RemindEventWaitlist.Command(eventId)));
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_refusesASessionWhoseBookingsAreNotOpenYet() {
        waiting("rosa@example.com");
        event.setStartsAt(Instant.parse("2026-12-20T13:00:00Z"));

        assertThrows(RuntimeException.class, () -> remind().handle(new RemindEventWaitlist.Command(eventId)));
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_refusesAnUnknownSession() {
        when(eventProvider.read(new EventId("other"))).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> remind().handle(new RemindEventWaitlist.Command(new EventId("other"))));
    }

    @Test
    void handle_doesNotCountNorRecordAnEmailThatDoesNotLeave() {
        var rosa = waiting("rosa@example.com");
        doThrow(new RuntimeException("SMTP")).when(mailProvider).send(any());

        var result = remind().handle(new RemindEventWaitlist.Command(eventId));

        assertEquals(0, result.notified());
        assertNull(rosa.getLastNotifiedAt());
    }

    private RemindEventWaitlist remind() {
        return new RemindEventWaitlist(eventProvider, collaboratorProvider, bookings, waitlist,
                mailProvider, Clock.fixed(now, ZoneOffset.UTC), URI.create("https://eosa.me"));
    }

    private EventWaitlistEntry waiting(String email) {
        var entry = new EventWaitlistEntry();
        entry.setEventId(eventId);
        entry.setFirstName(email.substring(0, email.indexOf('@')));
        entry.setEmail(email);
        entry.setToken("token-" + email);
        entry.setCreatedAt(now.minus(Duration.ofDays(1)));
        return waitlist.write(entry);
    }

    private void book(String id) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(id));
        booking.setEventId(eventId);
        booking.setFirstName("Ada");
        booking.setEmail(id + "@example.com");
        booking.setState(EventBookingState.CONFIRMED);
        booking.setCreatedAt(now.minus(Duration.ofDays(3)));
        bookings.write(booking);
    }

}
