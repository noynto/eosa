package me.noynto.eosa.application;

import me.noynto.eosa.checkout.Checkout;
import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.checkout.CheckoutSession;
import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardState;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.shared.CheckoutSessionId;
import me.noynto.eosa.shared.GiftCardId;
import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import me.noynto.eosa.mail.Mail;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RequestWorkshopBookingTest {

    @Mock WorkshopSessionProvider workshopSessionProvider;
    @Mock WorkshopVenueProvider workshopVenueProvider;
    @Mock CheckoutProvider checkoutProvider;
    @Mock MailProvider mailProvider;

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final WorkshopSessionId sessionId = new WorkshopSessionId("session");
    private final WorkshopVenueId venueId = new WorkshopVenueId("venue");
    private InMemoryWorkshopBookings bookings;
    private InMemoryWorkshopWaitlistEntries waitlist;
    private InMemoryGiftCards giftCards;
    private WorkshopSession session;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryWorkshopBookings();
        waitlist = new InMemoryWorkshopWaitlistEntries();
        giftCards = new InMemoryGiftCards();
        session = new WorkshopSession();
        session.setId(sessionId);
        session.setVenueId(venueId);
        // Samedi 14 novembre 2026, 14 h 00 à Paris : réservations ouvertes depuis le 7 novembre.
        session.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        session.setDurationMinutes(120);
        session.setCapacity(4);
        session.setBookingAmountCents(1000);
        session.setState(WorkshopSessionState.SCHEDULED);
        var venue = new WorkshopVenue();
        venue.setId(venueId);
        venue.setName("Café des Arts");
        venue.setAddress("12 rue Stanislas");
        venue.setPostalCode("54000");
        venue.setCity("Nancy");
        when(workshopSessionProvider.read(sessionId)).thenReturn(Optional.of(session));
        when(workshopVenueProvider.read(venueId)).thenReturn(Optional.of(venue));
        when(checkoutProvider.write(any())).thenAnswer(inv -> {
            Checkout checkout = inv.getArgument(0);
            var sessionId = new CheckoutSessionId();
            sessionId.setStripe("cs_test_1");
            var checkoutSession = new CheckoutSession();
            checkoutSession.setId(sessionId);
            checkoutSession.setUri(URI.create("https://checkout.stripe.test/pay/cs_test_1"));
            checkout.setSession(checkoutSession);
            return checkout;
        });
    }

    @Test
    void handle_addsTheActivityOfTheCollaboratorToTheAmountToPay() {
        session.changeActivity("Yoga", null, 1500);

        var booking = requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com", 2)).booking();

        assertEquals(1500, booking.getUnitActivityAmountCents());
        assertEquals(5000, booking.totalCents());
        var checkout = org.mockito.ArgumentCaptor.forClass(Checkout.class);
        org.mockito.Mockito.verify(checkoutProvider).write(checkout.capture());
        assertEquals(2, checkout.getValue().getItems().size());
    }

    @Test
    void handle_holdsTheSeatsAndSendsThePersonToPay() {
        var result = requestWorkshopBooking().handle(command(" Marie ", "Curie", "Marie@Example.com", 3));
        WorkshopBooking booking = result.booking();

        assertEquals(WorkshopBookingState.PENDING_PAYMENT, booking.getState());
        assertEquals("Marie", booking.getFirstName());
        assertEquals(now, booking.getCreatedAt());
        assertEquals(3, booking.getSeats());
        assertEquals(1000, booking.getUnitBookingAmountCents());
        assertEquals("cs_test_1", booking.getStripeCheckoutSessionId());
        assertTrue(booking.getToken().length() >= 40, "le jeton n'est pas devinable");
        assertEquals(URI.create("https://checkout.stripe.test/pay/cs_test_1"), result.paymentUri());
    }

    @Test
    void handle_sendsStripeTheAmountOfTheSessionNotOfTheForm() {
        session.setBookingAmountCents(1500);

        requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com", 2));

        var checkout = ArgumentCaptor.forClass(Checkout.class);
        verify(checkoutProvider).write(checkout.capture());
        var item = checkout.getValue().getItems().getFirst();
        assertEquals(new java.math.BigDecimal("15.00"), item.getUnitPrice());
        assertEquals(2, item.getQuantity());
        assertEquals("marie@example.com", checkout.getValue().getCustomerEmail());
        assertEquals(now.plus(WorkshopBooking.PAYMENT_SESSION_DURATION), checkout.getValue().getExpiresAt());
        assertEquals(bookings.all().getFirst().getId(), checkout.getValue().getWorkshopBookingId());
    }

    @Test
    void handle_refusesWhenTheSessionIsFull() {
        existingBooking("a@example.com", WorkshopBookingState.CONFIRMED, now.minus(Duration.ofDays(1))).setSeats(3);
        existingBooking("b@example.com", WorkshopBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(5)));

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")));
        verify(checkoutProvider, never()).write(any());
    }

    @Test
    void handle_countsAPendingBookingOnlyDuringThePaymentHold() {
        existingBooking("a@example.com", WorkshopBookingState.CONFIRMED, now.minus(Duration.ofDays(1))).setSeats(3);
        existingBooking("b@example.com", WorkshopBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(33)));

        WorkshopBooking result = requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")).booking();

        assertEquals(WorkshopBookingState.PENDING_PAYMENT, result.getState());
    }

    @Test
    void handle_withdrawsTheLatestBookingWhenSimultaneousRequestsExceedTheCapacity() {
        // Une autre demande enregistrée au même moment, juste avant celle-ci, a pris la dernière place.
        existingBooking("a@example.com", WorkshopBookingState.CONFIRMED, now.minus(Duration.ofDays(1)));
        existingBooking("b@example.com", WorkshopBookingState.PENDING_PAYMENT, now.minus(Duration.ofSeconds(1)));
        session.setCapacity(3);
        // Entre la vérification et l'écriture, une troisième demande passe devant.
        var concurrent = existingBooking("c@example.com", WorkshopBookingState.PENDING_PAYMENT, now.minus(Duration.ofMillis(1)));

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")));
        var mine = bookings.all().stream().filter(booking -> "marie@example.com".equals(booking.getEmail())).findFirst().orElseThrow();
        assertEquals(WorkshopBookingState.EXPIRED, mine.getState());
        assertEquals(WorkshopBookingState.PENDING_PAYMENT, concurrent.getState());
    }

    @Test
    void handle_refusesASecondBookingForTheSameEmail() {
        existingBooking("marie@example.com", WorkshopBookingState.CONFIRMED, now.minus(Duration.ofDays(1)));

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "MARIE@example.com")));
    }

    @Test
    void handle_replacesAnUnconfirmedRequestOlderThanTheDelay() {
        var old = existingBooking("marie@example.com", WorkshopBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(45)));

        WorkshopBooking result = requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")).booking();

        assertEquals(WorkshopBookingState.EXPIRED, old.getState());
        assertEquals(WorkshopBookingState.PENDING_PAYMENT, result.getState());
    }

    @Test
    void handle_refusesAnEmailMarkedAsNoShow() {
        var noShow = existingBooking("marie@example.com", WorkshopBookingState.NO_SHOW, now.minus(Duration.ofDays(30)));
        noShow.setSessionId(new WorkshopSessionId("an-old-session"));

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")));
        verify(checkoutProvider, never()).write(any());
    }

    @Test
    void handle_releasesTheSeatsWhenThePaymentCannotBePrepared() {
        doThrow(new RuntimeException("Stripe")).when(checkoutProvider).write(any());

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")));
        assertEquals(WorkshopBookingState.EXPIRED, bookings.all().getFirst().getState());
    }

    @Test
    void handle_refusesBeforeTheBookingOpening() {
        session.setStartsAt(Instant.parse("2026-11-28T13:00:00Z"));

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")));
    }

    @Test
    void handle_refusesAStartedSession() {
        session.setStartsAt(now.minus(Duration.ofMinutes(10)));

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")));
    }

    @Test
    void handle_refusesASessionBookedOnTheVenueSite() {
        session.setExternalBookingUrl("https://cafe.example/atelier");

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")));
    }

    @Test
    void handle_refusesACancelledSession() {
        session.setState(WorkshopSessionState.CANCELLED);

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")));
    }

    @Test
    void handle_refusesWithoutAcceptedConditions() {
        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(new RequestWorkshopBooking.Command(
                sessionId, "Marie", "Curie", "marie@example.com", null, 1, null, false
        )));
    }

    @Test
    void handle_refusesAnInvalidEmail() {
        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example")));
    }

    @Test
    void handle_refusesAnInvalidPhone() {
        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(new RequestWorkshopBooking.Command(
                sessionId, "Marie", "Curie", "marie@example.com", "<script>", 1, null, true
        )));
    }

    @Test
    void handle_refusesMoreSeatsThanTheLimitOrNone() {
        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com", 5)));
        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com", 0)));
    }

    @Test
    void handle_refusesMoreSeatsThanWhatIsLeft() {
        existingBooking("a@example.com", WorkshopBookingState.CONFIRMED, now.minus(Duration.ofDays(1))).setSeats(3);

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com", 2)));
        assertEquals(WorkshopBookingState.EXPIRED, bookings.all().getLast().getState());
    }

    @Test
    void handle_aFreeSessionHoldsThePlacesUntilTheEmailIsConfirmed() {
        session.setBookingAmountCents(null);

        var result = requestWorkshopBooking().handle(commandWithCard(2, "IGNORED"));

        assertEquals(WorkshopBookingState.PENDING_PAYMENT, result.booking().getState());
        assertEquals(null, result.paymentUri());
        assertEquals(0, result.booking().totalCents());
        assertEquals(0, result.booking().getGiftCardCents());
        verify(checkoutProvider, never()).write(any());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("workshop-booking-confirmation-request", mail.getValue().template());
    }

    @Test
    void handle_aFreeSessionAllowsAtMostTwoPlacesPerAddress() {
        session.setBookingAmountCents(null);

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(commandWithCard(3, null)));
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_aGiftCardPaysAPartAndStripeGetsACouponForIt() {
        var card = giftCard("20.00");

        var result = requestWorkshopBooking().handle(commandWithCard(3, "ab-12"));

        // 3 places × 10 € = 30 € : 20 € par la carte, 10 € chez Stripe.
        assertEquals(WorkshopBookingState.PENDING_PAYMENT, result.booking().getState());
        assertEquals(2000, result.booking().getGiftCardCents());
        assertEquals(card.getId(), result.booking().getGiftCardId());
        var checkout = ArgumentCaptor.forClass(Checkout.class);
        verify(checkoutProvider).write(checkout.capture());
        assertEquals(new java.math.BigDecimal("20.00"), checkout.getValue().getUsedGiftCardAmount());
        assertEquals(card.getId(), checkout.getValue().getUsedGiftCardId());
        // Le solde est mis de côté et rattaché à la session de paiement, pour être utilisé ou rendu.
        assertEquals(new java.math.BigDecimal("0.00"), card.balance());
        var reservation = card.getMovements().getLast();
        assertEquals(GiftCardMovementKind.RESERVED, reservation.getKind());
        assertEquals("cs_test_1", reservation.getCheckoutSessionId());
    }

    @Test
    void handle_aGiftCardThatCoversEverythingConfirmsWithoutStripe() {
        var card = giftCard("100.00");

        var result = requestWorkshopBooking().handle(commandWithCard(2, "AB12"));

        assertEquals(WorkshopBookingState.CONFIRMED, result.booking().getState());
        assertEquals(null, result.paymentUri());
        assertEquals(2000, result.booking().getGiftCardCents());
        verify(checkoutProvider, never()).write(any());
        verify(mailProvider).send(any());
        assertEquals(new java.math.BigDecimal("80.00"), card.balance());
        var kinds = card.getMovements().stream().map(GiftCardMovement::getKind).toList();
        assertEquals(java.util.List.of(GiftCardMovementKind.ISSUED, GiftCardMovementKind.RESERVED, GiftCardMovementKind.USED), kinds);
    }

    @Test
    void handle_aStripeFailureGivesTheGiftCardBalanceBack() {
        var card = giftCard("20.00");
        doThrow(new RuntimeException("Stripe indisponible")).when(checkoutProvider).write(any());

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(commandWithCard(3, "AB12")));

        assertEquals(new java.math.BigDecimal("20.00"), card.balance());
        assertEquals(WorkshopBookingState.EXPIRED, bookings.all().getLast().getState());
    }

    @Test
    void handle_refusesAnUnknownGiftCardCodeWithoutHoldingSeats() {
        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(commandWithCard(1, "NOPE")));

        assertTrue(bookings.all().isEmpty());
        verify(checkoutProvider, never()).write(any());
    }

    @Test
    void handle_aCardNeverPaysMoreThanItsBalance() {
        var card = giftCard("4.00");

        var result = requestWorkshopBooking().handle(commandWithCard(1, "AB12"));

        assertEquals(400, result.booking().getGiftCardCents());
        assertEquals(new java.math.BigDecimal("0.00"), card.balance());
    }

    private GiftCard giftCard(String amount) {
        var card = new GiftCard();
        card.setId(new GiftCardId("card"));
        card.setCode("AB12");
        card.setState(GiftCardState.ACTIVE);
        card.setInitialAmount(new java.math.BigDecimal(amount));
        card.setExpiresAt(now.plus(Duration.ofDays(30)));
        card.getMovements().add(new GiftCardMovement(GiftCardMovementKind.ISSUED, new java.math.BigDecimal(amount), null, now));
        return giftCards.write(card);
    }

    private RequestWorkshopBooking.Command commandWithCard(int seats, String code) {
        return new RequestWorkshopBooking.Command(sessionId, "Marie", "Curie", "marie@example.com", null, seats, code, true);
    }

    private RequestWorkshopBooking requestWorkshopBooking() {
        return new RequestWorkshopBooking(workshopSessionProvider, workshopVenueProvider, bookings, waitlist, giftCards,
                checkoutProvider, mailProvider, clock, URI.create("https://eosa.me"));
    }

    private RequestWorkshopBooking.Command command(String firstName, String lastName, String email) {
        return command(firstName, lastName, email, 1);
    }

    private RequestWorkshopBooking.Command command(String firstName, String lastName, String email, int seats) {
        return new RequestWorkshopBooking.Command(sessionId, firstName, lastName, email, "06 12 34 56 78", seats, null, true);
    }

    private WorkshopBooking existingBooking(String email, WorkshopBookingState state, Instant createdAt) {
        var booking = new WorkshopBooking();
        booking.setId(new WorkshopBookingId(email));
        booking.setSessionId(sessionId);
        booking.setFirstName("Inscrite");
        booking.setLastName("Existante");
        booking.setEmail(email);
        booking.setState(state);
        booking.setToken("token-" + email);
        booking.setCreatedAt(createdAt);
        return bookings.write(booking);
    }

}
