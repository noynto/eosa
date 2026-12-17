package me.noynto.eosa.application;

import me.noynto.eosa.checkout.Checkout;
import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.checkout.CheckoutStatus;
import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.shared.CheckoutId;
import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
import me.noynto.eosa.workshop.WorkshopWaitlistEntry;
import me.noynto.eosa.shared.WorkshopWaitlistEntryId;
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
class ConfirmWorkshopBookingPaymentTest {

    @Mock WorkshopSessionProvider workshopSessionProvider;
    @Mock WorkshopVenueProvider workshopVenueProvider;
    @Mock CheckoutProvider checkoutProvider;
    @Mock MailProvider mailProvider;

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final WorkshopSessionId sessionId = new WorkshopSessionId("session");
    private final WorkshopVenueId venueId = new WorkshopVenueId("venue");
    private InMemoryWorkshopBookings bookings;
    private final InMemoryGiftCards giftCards = new InMemoryGiftCards();
    private InMemoryWorkshopWaitlistEntries waitlist;
    private Checkout checkout;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryWorkshopBookings();
        waitlist = new InMemoryWorkshopWaitlistEntries();
        var session = new WorkshopSession();
        session.setId(sessionId);
        session.setVenueId(venueId);
        session.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        session.setDurationMinutes(120);
        session.setCapacity(8);
        session.setState(WorkshopSessionState.SCHEDULED);
        var venue = new WorkshopVenue();
        venue.setId(venueId);
        venue.setName("Café des Arts");
        venue.setAddress("12 rue Stanislas");
        venue.setPostalCode("54000");
        venue.setCity("Nancy");
        when(workshopSessionProvider.read(sessionId)).thenReturn(Optional.of(session));
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue));
        checkout = new Checkout();
        checkout.setId(new CheckoutId());
        checkout.setStatus(CheckoutStatus.COMPLETED);
        when(checkoutProvider.readIds(any(), any(), any())).thenAnswer(inv -> Stream.of(checkout.getId()));
        when(checkoutProvider.read(any())).thenAnswer(inv -> Optional.of(checkout));
    }

    @Test
    void handle_confirmsAPaidBookingAndSendsTheReceipt() {
        var booking = pending(now.minus(Duration.ofMinutes(5)));

        var outcome = confirm().handle(new ConfirmWorkshopBookingPayment.Command("token")).outcome();

        assertEquals(ConfirmWorkshopBookingPayment.Outcome.CONFIRMED, outcome);
        assertEquals(WorkshopBookingState.CONFIRMED, booking.getState());
        assertEquals(now, booking.getConfirmedAt());
        assertEquals(now, booking.getConfirmationEmailSentAt());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("marie@example.com", mail.getValue().to());
        assertEquals("workshop-booking-confirmation", mail.getValue().template());
        assertEquals("3 places", mail.getValue().model().get("seatsLabel"));
        assertEquals("30 €", mail.getValue().model().get("total"));
    }

    @Test
    void handle_isIdempotent() {
        var booking = pending(now.minus(Duration.ofMinutes(5)));
        var first = confirm().handle(new ConfirmWorkshopBookingPayment.Command("token")).outcome();
        var second = confirm().handle(new ConfirmWorkshopBookingPayment.Command("token")).outcome();

        assertEquals(ConfirmWorkshopBookingPayment.Outcome.CONFIRMED, first);
        assertEquals(ConfirmWorkshopBookingPayment.Outcome.ALREADY_CONFIRMED, second);
        verify(mailProvider, org.mockito.Mockito.times(1)).send(any());
        assertEquals(WorkshopBookingState.CONFIRMED, booking.getState());
    }

    @Test
    void handle_waitsWhenStripeHasNotConfirmedYet() {
        var booking = pending(now.minus(Duration.ofMinutes(5)));
        checkout.setStatus(CheckoutStatus.PENDING);

        var outcome = confirm().handle(new ConfirmWorkshopBookingPayment.Command("token")).outcome();

        assertEquals(ConfirmWorkshopBookingPayment.Outcome.AWAITING_PAYMENT, outcome);
        assertEquals(WorkshopBookingState.PENDING_PAYMENT, booking.getState());
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_expiresAnUnpaidBookingPastTheHold() {
        var booking = pending(now.minus(Duration.ofMinutes(40)));
        checkout.setStatus(CheckoutStatus.PENDING);

        var outcome = confirm().handle(new ConfirmWorkshopBookingPayment.Command("token")).outcome();

        assertEquals(ConfirmWorkshopBookingPayment.Outcome.EXPIRED, outcome);
        assertEquals(WorkshopBookingState.EXPIRED, booking.getState());
    }

    @Test
    void handle_keepsTheBookingConfirmedWhenTheReceiptCannotBeSent() {
        var booking = pending(now.minus(Duration.ofMinutes(5)));
        doThrow(new RuntimeException("SMTP")).when(mailProvider).send(any());

        var outcome = confirm().handle(new ConfirmWorkshopBookingPayment.Command("token")).outcome();

        assertEquals(ConfirmWorkshopBookingPayment.Outcome.CONFIRMED, outcome);
        assertEquals(WorkshopBookingState.CONFIRMED, booking.getState());
        assertNull(booking.getConfirmationEmailSentAt(), "le reçu sera renvoyé plus tard");
    }

    @Test
    void handle_takesThePersonOffTheWaitlist() {
        pending(now.minus(Duration.ofMinutes(5)));
        var entry = new WorkshopWaitlistEntry();
        entry.setId(new WorkshopWaitlistEntryId("entry"));
        entry.setSessionId(sessionId);
        entry.setEmail("marie@example.com");
        entry.setFirstName("Marie");
        entry.setToken("leave");
        entry.setCreatedAt(now.minus(Duration.ofDays(1)));
        waitlist.write(entry);

        confirm().handle(new ConfirmWorkshopBookingPayment.Command("token"));

        assertNotNull(entry.getRemovedAt());
    }

    @Test
    void handle_reportsACancelledOrExpiredBookingWithoutChangingIt() {
        var booking = pending(now.minus(Duration.ofMinutes(5)));
        booking.setState(WorkshopBookingState.CANCELLED);
        assertEquals(ConfirmWorkshopBookingPayment.Outcome.CANCELLED,
                confirm().handle(new ConfirmWorkshopBookingPayment.Command("token")).outcome());
        booking.setState(WorkshopBookingState.EXPIRED);
        assertEquals(ConfirmWorkshopBookingPayment.Outcome.EXPIRED,
                confirm().handle(new ConfirmWorkshopBookingPayment.Command("token")).outcome());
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

        confirm().handle(new ConfirmWorkshopBookingPayment.Command("token"));
        confirm().handle(new ConfirmWorkshopBookingPayment.Command("token"));

        long uses = card.getMovements().stream()
                .filter(movement -> movement.getKind() == me.noynto.eosa.giftcard.GiftCardMovementKind.USED).count();
        assertEquals(1, uses);
        assertEquals(new java.math.BigDecimal("30.00"), card.balance());
    }

    @Test
    void handle_refusesAnUnknownToken() {
        assertThrows(RuntimeException.class, () -> confirm().handle(new ConfirmWorkshopBookingPayment.Command("nope")));
    }

    private ConfirmWorkshopBookingPayment confirm() {
        return new ConfirmWorkshopBookingPayment(bookings, workshopSessionProvider, workshopVenueProvider, waitlist,
                giftCards, checkoutProvider, mailProvider, clock, URI.create("https://eosa.me"));
    }

    private WorkshopBooking pending(Instant createdAt) {
        var booking = new WorkshopBooking();
        booking.setId(new WorkshopBookingId("booking"));
        booking.setSessionId(sessionId);
        booking.setFirstName("Marie");
        booking.setLastName("Curie");
        booking.setEmail("marie@example.com");
        booking.setToken("token");
        booking.setState(WorkshopBookingState.PENDING_PAYMENT);
        booking.setSeats(3);
        booking.setBookingAmountKind(WorkshopBookingAmountKind.DEPOSIT);
        booking.setUnitBookingAmountCents(1000);
        booking.setStripeCheckoutSessionId("cs_test_1");
        booking.setCreatedAt(createdAt);
        return bookings.write(booking);
    }

}
