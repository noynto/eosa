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
class CancelEventBookingByParticipantTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock MailProvider mailProvider;

    private final Instant startsAt = Instant.parse("2026-11-14T13:00:00Z");
    private final EventId eventId = new EventId("event");
    private InMemoryEventBookings bookings;
    private InMemoryEventWaitlistEntries waitlist;
    private EventBooking booking;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        waitlist = new InMemoryEventWaitlistEntries();
        var event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(new CollaboratorId("collaborator"));
        event.setStartsAt(startsAt);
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
        booking.setToken("token");
        booking.setCreatedAt(startsAt.minus(Duration.ofDays(5)));
        bookings.write(booking);
    }

    @Test
    void handle_cancelsMoreThan72HoursBeforeTheStartAndSendsTheEmail() {
        var now = startsAt.minus(Duration.ofHours(73));

        var outcome = cancelAt(now);

        assertEquals(CancelEventBookingByParticipant.Outcome.CANCELLED, outcome);
        assertEquals(EventBookingState.CANCELLED, booking.getState());
        assertEquals(now, booking.getCancelledAt());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("ada@example.com", mail.getValue().to());
        assertEquals("event-booking-cancellation", mail.getValue().template());
        assertEquals(now, booking.getCancellationEmailSentAt());
    }

    @Test
    void handle_asksForTheRefundOfWhatWasPaidOnlineAndTellsTheAmountsInTheEmail() {
        booking.setSeats(2);
        booking.setUnitBookingAmountCents(1000);
        booking.setGiftCardCents(500);
        booking.setConfirmedAt(startsAt.minus(Duration.ofDays(5)));
        var now = startsAt.minus(Duration.ofHours(73));

        cancelAt(now);

        assertEquals(me.noynto.eosa.event.EventRefundState.DUE, booking.getRefundState());
        assertEquals(now, booking.getRefundRequestedAt());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("15 €", mail.getValue().model().get("cardRefund"));
        assertEquals("5 €", mail.getValue().model().get("giftRefund"));
        assertEquals(true, mail.getValue().model().get("hasRefund"));
    }

    @Test
    void handle_asksForNoRefundWhenNothingWasPaid() {
        cancelAt(startsAt.minus(Duration.ofHours(73)));

        assertEquals(me.noynto.eosa.event.EventRefundState.NONE, booking.getRefundState());
    }

    @Test
    void handle_refusesLessThan72HoursBeforeTheStart() {
        var outcome = cancelAt(startsAt.minus(Duration.ofHours(71)));

        assertEquals(CancelEventBookingByParticipant.Outcome.TOO_LATE, outcome);
        assertEquals(EventBookingState.CONFIRMED, booking.getState());
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_refusesExactly72HoursBeforeTheStart() {
        assertEquals(CancelEventBookingByParticipant.Outcome.TOO_LATE, cancelAt(startsAt.minus(Duration.ofHours(72))));
    }

    @Test
    void handle_keepsTheCancellationWhenTheEmailCannotBeSent() {
        doThrow(new RuntimeException("SMTP")).when(mailProvider).send(any());

        var outcome = cancelAt(startsAt.minus(Duration.ofDays(4)));

        assertEquals(CancelEventBookingByParticipant.Outcome.CANCELLED, outcome);
        assertEquals(EventBookingState.CANCELLED, booking.getState());
        assertNull(booking.getCancellationEmailSentAt());
    }

    @Test
    void handle_reportsAnAlreadyCancelledBooking() {
        booking.setState(EventBookingState.CANCELLED);

        assertEquals(CancelEventBookingByParticipant.Outcome.ALREADY_CANCELLED, cancelAt(startsAt.minus(Duration.ofDays(4))));
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_hasNothingToCancelForAnExpiredRequest() {
        booking.setState(EventBookingState.EXPIRED);

        assertEquals(CancelEventBookingByParticipant.Outcome.NOT_ACTIVE, cancelAt(startsAt.minus(Duration.ofDays(4))));
    }

    @Test
    void handle_throwsForAnUnknownToken() {
        assertThrows(RuntimeException.class, () -> useCase(Clock.systemUTC())
                .handle(new CancelEventBookingByParticipant.Command("other")));
    }

    @Test
    void handle_warnsTheWaitlistThatAPlaceIsFree() {
        var rosa = new EventWaitlistEntry();
        rosa.setEventId(eventId);
        rosa.setFirstName("Rosa");
        rosa.setEmail("rosa@example.com");
        rosa.setToken("token-rosa");
        rosa.setCreatedAt(startsAt.minus(Duration.ofDays(4)));
        waitlist.write(rosa);
        var now = startsAt.minus(Duration.ofDays(4));

        cancelAt(now);

        var mails = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider, times(2)).send(mails.capture());
        assertEquals("event-waitlist-place-available", mails.getAllValues().get(1).template());
        assertEquals("rosa@example.com", mails.getAllValues().get(1).to());
        assertEquals(now, rosa.getLastNotifiedAt());
    }

    @Test
    void handle_skipsAWaitingPersonWarnedLessThanSixHoursAgo() {
        var rosa = new EventWaitlistEntry();
        rosa.setEventId(eventId);
        rosa.setFirstName("Rosa");
        rosa.setEmail("rosa@example.com");
        rosa.setToken("token-rosa");
        rosa.setCreatedAt(startsAt.minus(Duration.ofDays(4)));
        var now = startsAt.minus(Duration.ofDays(4));
        rosa.setLastNotifiedAt(now.minus(Duration.ofHours(1)));
        waitlist.write(rosa);

        cancelAt(now);

        // Seul l'e-mail d'annulation part : la liste d'attente a déjà été prévenue tout à l'heure.
        verify(mailProvider, times(1)).send(any());
        assertEquals(now.minus(Duration.ofHours(1)), rosa.getLastNotifiedAt());
    }

    private CancelEventBookingByParticipant.Outcome cancelAt(Instant now) {
        return useCase(Clock.fixed(now, ZoneOffset.UTC)).handle(new CancelEventBookingByParticipant.Command("token")).outcome();
    }

    private CancelEventBookingByParticipant useCase(Clock clock) {
        return new CancelEventBookingByParticipant(bookings, eventProvider, collaboratorProvider, waitlist,
                mailProvider, clock, URI.create("https://eosa.me"));
    }

}
