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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SendEventRemindersTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock MailProvider mailProvider;

    private final Instant startsAt = Instant.parse("2026-11-14T13:00:00Z");
    private final EventId eventId = new EventId("event");
    private InMemoryEventBookings bookings;
    private Event event;
    private EventBooking booking;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(new CollaboratorId("collaborator"));
        event.setStartsAt(startsAt);
        event.setDurationMinutes(120);
        event.setState(EventState.SCHEDULED);
        var collaborator = new Collaborator();
        collaborator.setName("Café des Arts");
        collaborator.setAddress("12 rue Stanislas");
        collaborator.setPostalCode("54000");
        collaborator.setCity("Nancy");
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        when(collaboratorProvider.read(event.getCollaboratorId())).thenReturn(Optional.of(collaborator));
        booking = new EventBooking();
        booking.setId(new EventBookingId("booking"));
        booking.setEventId(eventId);
        booking.setFirstName("Marie");
        booking.setEmail("marie@example.com");
        booking.setState(EventBookingState.CONFIRMED);
        booking.setCreatedAt(startsAt.minus(Duration.ofDays(5)));
        booking.setConfirmedAt(startsAt.minus(Duration.ofDays(5)));
        bookings.write(booking);
    }

    @Test
    void handle_sendsTheReminderOnceWithin24HoursOfTheStart() {
        var now = startsAt.minus(Duration.ofHours(23));

        var result = sendAt(now);
        var again = sendAt(now.plus(Duration.ofMinutes(15)));

        assertEquals(1, result.sent());
        assertEquals(0, again.sent());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("event-booking-reminder", mail.getValue().template());
        assertEquals("marie@example.com", mail.getValue().to());
        assertEquals(now, booking.getReminderEmailSentAt());
    }

    @Test
    void handle_waitsUntil24HoursBeforeTheStart() {
        assertEquals(0, sendAt(startsAt.minus(Duration.ofHours(25))).sent());
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_skipsAStartedSession() {
        assertEquals(0, sendAt(startsAt.plus(Duration.ofMinutes(1))).sent());
    }

    @Test
    void handle_skipsAPlaceConfirmedLessThan24HoursBeforeTheStart() {
        booking.setConfirmedAt(startsAt.minus(Duration.ofHours(10)));

        assertEquals(0, sendAt(startsAt.minus(Duration.ofHours(9))).sent());
    }

    @Test
    void handle_skipsACancelledSession() {
        event.setState(EventState.CANCELLED);

        assertEquals(0, sendAt(startsAt.minus(Duration.ofHours(23))).sent());
    }

    @Test
    void handle_retriesLaterWhenSendingFails() {
        doThrow(new RuntimeException("SMTP")).when(mailProvider).send(any());

        var result = sendAt(startsAt.minus(Duration.ofHours(23)));

        assertEquals(1, result.failed());
        assertNull(booking.getReminderEmailSentAt());
    }

    private SendEventReminders.Result sendAt(Instant now) {
        return new SendEventReminders(bookings, eventProvider, collaboratorProvider, mailProvider,
                Clock.fixed(now, ZoneOffset.UTC), java.net.URI.create("https://eosa.me")).handle();
    }

}
