package me.noynto.eosa.application;

import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntry;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import java.net.URI;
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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CancelEventTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock MailProvider mailProvider;

    private final Instant now = Instant.parse("2026-11-01T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final EventId eventId = new EventId("event");
    private final CollaboratorId collaboratorId = new CollaboratorId("collaborator");
    private InMemoryEventBookings bookings;
    private InMemoryEventWaitlistEntries waitlist;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        waitlist = new InMemoryEventWaitlistEntries();
        var collaborator = new Collaborator();
        collaborator.setId(collaboratorId);
        collaborator.setName("Café des Arts");
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
    }

    @Test
    void handle_closesTheWaitlistAndWarnsEachWaitingPerson() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(eventStartingAt("2026-11-14T13:00:00Z")));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));
        var entry = new EventWaitlistEntry();
        entry.setEventId(eventId);
        entry.setFirstName("Rosa");
        entry.setEmail("rosa@example.com");
        entry.setCreatedAt(now.minus(Duration.ofDays(1)));
        waitlist.write(entry);

        cancelEvent().handle(new CancelEvent.Command(eventId));

        assertEquals(now, entry.getRemovedAt());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("rosa@example.com", mail.getValue().to());
        assertEquals(true, mail.getValue().model().get("waitlisted"));
    }

    @Test
    void handle_cancelsUpcomingSession() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(eventStartingAt("2026-11-14T13:00:00Z")));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        Event result = cancelEvent().handle(new CancelEvent.Command(eventId)).event();

        assertEquals(EventState.CANCELLED, result.getState());
        assertEquals(now, result.getCancelledAt());
    }

    @Test
    void handle_cancelsActiveBookingsAndWarnsEachParticipant() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(eventStartingAt("2026-11-14T13:00:00Z")));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));
        var confirmed = booking("confirmed", EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1)));
        var awaiting = booking("awaiting", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(5)));
        var stale = booking("stale", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofHours(2)));
        var expired = booking("expired", EventBookingState.EXPIRED, now.minus(Duration.ofDays(2)));
        // Un e-mail qui échoue ne doit pas empêcher d'annuler et de prévenir les autres.
        doThrow(new RuntimeException("SMTP")).when(mailProvider).send(argThat(mail -> mail.to().equals("confirmed@example.com")));

        cancelEvent().handle(new CancelEvent.Command(eventId));

        assertEquals(EventBookingState.CANCELLED, confirmed.getState());
        assertEquals(EventBookingState.CANCELLED, awaiting.getState());
        assertEquals(now, awaiting.getCancelledAt());
        assertEquals(EventBookingState.PENDING_PAYMENT, stale.getState());
        assertEquals(EventBookingState.EXPIRED, expired.getState());
        var mails = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider, times(2)).send(mails.capture());
        assertEquals(List.of("confirmed@example.com", "awaiting@example.com"), mails.getAllValues().stream().map(Mail::to).toList());
        assertEquals(true, mails.getAllValues().getFirst().model().get("eventCancelled"));
        assertNull(confirmed.getCancellationEmailSentAt());
        assertEquals(now, awaiting.getCancellationEmailSentAt());
    }

    @Test
    void handle_refusesAlreadyCancelledSession() {
        var event = eventStartingAt("2026-11-14T13:00:00Z");
        event.setState(EventState.CANCELLED);
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));

        assertThrows(RuntimeException.class, () -> cancelEvent().handle(new CancelEvent.Command(eventId)));
        verify(eventProvider, never()).write(any());
    }

    @Test
    void handle_refusesStartedSession() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(eventStartingAt("2026-11-01T09:30:00Z")));

        assertThrows(RuntimeException.class, () -> cancelEvent().handle(new CancelEvent.Command(eventId)));
        verify(eventProvider, never()).write(any());
    }

    @Test
    void handle_throwsWhenSessionNotFound() {
        when(eventProvider.read(eventId)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> cancelEvent().handle(new CancelEvent.Command(eventId)));
    }

    private CancelEvent cancelEvent() {
        return new CancelEvent(eventProvider, collaboratorProvider, bookings, waitlist,
                mailProvider, clock, URI.create("https://eosa.me"));
    }

    private Event eventStartingAt(String instant) {
        var event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(collaboratorId);
        event.setStartsAt(Instant.parse(instant));
        event.setDurationMinutes(120);
        event.setState(EventState.SCHEDULED);
        return event;
    }

    private EventBooking booking(String id, EventBookingState state, Instant createdAt) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(id));
        booking.setEventId(eventId);
        booking.setFirstName(id);
        booking.setEmail(id + "@example.com");
        booking.setState(state);
        booking.setCreatedAt(createdAt);
        return bookings.write(booking);
    }

}
