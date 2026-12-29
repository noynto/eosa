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
class RequestEventBookingTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock CheckoutProvider checkoutProvider;
    @Mock MailProvider mailProvider;

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final EventId eventId = new EventId("event");
    private final CollaboratorId collaboratorId = new CollaboratorId("collaborator");
    private InMemoryEventBookings bookings;
    private InMemoryEventWaitlistEntries waitlist;
    private InMemoryGiftCards giftCards;
    private Event event;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryEventBookings();
        waitlist = new InMemoryEventWaitlistEntries();
        giftCards = new InMemoryGiftCards();
        event = new Event();
        event.setId(eventId);
        event.setCollaboratorId(collaboratorId);
        // Samedi 14 novembre 2026, 14 h 00 à Paris : réservations ouvertes depuis le 7 novembre.
        event.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        event.setDurationMinutes(120);
        event.setCapacity(4);
        event.setBookingAmountCents(1000);
        event.setState(EventState.SCHEDULED);
        var collaborator = new Collaborator();
        collaborator.setId(collaboratorId);
        collaborator.setName("Café des Arts");
        collaborator.setAddress("12 rue Stanislas");
        collaborator.setPostalCode("54000");
        collaborator.setCity("Nancy");
        when(eventProvider.read(eventId)).thenReturn(Optional.of(event));
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
        when(checkoutProvider.write(any())).thenAnswer(inv -> {
            Checkout checkout = inv.getArgument(0);
            var eventId = new CheckoutSessionId();
            eventId.setStripe("cs_test_1");
            var checkoutSession = new CheckoutSession();
            checkoutSession.setId(eventId);
            checkoutSession.setUri(URI.create("https://checkout.stripe.test/pay/cs_test_1"));
            checkout.setSession(checkoutSession);
            return checkout;
        });
    }

    @Test
    void handle_addsTheActivityOfTheCollaboratorToTheAmountToPay() {
        event.changeActivity("Yoga", null, 1500);

        var booking = requestEventBooking().handle(command("Marie", "Curie", "marie@example.com", 2)).booking();

        assertEquals(1500, booking.getUnitActivityAmountCents());
        assertEquals(5000, booking.totalCents());
        var checkout = org.mockito.ArgumentCaptor.forClass(Checkout.class);
        org.mockito.Mockito.verify(checkoutProvider).write(checkout.capture());
        assertEquals(2, checkout.getValue().getItems().size());
    }

    @Test
    void handle_holdsTheSeatsAndSendsThePersonToPay() {
        var result = requestEventBooking().handle(command(" Marie ", "Curie", "Marie@Example.com", 3));
        EventBooking booking = result.booking();

        assertEquals(EventBookingState.PENDING_PAYMENT, booking.getState());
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
        event.setBookingAmountCents(1500);

        requestEventBooking().handle(command("Marie", "Curie", "marie@example.com", 2));

        var checkout = ArgumentCaptor.forClass(Checkout.class);
        verify(checkoutProvider).write(checkout.capture());
        var item = checkout.getValue().getItems().getFirst();
        assertEquals(new java.math.BigDecimal("15.00"), item.getUnitPrice());
        assertEquals(2, item.getQuantity());
        assertEquals("marie@example.com", checkout.getValue().getCustomerEmail());
        assertEquals(now.plus(EventBooking.PAYMENT_SESSION_DURATION), checkout.getValue().getExpiresAt());
        assertEquals(bookings.all().getFirst().getId(), checkout.getValue().getEventBookingId());
    }

    @Test
    void handle_refusesWhenTheSessionIsFull() {
        existingBooking("a@example.com", EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1))).setSeats(3);
        existingBooking("b@example.com", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(5)));

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com")));
        verify(checkoutProvider, never()).write(any());
    }

    @Test
    void handle_countsAPendingBookingOnlyDuringThePaymentHold() {
        existingBooking("a@example.com", EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1))).setSeats(3);
        existingBooking("b@example.com", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(33)));

        EventBooking result = requestEventBooking().handle(command("Marie", "Curie", "marie@example.com")).booking();

        assertEquals(EventBookingState.PENDING_PAYMENT, result.getState());
    }

    @Test
    void handle_withdrawsTheLatestBookingWhenSimultaneousRequestsExceedTheCapacity() {
        // Une autre demande enregistrée au même moment, juste avant celle-ci, a pris la dernière place.
        existingBooking("a@example.com", EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1)));
        existingBooking("b@example.com", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofSeconds(1)));
        event.setCapacity(3);
        // Entre la vérification et l'écriture, une troisième demande passe devant.
        var concurrent = existingBooking("c@example.com", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMillis(1)));

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com")));
        var mine = bookings.all().stream().filter(booking -> "marie@example.com".equals(booking.getEmail())).findFirst().orElseThrow();
        assertEquals(EventBookingState.EXPIRED, mine.getState());
        assertEquals(EventBookingState.PENDING_PAYMENT, concurrent.getState());
    }

    @Test
    void handle_refusesASecondBookingForTheSameEmail() {
        existingBooking("marie@example.com", EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1)));

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "MARIE@example.com")));
    }

    @Test
    void handle_replacesAnUnconfirmedRequestOlderThanTheDelay() {
        var old = existingBooking("marie@example.com", EventBookingState.PENDING_PAYMENT, now.minus(Duration.ofMinutes(45)));

        EventBooking result = requestEventBooking().handle(command("Marie", "Curie", "marie@example.com")).booking();

        assertEquals(EventBookingState.EXPIRED, old.getState());
        assertEquals(EventBookingState.PENDING_PAYMENT, result.getState());
    }

    @Test
    void handle_refusesAnEmailMarkedAsNoShow() {
        var noShow = existingBooking("marie@example.com", EventBookingState.NO_SHOW, now.minus(Duration.ofDays(30)));
        noShow.setEventId(new EventId("an-old-event"));

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com")));
        verify(checkoutProvider, never()).write(any());
    }

    @Test
    void handle_releasesTheSeatsWhenThePaymentCannotBePrepared() {
        doThrow(new RuntimeException("Stripe")).when(checkoutProvider).write(any());

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com")));
        assertEquals(EventBookingState.EXPIRED, bookings.all().getFirst().getState());
    }

    @Test
    void handle_refusesBeforeTheBookingOpening() {
        event.setStartsAt(Instant.parse("2026-11-28T13:00:00Z"));

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com")));
    }

    @Test
    void handle_refusesAStartedSession() {
        event.setStartsAt(now.minus(Duration.ofMinutes(10)));

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com")));
    }

    @Test
    void handle_refusesASessionBookedOnTheCollaboratorSite() {
        event.setExternalBookingUrl("https://cafe.example/atelier");

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com")));
    }

    @Test
    void handle_refusesACancelledSession() {
        event.setState(EventState.CANCELLED);

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com")));
    }

    @Test
    void handle_refusesWithoutAcceptedConditions() {
        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(new RequestEventBooking.Command(
                eventId, "Marie", "Curie", "marie@example.com", null, 1, null, false
        )));
    }

    @Test
    void handle_refusesAnInvalidEmail() {
        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example")));
    }

    @Test
    void handle_refusesAnInvalidPhone() {
        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(new RequestEventBooking.Command(
                eventId, "Marie", "Curie", "marie@example.com", "<script>", 1, null, true
        )));
    }

    @Test
    void handle_refusesMoreSeatsThanTheLimitOrNone() {
        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com", 5)));
        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com", 0)));
    }

    @Test
    void handle_refusesMoreSeatsThanWhatIsLeft() {
        existingBooking("a@example.com", EventBookingState.CONFIRMED, now.minus(Duration.ofDays(1))).setSeats(3);

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(command("Marie", "Curie", "marie@example.com", 2)));
        assertEquals(EventBookingState.EXPIRED, bookings.all().getLast().getState());
    }

    @Test
    void handle_aFreeSessionHoldsThePlacesUntilTheEmailIsConfirmed() {
        event.setBookingAmountCents(null);

        var result = requestEventBooking().handle(commandWithCard(2, "IGNORED"));

        assertEquals(EventBookingState.PENDING_PAYMENT, result.booking().getState());
        assertEquals(null, result.paymentUri());
        assertEquals(0, result.booking().totalCents());
        assertEquals(0, result.booking().getGiftCardCents());
        verify(checkoutProvider, never()).write(any());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mailProvider).send(mail.capture());
        assertEquals("event-booking-confirmation-request", mail.getValue().template());
    }

    @Test
    void handle_aFreeSessionAllowsAtMostTwoPlacesPerAddress() {
        event.setBookingAmountCents(null);

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(commandWithCard(3, null)));
        verify(mailProvider, never()).send(any());
    }

    @Test
    void handle_aGiftCardPaysAPartAndStripeGetsACouponForIt() {
        var card = giftCard("20.00");

        var result = requestEventBooking().handle(commandWithCard(3, "ab-12"));

        // 3 places × 10 € = 30 € : 20 € par la carte, 10 € chez Stripe.
        assertEquals(EventBookingState.PENDING_PAYMENT, result.booking().getState());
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

        var result = requestEventBooking().handle(commandWithCard(2, "AB12"));

        assertEquals(EventBookingState.CONFIRMED, result.booking().getState());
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

        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(commandWithCard(3, "AB12")));

        assertEquals(new java.math.BigDecimal("20.00"), card.balance());
        assertEquals(EventBookingState.EXPIRED, bookings.all().getLast().getState());
    }

    @Test
    void handle_refusesAnUnknownGiftCardCodeWithoutHoldingSeats() {
        assertThrows(RuntimeException.class, () -> requestEventBooking().handle(commandWithCard(1, "NOPE")));

        assertTrue(bookings.all().isEmpty());
        verify(checkoutProvider, never()).write(any());
    }

    @Test
    void handle_aCardNeverPaysMoreThanItsBalance() {
        var card = giftCard("4.00");

        var result = requestEventBooking().handle(commandWithCard(1, "AB12"));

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

    private RequestEventBooking.Command commandWithCard(int seats, String code) {
        return new RequestEventBooking.Command(eventId, "Marie", "Curie", "marie@example.com", null, seats, code, true);
    }

    private RequestEventBooking requestEventBooking() {
        return new RequestEventBooking(eventProvider, collaboratorProvider, bookings, waitlist, giftCards,
                checkoutProvider, mailProvider, clock, URI.create("https://eosa.me"));
    }

    private RequestEventBooking.Command command(String firstName, String lastName, String email) {
        return command(firstName, lastName, email, 1);
    }

    private RequestEventBooking.Command command(String firstName, String lastName, String email, int seats) {
        return new RequestEventBooking.Command(eventId, firstName, lastName, email, "06 12 34 56 78", seats, null, true);
    }

    private EventBooking existingBooking(String email, EventBookingState state, Instant createdAt) {
        var booking = new EventBooking();
        booking.setId(new EventBookingId(email));
        booking.setEventId(eventId);
        booking.setFirstName("Inscrite");
        booking.setLastName("Existante");
        booking.setEmail(email);
        booking.setState(state);
        booking.setToken("token-" + email);
        booking.setCreatedAt(createdAt);
        return bookings.write(booking);
    }

}
