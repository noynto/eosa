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
class CancelEventBookingByAdminTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock MailProvider mailProvider;

    private final Instant now = Instant.parse("2026-11-14T10:00:00Z");
    private final EventId eventId = new EventId("event");
    private InMemoryEventBookings bookings;
    private InMemoryEventWaitlistEntries waitlist;
    private Event event;
    private EventBooking booking;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        waitlist = new InMemoryEventWaitlistEntries();
        // Quelques heures avant l'atelier : seule l'administration peut encore annuler.
        event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(new CollaboratorId("collaborator"));
        event.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setCapacity(1);
        event.setState(EventState.SCHEDULED);
        var collaborator = new Collaborator();
        collaborator.setName("Café des Arts");
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        when(collaboratorProvider.read(event.getCollaboratorId())).thenReturn(Optional.of(collaborator));
        booking = new EventBooking();
        booking.setId(new EventBookingId("booking"));
        booking.setEventId(eventId);
        booking.setFirstName("Ada");
        booking.setEmail("ada@example.com");
        booking.setState(EventBookingState.CONFIRMED);
        booking.setCreatedAt(now.minus(Duration.ofDays(3)));
        bookings.write(booking);
    }

    @Test
    void handle_cancelsWithoutDeadlineAndSendsTheEmail() {
        cancelEventBookingByAdmin().handle(new CancelEventBookingByAdmin.Command(eventId, booking.getId()));

        assertEquals(EventBookingState.CANCELLED, booking.getState());
        assertEquals(now, booking.getCancelledAt());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("ada@example.com", mail.getValue().to());
        assertEquals("event-booking-cancellation", mail.getValue().template());
        assertEquals(now, booking.getCancellationEmailSentAt());
    }

    @Test
    void handle_warnsTheWaitingListOfTheFreedPlace() {
        var rosa = waiting("rosa@example.com", "token-rosa");

        cancelEventBookingByAdmin().handle(new CancelEventBookingByAdmin.Command(eventId, booking.getId()));

        var mails = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider, times(2)).send(mails.capture());
        assertEquals("event-waitlist-place-available", mails.getAllValues().get(1).template());
        assertEquals("rosa@example.com", mails.getAllValues().get(1).to());
        assertEquals(now, rosa.getLastNotifiedAt());
    }

    @Test
    void handle_skipsAWaitingPersonWarnedLessThanSixHoursAgo() {
        var recent = waiting("recent@example.com", "token-recent");
        recent.setLastNotifiedAt(now.minus(Duration.ofHours(1)));
        var old = waiting("old@example.com", "token-old");
        old.setLastNotifiedAt(now.minus(Duration.ofHours(7)));

        cancelEventBookingByAdmin().handle(new CancelEventBookingByAdmin.Command(eventId, booking.getId()));

        var mails = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider, times(2)).send(mails.capture());
        assertEquals("old@example.com", mails.getAllValues().get(1).to());
        assertEquals(now.minus(Duration.ofHours(1)), recent.getLastNotifiedAt());
        assertEquals(now, old.getLastNotifiedAt());
    }

    @Test
    void handle_doesNotWarnTheWaitingListOnceTheSessionHasStarted() {
        event.setStartsAt(now.minus(Duration.ofMinutes(5)));
        var rosa = waiting("rosa@example.com", "token-rosa");

        cancelEventBookingByAdmin().handle(new CancelEventBookingByAdmin.Command(eventId, booking.getId()));

        verify(mailProvider, times(1)).send(any());
        assertNull(rosa.getLastNotifiedAt());
    }

    @Test
    void handle_keepsTheCancellationWhenTheEmailDoesNotLeave() {
        doThrow(new RuntimeException("SMTP")).when(mailProvider).send(any());

        cancelEventBookingByAdmin().handle(new CancelEventBookingByAdmin.Command(eventId, booking.getId()));

        assertEquals(EventBookingState.CANCELLED, booking.getState());
        assertNull(booking.getCancellationEmailSentAt());
    }

    @Test
    void handle_refusesABookingOfAnotherSession() {
        assertThrows(RuntimeException.class, () -> cancelEventBookingByAdmin().handle(
                new CancelEventBookingByAdmin.Command(new EventId("other"), booking.getId())));
        assertEquals(EventBookingState.CONFIRMED, booking.getState());
    }

    @Test
    void handle_refusesAnInactiveBooking() {
        booking.setState(EventBookingState.CANCELLED);

        assertThrows(RuntimeException.class, () -> cancelEventBookingByAdmin().handle(
                new CancelEventBookingByAdmin.Command(eventId, booking.getId())));
        verify(mailProvider, never()).send(any());
    }

    private CancelEventBookingByAdmin cancelEventBookingByAdmin() {
        return new CancelEventBookingByAdmin(bookings, eventProvider, collaboratorProvider, waitlist,
                mailProvider, Clock.fixed(now, ZoneOffset.UTC), URI.create("https://eosa.me"));
    }

    private EventWaitlistEntry waiting(String email, String token) {
        var entry = new EventWaitlistEntry();
        entry.setEventId(eventId);
        entry.setFirstName(email.substring(0, email.indexOf('@')));
        entry.setEmail(email);
        entry.setToken(token);
        entry.setCreatedAt(now.minus(Duration.ofDays(1)));
        return waitlist.write(entry);
    }

}
