package me.noynto.eosa.application;

import me.noynto.eosa.checkout.Checkout;
import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.checkout.CheckoutSession;
import me.noynto.eosa.shared.CheckoutSessionId;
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

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final WorkshopSessionId sessionId = new WorkshopSessionId("session");
    private final WorkshopVenueId venueId = new WorkshopVenueId("venue");
    private InMemoryWorkshopBookings bookings;
    private WorkshopSession session;

    @BeforeEach
    void setUp() {
        bookings = new InMemoryWorkshopBookings();
        session = new WorkshopSession();
        session.setId(sessionId);
        session.setVenueId(venueId);
        // Samedi 14 novembre 2026, 14 h 00 à Paris : réservations ouvertes depuis le 7 novembre.
        session.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        session.setDurationMinutes(120);
        session.setCapacity(4);
        session.setBookingAmountKind(WorkshopBookingAmountKind.DEPOSIT);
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
    void handle_holdsTheSeatsAndSendsThePersonToPay() {
        var result = requestWorkshopBooking().handle(command(" Marie ", "Curie", "Marie@Example.com", 3));
        WorkshopBooking booking = result.booking();

        assertEquals(WorkshopBookingState.PENDING_PAYMENT, booking.getState());
        assertEquals("Marie", booking.getFirstName());
        assertEquals(now, booking.getCreatedAt());
        assertEquals(3, booking.getSeats());
        assertEquals(WorkshopBookingAmountKind.DEPOSIT, booking.getBookingAmountKind());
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
                sessionId, "Marie", "Curie", "marie@example.com", null, 1, false
        )));
    }

    @Test
    void handle_refusesAnInvalidEmail() {
        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example")));
    }

    @Test
    void handle_refusesAnInvalidPhone() {
        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(new RequestWorkshopBooking.Command(
                sessionId, "Marie", "Curie", "marie@example.com", "<script>", 1, true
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
    void handle_refusesASessionWithoutAmount() {
        session.setBookingAmountCents(null);

        assertThrows(RuntimeException.class, () -> requestWorkshopBooking().handle(command("Marie", "Curie", "marie@example.com")));
        verify(checkoutProvider, never()).write(any());
    }

    private RequestWorkshopBooking requestWorkshopBooking() {
        return new RequestWorkshopBooking(workshopSessionProvider, workshopVenueProvider, bookings, checkoutProvider, clock);
    }

    private RequestWorkshopBooking.Command command(String firstName, String lastName, String email) {
        return command(firstName, lastName, email, 1);
    }

    private RequestWorkshopBooking.Command command(String firstName, String lastName, String email, int seats) {
        return new RequestWorkshopBooking.Command(sessionId, firstName, lastName, email, "06 12 34 56 78", seats, true);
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
