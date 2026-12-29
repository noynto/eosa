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
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AnnounceEventBookingOpeningsTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock MailProvider mailProvider;

    // Samedi 14 novembre 2026, 14 h 00 à Paris : réservations ouvertes le samedi 7 à 14 h 00.
    private final Instant startsAt = Instant.parse("2026-11-14T13:00:00Z");
    private final Instant opening = Instant.parse("2026-10-31T13:00:00Z");
    private final EventId eventId = new EventId("event");
    private InMemoryEventBookings bookings;
    private InMemoryEventWaitlistEntries waitlist;
    private Event event;
    private EventWaitlistEntry rosa;
    private EventWaitlistEntry lise;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        waitlist = new InMemoryEventWaitlistEntries();
        event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(new CollaboratorId("collaborator"));
        event.setStartsAt(startsAt);
        event.setDurationMinutes(120);
        event.setCapacity(8);
        event.setState(EventState.SCHEDULED);
        var collaborator = new Collaborator();
        collaborator.setName("Café des Arts");
        when(eventProvider.readIds()).thenAnswer(inv -> Stream.of(eventId));
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));
        when(collaboratorProvider.read(event.getCollaboratorId())).thenReturn(Optional.of(collaborator));
        rosa = entry("rosa@example.com", 0);
        lise = entry("lise@example.com", 1);
    }

    @Test
    void handle_warnsEveryWaitingPersonOnceWhenBookingsOpen() {
        var now = opening.plus(Duration.ofSeconds(40));

        int notified = announceAt(now);
        int again = announceAt(now.plus(Duration.ofMinutes(1)));

        assertEquals(2, notified);
        assertEquals(0, again);
        assertEquals(now, event.getOpeningAnnouncedAt());
        assertEquals(now, rosa.getLastNotifiedAt());
        var mails = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider, times(2)).send(mails.capture());
        assertEquals("event-waitlist-booking-open", mails.getValue().template());
        assertEquals("https://eosa.me/events/event", mails.getValue().model().get("eventUrl"));
    }

    @Test
    void handle_waitsForTheOpening() {
        assertEquals(0, announceAt(opening.minus(Duration.ofMinutes(1))));
        assertNull(event.getOpeningAnnouncedAt());
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_skipsACancelledSession() {
        event.setState(EventState.CANCELLED);

        assertEquals(0, announceAt(opening.plus(Duration.ofMinutes(1))));
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_announcesNothingWhenTheSessionIsAlreadyFull() {
        event.setCapacity(1);
        var booking = new EventBooking();
        booking.setId(new EventBookingId("ada"));
        booking.setEventId(eventId);
        booking.setState(EventBookingState.CONFIRMED);
        booking.setCreatedAt(opening);
        bookings.write(booking);

        assertEquals(0, announceAt(opening.plus(Duration.ofMinutes(1))));
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_doesNotResendWhenAnEmailFails() {
        doThrow(new RuntimeException("SMTP")).when(mailProvider)
                .send(org.mockito.ArgumentMatchers.argThat(mail -> mail.to().startsWith("rosa")));

        int notified = announceAt(opening.plus(Duration.ofMinutes(1)));
        int again = announceAt(opening.plus(Duration.ofMinutes(2)));

        assertEquals(1, notified);
        assertEquals(0, again);
        assertNull(rosa.getLastNotifiedAt());
    }

    private int announceAt(Instant now) {
        return new AnnounceEventBookingOpenings(eventProvider, collaboratorProvider, bookings, waitlist,
                mailProvider, Clock.fixed(now, ZoneOffset.UTC), URI.create("https://eosa.me")).handle().notified();
    }

    private EventWaitlistEntry entry(String email, int order) {
        var entry = new EventWaitlistEntry();
        entry.setEventId(eventId);
        entry.setFirstName(email.substring(0, email.indexOf('@')));
        entry.setEmail(email);
        entry.setToken("token-" + email);
        entry.setCreatedAt(opening.minus(Duration.ofDays(2)).plus(Duration.ofMinutes(order)));
        return waitlist.write(entry);
    }

}
