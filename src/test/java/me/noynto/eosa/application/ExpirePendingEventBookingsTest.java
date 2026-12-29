package me.noynto.eosa.application;

import me.noynto.eosa.checkout.Checkout;
import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.checkout.CheckoutStatus;
import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.shared.CheckoutId;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ExpirePendingEventBookingsTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock MailProvider mailProvider;
    @Mock CheckoutProvider checkoutProvider;
    @Mock me.noynto.eosa.checkout.RefundProvider refundProvider;
    private final InMemoryGiftCards giftCards = new InMemoryGiftCards();

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final InMemoryEventBookings bookings = new InMemoryEventBookings();
    private final InMemoryEventWaitlistEntries waitlist = new InMemoryEventWaitlistEntries();

    @BeforeEach
    void setUp() {
        var collaborator = new Collaborator();
        collaborator.setName("Café des Arts");
        when(collaboratorProvider.read(new CollaboratorId("collaborator"))).thenReturn(Optional.of(collaborator));
        event("event-a");
        event("event-b");
    }

    @Test
    void handle_expiresOnlyPendingBookingsPastTheConfirmationDelayAndWarnsTheirWaitlist() {
        var stale = booking("stale", "event-a", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(33)));
        var otherStale = booking("other-stale", "event-a", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(40)));
        var recent = booking("recent", "event-b", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(31)));
        var confirmed = booking("confirmed", "event-b", EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1)));
        var rosa = waiting("rosa@example.com", "event-a");
        var lise = waiting("lise@example.com", "event-b");

        int expired = expirePendingEventBookings().handle().expired();

        assertEquals(2, expired);
        assertEquals(EventBookingState.EXPIRED, stale.getState());
        assertEquals(EventBookingState.EXPIRED, otherStale.getState());
        assertEquals(EventBookingState.PENDING_PAYMENT, recent.getState());
        assertEquals(EventBookingState.CONFIRMED, confirmed.getState());
        // Une seule notification par session dont une demande a expiré : « session-b » n'a rien perdu.
        var mails = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider, times(1)).send(mails.capture());
        assertEquals("rosa@example.com", mails.getValue().to());
        assertEquals("event-waitlist-place-available", mails.getValue().template());
        assertEquals(now, rosa.getLastNotifiedAt());
        assertNull(lise.getLastNotifiedAt());
    }

    @Test
    void handle_doesNotWarnAWaitingPersonWarnedLessThanSixHoursAgo() {
        booking("stale", "event-a", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(33)));
        var rosa = waiting("rosa@example.com", "event-a");
        rosa.setLastNotifiedAt(now.minus(Duration.ofHours(1)));

        expirePendingEventBookings().handle();

        verify(mailProvider, never()).send(any());
        assertEquals(now.minus(Duration.ofHours(1)), rosa.getLastNotifiedAt());
    }

    @Test
    void handle_confirmsAPaidBookingWhoseBuyerNeverCameBackAndSendsTheReceipt() {
        var paid = booking("paid", "event-a", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(33)));
        paid.setEmail("rosa@example.com");
        paid.setFirstName("Rosa");
        paid.setSeats(2);
        paid.setStripeCheckoutSessionId("cs_paid");
        stripe(CheckoutStatus.COMPLETED);
        var rosa = waiting("rosa@example.com", "event-a");

        var result = expirePendingEventBookings().handle();

        assertEquals(1, result.confirmed());
        assertEquals(0, result.expired());
        assertEquals(EventBookingState.CONFIRMED, paid.getState());
        assertNotNull(paid.getConfirmationEmailSentAt());
        assertNotNull(rosa.getRemovedAt());
        var mails = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mails.capture());
        assertEquals("rosa@example.com", mails.getValue().to());
    }

    @Test
    void handle_expiresAnUnpaidBookingKnownToStripe() {
        var stale = booking("stale", "event-a", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(33)));
        stale.setStripeCheckoutSessionId("cs_unpaid");
        stripe(CheckoutStatus.EXPIRED);

        var result = expirePendingEventBookings().handle();

        assertEquals(1, result.expired());
        assertEquals(EventBookingState.EXPIRED, stale.getState());
    }

    @Test
    void handle_expiresNothingWhenStripeDoesNotAnswer() {
        var stale = booking("stale", "event-a", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(40)));
        stale.setStripeCheckoutSessionId("cs_unknown");
        when(checkoutProvider.readIds(any(), any(), any())).thenAnswer(inv -> Stream.empty());

        var result = expirePendingEventBookings().handle();

        assertEquals(1, result.failed());
        assertEquals(0, result.expired());
        assertEquals(EventBookingState.PENDING_PAYMENT, stale.getState());
    }

    @Test
    void handle_refundsTheCardPartThroughStripeOnceAndRestoresTheGiftCardPartOnce() {
        var card = new me.noynto.eosa.giftcard.GiftCard();
        card.setId(new me.noynto.eosa.shared.GiftCardId("card"));
        card.getMovements().add(new me.noynto.eosa.giftcard.GiftCardMovement(
                me.noynto.eosa.giftcard.GiftCardMovementKind.ISSUED, new java.math.BigDecimal("50.00"), null, now));
        card.markUsed("cs_paid", new java.math.BigDecimal("5.00"), now);
        giftCards.write(card);
        var cancelled = refundDue("refund", 2, 1000, 500);
        cancelled.setGiftCardId(card.getId());
        when(refundProvider.write(any())).thenAnswer(inv -> {
            me.noynto.eosa.checkout.Refund refund = inv.getArgument(0);
            refund.setId("re_1");
            return refund;
        });

        var first = expirePendingEventBookings().handle();
        var second = expirePendingEventBookings().handle();

        assertEquals(1, first.refunded());
        assertEquals(0, second.refunded());
        var refund = ArgumentCaptor.forClass(me.noynto.eosa.checkout.Refund.class);
        verify(refundProvider, times(1)).write(refund.capture());
        assertEquals(new java.math.BigDecimal("15.00"), refund.getValue().getAmount());
        assertEquals("cs_paid", refund.getValue().getCheckoutSessionId());
        assertEquals("workshop-booking-refund-refund", refund.getValue().getIdempotencyKey());
        assertEquals("re_1", cancelled.getStripeRefundId());
        assertEquals(me.noynto.eosa.event.EventRefundState.DONE, cancelled.getRefundState());
        assertEquals(now, cancelled.getRefundedAt());
        assertEquals(new java.math.BigDecimal("50.00"), card.balance());
    }

    @Test
    void handle_aGiftCardOnlyBookingNeverCallsStripe() {
        var card = new me.noynto.eosa.giftcard.GiftCard();
        card.setId(new me.noynto.eosa.shared.GiftCardId("card"));
        card.getMovements().add(new me.noynto.eosa.giftcard.GiftCardMovement(
                me.noynto.eosa.giftcard.GiftCardMovementKind.ISSUED, new java.math.BigDecimal("50.00"), null, now));
        card.markUsed("event-booking:covered", new java.math.BigDecimal("10.00"), now);
        giftCards.write(card);
        var covered = refundDue("covered", 1, 1000, 1000);
        covered.setStripeCheckoutSessionId(null);
        covered.setGiftCardId(card.getId());

        expirePendingEventBookings().handle();

        verify(refundProvider, never()).write(any());
        assertEquals(me.noynto.eosa.event.EventRefundState.DONE, covered.getRefundState());
        assertEquals(new java.math.BigDecimal("50.00"), card.balance());
    }

    @Test
    void handle_keepsTheRefundDueWhenStripeRefusesThenFailsItAfterAnHour() {
        var cancelled = refundDue("refund", 1, 1000, 0);
        doThrow(new RuntimeException("Stripe indisponible")).when(refundProvider).write(any());

        var result = expirePendingEventBookings().handle();

        assertEquals(1, result.failed());
        assertEquals(me.noynto.eosa.event.EventRefundState.DUE, cancelled.getRefundState());

        cancelled.setRefundRequestedAt(now.minus(Duration.ofMinutes(61)));
        expirePendingEventBookings().handle();

        assertEquals(me.noynto.eosa.event.EventRefundState.FAILED, cancelled.getRefundState());
    }

    @Test
    void handle_aBookingCancelledBeforeItsPaymentWaitsThenRefundsOnlyWhatStripeSaysIsPaid() {
        var cancelled = refundDue("refund", 1, 1000, 0);
        cancelled.setConfirmedAt(null);
        cancelled.setCreatedAt(now.minus(Duration.ofMinutes(10)));
        stripe(CheckoutStatus.EXPIRED);

        expirePendingEventBookings().handle();
        // Encore payable : on attend.
        assertEquals(me.noynto.eosa.event.EventRefundState.DUE, cancelled.getRefundState());

        cancelled.setCreatedAt(now.minus(Duration.ofMinutes(40)));
        expirePendingEventBookings().handle();
        // Jamais payée : rien à rembourser.
        assertEquals(me.noynto.eosa.event.EventRefundState.NONE, cancelled.getRefundState());
        verify(refundProvider, never()).write(any());

        var paid = refundDue("paid", 1, 1000, 0);
        paid.setConfirmedAt(null);
        paid.setCreatedAt(now.minus(Duration.ofMinutes(10)));
        stripe(CheckoutStatus.COMPLETED);
        when(refundProvider.write(any())).thenAnswer(inv -> inv.getArgument(0));

        expirePendingEventBookings().handle();

        assertEquals(me.noynto.eosa.event.EventRefundState.DONE, paid.getRefundState());
    }

    private EventBooking refundDue(String id, int seats, int unitCents, int giftCardCents) {
        var booking = booking(id, "event-a", EventBookingState.CANCELLED, now.minus(Duration.ofDays(2)));
        booking.setSeats(seats);
        booking.setUnitBookingAmountCents(unitCents);
        booking.setGiftCardCents(giftCardCents);
        booking.setStripeCheckoutSessionId("cs_paid");
        booking.setConfirmedAt(now.minus(Duration.ofDays(2)));
        booking.requestRefund(now.minus(Duration.ofMinutes(1)));
        return booking;
    }

    private void stripe(CheckoutStatus status) {
        var checkout = new Checkout();
        checkout.setId(new CheckoutId());
        checkout.setStatus(status);
        when(checkoutProvider.readIds(any(), any(), any())).thenAnswer(inv -> Stream.of(checkout.getId()));
        when(checkoutProvider.read(any())).thenAnswer(inv -> Optional.of(checkout));
    }

    private void event(String id) {
        var event = new Event();
        event.setId(new EventId(id));
        event.setCollaboratorId(new CollaboratorId("collaborator"));
        event.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setCapacity(2);
        event.setState(EventState.SCHEDULED);
        when(eventProvider.read(event.getId())).thenReturn(Optional.of(event));
    }

    private ExpirePendingEventBookings expirePendingEventBookings() {
        return new ExpirePendingEventBookings(bookings, eventProvider, collaboratorProvider, waitlist,
                giftCards, checkoutProvider, refundProvider, mailProvider, Clock.fixed(now, ZoneOffset.UTC), URI.create("https://eosa.me"));
    }

    private EventBooking booking(String id, String eventId, EventBookingState state, Instant createdAt) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(id));
        booking.setEventId(new EventId(eventId));
        booking.setState(state);
        booking.setCreatedAt(createdAt);
        return bookings.write(booking);
    }

    private EventWaitlistEntry waiting(String email, String eventId) {
        var entry = new EventWaitlistEntry();
        entry.setEventId(new EventId(eventId));
        entry.setFirstName(email.substring(0, email.indexOf('@')));
        entry.setEmail(email);
        entry.setToken("token-" + entry.getFirstName());
        entry.setCreatedAt(now.minus(Duration.ofDays(1)));
        return waitlist.write(entry);
    }

}
