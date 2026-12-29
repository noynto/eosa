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
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RetryEventEmailsTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock MailProvider mailProvider;

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final EventId eventId = new EventId("event");
    private final InMemoryEventBookings bookings = new InMemoryEventBookings();

    @BeforeEach
    void setUp() {
        var event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(new CollaboratorId("collaborator"));
        event.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setState(EventState.SCHEDULED);
        var collaborator = new Collaborator();
        collaborator.setName("Café des Arts");
        collaborator.setAddress("12 rue des Arts");
        collaborator.setPostalCode("54000");
        collaborator.setCity("Nancy");
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        when(collaboratorProvider.read(event.getCollaboratorId())).thenReturn(Optional.of(collaborator));
    }

    @Test
    void handle_resendsOnlyUnsentRecapsConfirmedMoreThanFiveMinutesAgo() {
        var unsent = confirmed("unsent", now.minus(Duration.ofMinutes(20)), null);
        confirmed("just-confirmed", now.minus(Duration.ofMinutes(2)), null);
        confirmed("already-sent", now.minus(Duration.ofMinutes(20)), now.minus(Duration.ofMinutes(20)));
        var failing = confirmed("failing", now.minus(Duration.ofHours(1)), null);
        doThrow(new RuntimeException("SMTP")).when(mailProvider).send(argThat(mail -> mail.to().equals("failing@example.com")));

        var result = retryEventEmails().handle();

        assertEquals(1, result.sent());
        assertEquals(1, result.failed());
        var mails = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider, times(2)).send(mails.capture());
        // Les plus anciennes réservations d'abord.
        assertEquals(List.of("failing@example.com", "unsent@example.com"), mails.getAllValues().stream().map(Mail::to).toList());
        assertEquals("event-booking-confirmation", mails.getAllValues().getFirst().template());
        assertEquals(now, unsent.getConfirmationEmailSentAt());
        assertNull(failing.getConfirmationEmailSentAt());
    }

    @Test
    void handle_resendsOnlyUnsentCancellationEmailsOlderThanFiveMinutes() {
        var unsent = cancelled("unsent", now.minus(Duration.ofMinutes(20)), null);
        cancelled("just-cancelled", now.minus(Duration.ofMinutes(2)), null);
        cancelled("already-sent", now.minus(Duration.ofMinutes(20)), now.minus(Duration.ofMinutes(20)));

        var result = retryEventEmails().handle();

        assertEquals(1, result.sent());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("unsent@example.com", mail.getValue().to());
        assertEquals("event-booking-cancellation", mail.getValue().template());
        assertEquals(now, unsent.getCancellationEmailSentAt());
    }

    private RetryEventEmails retryEventEmails() {
        return new RetryEventEmails(bookings, eventProvider, collaboratorProvider, mailProvider,
                Clock.fixed(now, ZoneOffset.UTC), URI.create("https://eosa.me"));
    }

    private EventBooking cancelled(String id, Instant cancelledAt, Instant sentAt) {
        var booking = booking(id);
        booking.setState(EventBookingState.CANCELLED);
        booking.setCreatedAt(cancelledAt.minus(Duration.ofDays(1)));
        booking.setCancelledAt(cancelledAt);
        booking.setCancellationEmailSentAt(sentAt);
        return bookings.write(booking);
    }

    private EventBooking confirmed(String id, Instant confirmedAt, Instant sentAt) {
        var booking = booking(id);
        booking.setState(EventBookingState.CONFIRMED);
        booking.setCreatedAt(confirmedAt.minus(Duration.ofMinutes(1)));
        booking.setConfirmedAt(confirmedAt);
        booking.setConfirmationEmailSentAt(sentAt);
        return bookings.write(booking);
    }

    private EventBooking booking(String id) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(id));
        booking.setEventId(eventId);
        booking.setFirstName(id);
        booking.setEmail(id + "@example.com");
        booking.setToken("token-" + id);
        return booking;
    }

}
