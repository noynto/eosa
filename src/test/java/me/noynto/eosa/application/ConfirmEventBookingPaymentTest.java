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
import me.noynto.eosa.shared.EventWaitlistEntryId;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ConfirmEventBookingPaymentTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock CheckoutProvider checkoutProvider;
    @Mock MailProvider mailProvider;

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final EventId eventId = new EventId("event");
    private final CollaboratorId collaboratorId = new CollaboratorId("collaborator");
    private InMemoryEventBookings bookings;
    private final InMemoryGiftCards giftCards = new InMemoryGiftCards();
    private InMemoryEventWaitlistEntries waitlist;
    private Checkout checkout;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        waitlist = new InMemoryEventWaitlistEntries();
        var event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(collaboratorId);
        event.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setCapacity(8);
        event.setState(EventState.SCHEDULED);
        var collaborator = new Collaborator();
        collaborator.setId(collaboratorId);
        collaborator.setName("Café des Arts");
        collaborator.setAddress("12 rue Stanislas");
        collaborator.setPostalCode("54000");
        collaborator.setCity("Nancy");
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
        checkout = new Checkout();
        checkout.setId(new CheckoutId());
        checkout.setStatus(CheckoutStatus.COMPLETED);
        when(checkoutProvider.readIds(any(), any(), any())).thenAnswer(inv -> Stream.of(checkout.getId()));
        when(checkoutProvider.read(any())).thenAnswer(inv -> Optional.of(checkout));
    }

    @Test
    void handle_confirmsAPaidBookingAndSendsTheReceipt() {
        var booking = pending(now.minus(Duration.ofMinutes(5)));

        var outcome = confirm().handle(new ConfirmEventBookingPayment.Command("token")).outcome();

        assertEquals(ConfirmEventBookingPayment.Outcome.CONFIRMED, outcome);
        assertEquals(EventBookingState.CONFIRMED, booking.getState());
        assertEquals(now, booking.getConfirmedAt());
        assertEquals(now, booking.getConfirmationEmailSentAt());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("marie@example.com", mail.getValue().to());
        assertEquals("event-booking-confirmation", mail.getValue().template());
        assertEquals("3 places", mail.getValue().model().get("seatsLabel"));
        assertEquals("30 €", mail.getValue().model().get("total"));
    }

    @Test
    void handle_isIdempotent() {
        var booking = pending(now.minus(Duration.ofMinutes(5)));
        var first = confirm().handle(new ConfirmEventBookingPayment.Command("token")).outcome();
        var second = confirm().handle(new ConfirmEventBookingPayment.Command("token")).outcome();

        assertEquals(ConfirmEventBookingPayment.Outcome.CONFIRMED, first);
        assertEquals(ConfirmEventBookingPayment.Outcome.ALREADY_CONFIRMED, second);
        verify(mailProvider, org.mockito.Mockito.times(1)).send(any());
        assertEquals(EventBookingState.CONFIRMED, booking.getState());
    }

    @Test
    void handle_waitsWhenStripeHasNotConfirmedYet() {
        var booking = pending(now.minus(Duration.ofMinutes(5)));
        checkout.setStatus(CheckoutStatus.PENDING);

        var outcome = confirm().handle(new ConfirmEventBookingPayment.Command("token")).outcome();

        assertEquals(ConfirmEventBookingPayment.Outcome.AWAITING_PAYMENT, outcome);
        assertEquals(EventBookingState.PENDING_PAYMENT, booking.getState());
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_expiresAnUnpaidBookingPastTheHold() {
        var booking = pending(now.minus(Duration.ofMinutes(40)));
        checkout.setStatus(CheckoutStatus.PENDING);

        var outcome = confirm().handle(new ConfirmEventBookingPayment.Command("token")).outcome();

        assertEquals(ConfirmEventBookingPayment.Outcome.EXPIRED, outcome);
        assertEquals(EventBookingState.EXPIRED, booking.getState());
    }

    @Test
    void handle_keepsTheBookingConfirmedWhenTheReceiptCannotBeSent() {
        var booking = pending(now.minus(Duration.ofMinutes(5)));
        doThrow(new RuntimeException("SMTP")).when(mailProvider).send(any());

        var outcome = confirm().handle(new ConfirmEventBookingPayment.Command("token")).outcome();

        assertEquals(ConfirmEventBookingPayment.Outcome.CONFIRMED, outcome);
        assertEquals(EventBookingState.CONFIRMED, booking.getState());
        assertNull(booking.getConfirmationEmailSentAt(), "le reçu sera renvoyé plus tard");
    }

    @Test
    void handle_takesThePersonOffTheWaitlist() {
        pending(now.minus(Duration.ofMinutes(5)));
        var entry = new EventWaitlistEntry();
        entry.setId(new EventWaitlistEntryId("entry"));
        entry.setEventId(eventId);
        entry.setEmail("marie@example.com");
        entry.setFirstName("Marie");
        entry.setToken("leave");
        entry.setCreatedAt(now.minus(Duration.ofDays(1)));
        waitlist.write(entry);

        confirm().handle(new ConfirmEventBookingPayment.Command("token"));

        assertNotNull(entry.getRemovedAt());
    }

    @Test
    void handle_reportsACancelledOrExpiredBookingWithoutChangingIt() {
        var booking = pending(now.minus(Duration.ofMinutes(5)));
        booking.setState(EventBookingState.CANCELLED);
        assertEquals(ConfirmEventBookingPayment.Outcome.CANCELLED,
                confirm().handle(new ConfirmEventBookingPayment.Command("token")).outcome());
        booking.setState(EventBookingState.EXPIRED);
        assertEquals(ConfirmEventBookingPayment.Outcome.EXPIRED,
                confirm().handle(new ConfirmEventBookingPayment.Command("token")).outcome());
    }

    @Test
    void handle_turnsTheReservedGiftCardShareIntoAUseOnlyOnce() {
        var card = new me.noynto.eosa.giftcard.GiftCard();
        card.setId(new me.noynto.eosa.shared.GiftCardId("card"));
        card.getMovements().add(new me.noynto.eosa.giftcard.GiftCardMovement(
                me.noynto.eosa.giftcard.GiftCardMovementKind.ISSUED, new java.math.BigDecimal("50.00"), null, now));
        var reservation = card.reserve(new java.math.BigDecimal("20.00"), now);
        reservation.setCheckoutSessionId("cs_test_1");
        giftCards.write(card);
        var booking = pending(now.minus(Duration.ofMinutes(5)));
        booking.setGiftCardId(card.getId());
        booking.setGiftCardCents(2000);

        confirm().handle(new ConfirmEventBookingPayment.Command("token"));
        confirm().handle(new ConfirmEventBookingPayment.Command("token"));

        long uses = card.getMovements().stream()
                .filter(movement -> movement.getKind() == me.noynto.eosa.giftcard.GiftCardMovementKind.USED).count();
        assertEquals(1, uses);
        assertEquals(new java.math.BigDecimal("30.00"), card.balance());
    }

    @Test
    void handle_refusesAnUnknownToken() {
        assertThrows(RuntimeException.class, () -> confirm().handle(new ConfirmEventBookingPayment.Command("nope")));
    }

    private ConfirmEventBookingPayment confirm() {
        return new ConfirmEventBookingPayment(bookings, eventProvider, collaboratorProvider, waitlist,
                giftCards, checkoutProvider, mailProvider, clock, URI.create("https://eosa.me"));
    }

    private EventBooking pending(Instant createdAt) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId("booking"));
        booking.setEventId(eventId);
        booking.setFirstName("Marie");
        booking.setLastName("Curie");
        booking.setEmail("marie@example.com");
        booking.setToken("token");
        booking.setState(EventBookingState.PENDING_PAYMENT);
        booking.setSeats(3);
        booking.setUnitBookingAmountCents(1000);
        booking.setStripeCheckoutSessionId("cs_test_1");
        booking.setCreatedAt(createdAt);
        return bookings.write(booking);
    }

}
