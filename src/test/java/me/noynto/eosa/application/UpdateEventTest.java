package me.noynto.eosa.application;

import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UpdateEventTest {

    @Mock CollaboratorProvider collaboratorProvider;
    @Mock EventProvider eventProvider;
    @Mock EventBookingProvider eventBookingProvider;
    @Mock MailProvider mailProvider;

    private final InMemoryEventWaitlistEntries waitlist = new InMemoryEventWaitlistEntries();

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-01T10:00:00Z"), ZoneOffset.UTC);
    private final EventId eventId = new EventId("event");
    private final CollaboratorId collaboratorId = new CollaboratorId("collaborator");
    private final CollaboratorId otherCollaboratorId = new CollaboratorId("other-collaborator");
    // 14 novembre 2026, 14 h 00 à Paris.
    private final LocalDateTime startsAt = LocalDateTime.of(2026, 11, 14, 14, 0);

    @Test
    void handle_updatesEverythingWhenNoPlaceIsBooked() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(otherCollaboratorId)).thenReturn(Optional.of(collaborator(otherCollaboratorId, false)));
        bookedPlaces(0);
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        Event result = updateEvent().handle(new UpdateEvent.Command(
                eventId, otherCollaboratorId, LocalDateTime.of(2026, 11, 21, 10, 30), 90, 12, null, null, null, null, null, 72
        )).event();

        assertEquals(otherCollaboratorId, result.getCollaboratorId());
        assertEquals(Instant.parse("2026-11-21T09:30:00Z"), result.getStartsAt());
        assertEquals(90, result.getDurationMinutes());
        assertEquals(12, result.getCapacity());
        // Les réservations n'ouvrent que le 14 novembre pour une session du 21 : personne à prévenir.
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_warnsTheWaitingListWhenPlacesAreAddedToABookableSession() {
        var now = Instant.parse("2026-11-10T10:00:00Z");
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(collaboratorId, false)));
        bookedPlaces(3);
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));
        var rosa = new EventWaitlistEntry();
        rosa.setEventId(eventId);
        rosa.setFirstName("Rosa");
        rosa.setEmail("rosa@example.com");
        rosa.setToken("token-rosa");
        rosa.setCreatedAt(now.minus(Duration.ofDays(1)));
        waitlist.write(rosa);

        // 8 → 12 places : la liste d'attente est prévenue.
        updateEvent(Clock.fixed(now, ZoneOffset.UTC)).handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 12, null, null, null, null, null, 72
        ));

        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("rosa@example.com", mail.getValue().to());
        assertEquals("event-waitlist-place-available", mail.getValue().template());
        assertEquals(now, rosa.getLastNotifiedAt());
    }

    @Test
    void handle_doesNotWarnAWaitingPersonWarnedLessThanSixHoursAgo() {
        var now = Instant.parse("2026-11-10T10:00:00Z");
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(collaboratorId, false)));
        bookedPlaces(3);
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));
        var rosa = new EventWaitlistEntry();
        rosa.setEventId(eventId);
        rosa.setFirstName("Rosa");
        rosa.setEmail("rosa@example.com");
        rosa.setToken("token-rosa");
        rosa.setCreatedAt(now.minus(Duration.ofDays(1)));
        rosa.setLastNotifiedAt(now.minus(Duration.ofHours(1)));
        waitlist.write(rosa);

        updateEvent(Clock.fixed(now, ZoneOffset.UTC)).handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 12, null, null, null, null, null, 72
        ));

        verify(mailProvider, never()).send(any());
        assertEquals(now.minus(Duration.ofHours(1)), rosa.getLastNotifiedAt());
    }

    @Test
    void handle_warnsNobodyWhenTheNewCapacityIsAlreadyFull() {
        var now = Instant.parse("2026-11-10T10:00:00Z");
        var event = scheduledSession();
        event.setCapacity(3);
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        bookedPlaces(4);
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        updateEvent(Clock.fixed(now, ZoneOffset.UTC)).handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 4, null, null, null, null, null, 72
        ));

        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_allowsCapacityChangeWithoutEmailWhenPlacesAreBooked() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        bookedPlaces(3);
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 3, null, null, null, null, null, 72
        ));

        assertEquals(3, result.event().getCapacity());
        assertEquals(0, result.notified());
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_warnsEveryActiveBookingWhenTheStartChanges() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(collaboratorId, false)));
        bookedPlaces(3);
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt.plusDays(1), 120, 8, null, null, null, null, null, 72
        ));

        assertEquals(Instant.parse("2026-11-15T13:00:00Z"), result.event().getStartsAt());
        assertEquals(3, result.notified());
        assertEquals(0, result.failed());
        var mails = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider, times(3)).send(mails.capture());
        assertEquals("event-booking-rescheduled", mails.getAllValues().getFirst().template());
    }

    @Test
    void handle_warnsActiveBookingsWhenOnlyTheDurationChanges() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(collaboratorId, false)));
        bookedPlaces(2);
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 150, 8, null, null, null, null, null, 72
        ));

        assertEquals(2, result.notified());
    }

    @Test
    void handle_keepsGoingAndCountsFailuresWhenAnEmailDoesNotLeave() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(collaboratorId, false)));
        bookedPlaces(2);
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new RuntimeException("SMTP")).doNothing().when(mailProvider).send(any());

        var result = updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt.plusDays(1), 120, 8, null, null, null, null, null, 72
        ));

        assertEquals(1, result.notified());
        assertEquals(1, result.failed());
    }

    @Test
    void handle_doesNotWarnBookingsThatAreNotActive() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(collaboratorId, false)));
        var confirmed = new EventBooking();
        confirmed.setId(new EventBookingId("confirmed"));
        confirmed.setState(EventBookingState.CONFIRMED);
        var noShow = new EventBooking();
        noShow.setId(new EventBookingId("no-show"));
        noShow.setState(EventBookingState.NO_SHOW);
        when(eventBookingProvider.readIds(eq(eventId), any(), isNull(), isNull()))
                .thenReturn(Stream.of(confirmed.getId(), noShow.getId()));
        when(eventBookingProvider.read(confirmed.getId())).thenReturn(Optional.of(confirmed));
        when(eventBookingProvider.read(noShow.getId())).thenReturn(Optional.of(noShow));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt.plusDays(1), 120, 8, null, null, null, null, null, 72
        ));

        assertEquals(1, result.notified());
    }

    @Test
    void handle_refusesCollaboratorChangeWhenPlacesAreBooked() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(otherCollaboratorId)).thenReturn(Optional.of(collaborator(otherCollaboratorId, false)));
        bookedPlaces(1);

        assertThrows(RuntimeException.class, () -> updateEvent().handle(new UpdateEvent.Command(
                eventId, otherCollaboratorId, startsAt, 120, 8, null, null, null, null, null, 72
        )));
        verify(eventProvider, never()).write(any());
    }

    @Test
    void handle_refusesBookingOnTheCollaboratorSiteWhenPlacesAreBooked() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        bookedPlaces(1);

        assertThrows(RuntimeException.class, () -> updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 8, "https://cafe.example/atelier", null, null, null, null, 72
        )));
        verify(eventProvider, never()).write(any());
    }

    @Test
    void handle_savesTheCollaboratorBookingLinkWhenNoPlaceIsBooked() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        bookedPlaces(0);

        Event result = updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 8, "  https://cafe.example/atelier  ", null, null, null, null, 72
        )).event();

        assertEquals("https://cafe.example/atelier", result.getExternalBookingUrl());
        assertTrue(result.isBookedElsewhere());
    }

    @Test
    void handle_refusesCapacityBelowBookedPlaces() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        bookedPlaces(5);

        assertThrows(RuntimeException.class, () -> updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 4, null, null, null, null, null, 72
        )));
        verify(eventProvider, never()).write(any());
    }

    @Test
    void handle_refusesArchivedCollaborator() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(otherCollaboratorId)).thenReturn(Optional.of(collaborator(otherCollaboratorId, true)));

        assertThrows(RuntimeException.class, () -> updateEvent().handle(new UpdateEvent.Command(
                eventId, otherCollaboratorId, startsAt, 120, 8, null, null, null, null, null, 72
        )));
    }

    @Test
    void handle_refusesNewStartInThePast() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));

        assertThrows(RuntimeException.class, () -> updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, LocalDateTime.of(2026, 10, 30, 14, 0), 120, 8, null, null, null, null, null, 72
        )));
    }

    @Test
    void handle_refusesCancelledSession() {
        var event = scheduledSession();
        event.setState(EventState.CANCELLED);
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));

        assertThrows(RuntimeException.class, () -> updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 8, null, null, null, null, null, 72
        )));
    }

    @Test
    void handle_refusesStartedSession() {
        var event = scheduledSession();
        event.setStartsAt(Instant.parse("2026-11-01T09:00:00Z"));
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));

        assertThrows(RuntimeException.class, () -> updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 8, null, null, null, null, null, 72
        )));
    }

    @Test
    void handle_refusesToAddAnActivityOnceAPlaceIsBooked() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        bookedPlaces(1);

        assertThrows(RuntimeException.class, () -> updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 8, null, 1000, "Yoga", null, 1500, 72
        )));
        verify(eventProvider, never()).write(any());
    }

    @Test
    void handle_updatesTheBookingAmount() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        bookedPlaces(1);
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt, 120, 8, null, 1000, null, null, null, 72
        )).event();

        assertEquals(1000, result.getBookingAmountCents());
    }

    @Test
    void handle_doesNotWarnAnUnpaidRequest() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(collaboratorId, false)));
        var pending = new EventBooking();
        pending.setId(new EventBookingId("pending"));
        pending.setState(EventBookingState.PENDING_PAYMENT);
        pending.setCreatedAt(Instant.parse("2026-11-01T10:00:00Z"));
        when(eventBookingProvider.readIds(eq(eventId), any(), isNull(), isNull())).thenReturn(Stream.of(pending.getId()));
        when(eventBookingProvider.read(pending.getId())).thenReturn(Optional.of(pending));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt.plusDays(1), 120, 8, null, null, null, null, null, 72
        ));

        assertEquals(0, result.notified());
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_resetsTheReminderEvenWhenTheEmailDoesNotLeave() {
        when(eventProvider.read(eventId)).thenReturn(Optional.of(scheduledSession()));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator(collaboratorId, false)));
        var booking = new EventBooking();
        booking.setId(new EventBookingId("reminded"));
        booking.setState(EventBookingState.CONFIRMED);
        booking.setReminderEmailSentAt(Instant.parse("2026-11-01T10:00:00Z"));
        when(eventBookingProvider.readIds(eq(eventId), any(), isNull(), isNull())).thenReturn(Stream.of(booking.getId()));
        when(eventBookingProvider.read(booking.getId())).thenReturn(Optional.of(booking));
        when(eventProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new RuntimeException("SMTP")).when(mailProvider).send(any());

        updateEvent().handle(new UpdateEvent.Command(
                eventId, collaboratorId, startsAt.plusDays(1), 120, 8, null, null, null, null, null, 72
        ));

        org.junit.jupiter.api.Assertions.assertNull(booking.getReminderEmailSentAt());
    }

    private void bookedPlaces(int count) {
        List<EventBookingId> ids = IntStream.range(0, count)
                .mapToObj(i -> new EventBookingId("booking-" + i))
                .toList();
        when(eventBookingProvider.readIds(eq(eventId), any(), isNull(), isNull())).thenReturn(ids.stream());
        ids.forEach(id -> {
            var booking = new EventBooking();
            booking.setId(id);
            booking.setState(EventBookingState.CONFIRMED);
            when(eventBookingProvider.read(id)).thenReturn(Optional.of(booking));
        });
    }

    private UpdateEvent updateEvent() {
        return updateEvent(clock);
    }

    private UpdateEvent updateEvent(Clock clock) {
        return new UpdateEvent(collaboratorProvider, eventProvider, eventBookingProvider,
                waitlist, mailProvider, clock, URI.create("https://eosa.me"));
    }

    private Event scheduledSession() {
        var event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(collaboratorId);
        event.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setCapacity(8);
        event.setState(EventState.SCHEDULED);
        return event;
    }

    private Collaborator collaborator(CollaboratorId id, boolean archived) {
        var collaborator = new Collaborator();
        collaborator.setId(id);
        collaborator.setName("Bar du Coin");
        collaborator.setArchived(archived);
        return collaborator;
    }

}
