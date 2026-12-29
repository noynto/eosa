package me.noynto.eosa.infrastructure.persistence;

import me.noynto.eosa.application.CancelWorkshopBookingByParticipant;
import me.noynto.eosa.application.ConfirmFreeWorkshopBooking;
import me.noynto.eosa.application.RequestWorkshopBooking;
import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardState;
import me.noynto.eosa.infrastructure.persistence.jdbc.JdbcConfiguration;
import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.shared.GiftCardId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopRefundState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Les réservations d'atelier contre un vrai PostgreSQL : ce que les fournisseurs en mémoire des autres tests ne
 * voient pas (colonnes oubliées dans une requête, états mal relus). Lancés seulement si {@code EOSA_TEST_JDBC_URL} est
 * défini, sur une base jetable : {@code EOSA_TEST_JDBC_URL=jdbc:postgresql://hôte:5432/eosa_test} avec, au besoin,
 * {@code EOSA_TEST_JDBC_USERNAME} et {@code EOSA_TEST_JDBC_PASSWORD} (« eosa » par défaut). Les migrations s'y appliquent.
 */
@EnabledIfEnvironmentVariable(named = "EOSA_TEST_JDBC_URL", matches = "jdbc:postgresql:.*")
class JdbcWorkshopBookingsTest {

    private static JdbcConfiguration jdbc;
    private static JdbcPersistedWorkshopBookings bookings;
    private static JdbcPersistedWorkshopSessions sessions;
    private static JdbcPersistedWorkshopVenues venues;
    private static JdbcPersistedWorkshopWaitlistEntries waitlist;
    private static JdbcPersistedGiftCards giftCards;
    private static final List<WorkshopBooking> created = new ArrayList<>();

    private final Instant now = Instant.now();
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);

    @BeforeAll
    static void connect() {
        String user = System.getenv().getOrDefault("EOSA_TEST_JDBC_USERNAME", "eosa");
        String password = System.getenv().getOrDefault("EOSA_TEST_JDBC_PASSWORD", "eosa");
        jdbc = new JdbcConfiguration(System.getenv("EOSA_TEST_JDBC_URL"), user, password);
        bookings = jdbc.workshopBookings();
        sessions = jdbc.workshopSessions();
        venues = jdbc.workshopVenues();
        waitlist = jdbc.workshopWaitlistEntries();
        giftCards = jdbc.giftCards();
    }

    @AfterAll
    static void clean() {
        created.forEach(booking -> bookings.delete(booking.getId()));
    }

    @Test
    void write_persistsEveryFieldOfAPaidBookingAndTheAnonymizationRevokesTheLink() {
        var session = session(1000, 8);
        session.changeActivity("Yoga", "Séance douce", 1500);
        session.setCancellationHours(48);
        sessions.write(session);
        var reread = sessions.read(session.getId()).orElseThrow();
        assertEquals("Yoga", reread.getActivityName());
        assertEquals("Séance douce", reread.getActivityDescription());
        assertEquals(1500, reread.getActivityAmountCents());
        assertEquals(48, reread.getCancellationHours());
        var booking = booking(session, "marie@example.com", 3);
        booking.setUnitActivityAmountCents(1500);
        booking.setUnitBookingAmountCents(1000);
        booking.setStripeCheckoutSessionId("cs_test_x");
        booking.setGiftCardCents(500);
        booking.setState(WorkshopBookingState.CANCELLED);
        booking.requestRefund(now);
        booking = bookings.write(booking);

        var read = bookings.read(booking.getId()).orElseThrow();
        assertEquals(3, read.getSeats());
        assertEquals(1000, read.getUnitBookingAmountCents());
        assertEquals(1500, read.getUnitActivityAmountCents());
        assertEquals(500, read.getGiftCardCents());
        assertEquals("cs_test_x", read.getStripeCheckoutSessionId());
        assertEquals(WorkshopRefundState.DUE, read.getRefundState());
        assertTrue(bookings.readIdsByRefundState(Set.of(WorkshopRefundState.DUE)).anyMatch(booking.getId()::equals));

        String originalToken = read.getToken();
        read.anonymize();
        bookings.write(read);
        var anonymized = bookings.read(booking.getId()).orElseThrow();
        assertNotEquals(originalToken, anonymized.getToken());
        assertEquals("Anonyme", anonymized.getFirstName());
        assertTrue(bookings.readIds(null, null, null, originalToken).findAny().isEmpty(),
                "l'ancien lien secret ne doit plus ouvrir la réservation");
        assertEquals(3, anonymized.getSeats());
        assertEquals(WorkshopRefundState.DUE, anonymized.getRefundState());
    }

    @Test
    void write_persistsTheStripeAccountAndThePayout() {
        var session = session(1000, 8);
        session.changeActivity("Yoga", null, 1500);
        session.setPayoutAttempts(1);
        sessions.write(session);
        assertFalse(sessions.read(session.getId()).orElseThrow().isPaidOut());

        session.markPaidOut("tr_test", 4500, now);
        sessions.write(session);
        var reread = sessions.read(session.getId()).orElseThrow();
        assertEquals("tr_test", reread.getPayoutTransferId());
        assertEquals(4500, reread.getPayoutCents());
        assertEquals(1, reread.getPayoutAttempts());
        assertTrue(reread.isPaidOut());

        var venue = venues.read(session.getVenueId()).orElseThrow();
        venue.setStripeAccountId("acct_test");
        venues.write(venue);
        assertEquals("acct_test", venues.read(venue.getId()).orElseThrow().getStripeAccountId());
    }

    @Test
    void aFreeBookingIsHeldUntilTheEmailLinkIsUsed() {
        var session = session(null, 8);
        var mails = mock(MailProvider.class);
        var request = new RequestWorkshopBooking(sessions, venues, bookings, waitlist, giftCards,
                mock(CheckoutProvider.class), mails, clock, URI.create("https://eosa.me"));

        var result = request.handle(new RequestWorkshopBooking.Command(
                session.getId(), "Marie", "Curie", "free@example.com", null, 2, null, true));
        created.add(result.booking());

        var held = bookings.read(result.booking().getId()).orElseThrow();
        assertEquals(WorkshopBookingState.PENDING_PAYMENT, held.getState());
        assertEquals(2, held.getSeats());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mails).send(mail.capture());
        assertEquals("workshop-booking-confirmation-request", mail.getValue().template());

        var confirm = new ConfirmFreeWorkshopBooking(bookings, sessions, venues, waitlist, mails, clock, URI.create("https://eosa.me"));
        var outcome = confirm.handle(new ConfirmFreeWorkshopBooking.Command(held.getToken())).outcome();

        assertEquals(ConfirmFreeWorkshopBooking.Outcome.CONFIRMED, outcome);
        var confirmed = bookings.read(result.booking().getId()).orElseThrow();
        assertEquals(WorkshopBookingState.CONFIRMED, confirmed.getState());
        assertTrue(confirmed.getConfirmedAt() != null && confirmed.getConfirmationEmailSentAt() != null);
    }

    @Test
    void aGiftCardCoversTheBookingAndTheCancellationAsksForTheRefund() {
        var session = session(1000, 8);
        var card = new GiftCard();
        card.setId(new GiftCardId(java.util.UUID.randomUUID().toString()));
        card.setCode("IT" + Long.toString(System.nanoTime(), 36).toUpperCase());
        card.setToken("gift-token-" + java.util.UUID.randomUUID());
        card.setState(GiftCardState.ACTIVE);
        card.setInitialAmount(new BigDecimal("100.00"));
        card.setExpiresAt(now.plus(Duration.ofDays(30)));
        card.getMovements().add(new GiftCardMovement(GiftCardMovementKind.ISSUED, new BigDecimal("100.00"), null, now));
        giftCards.write(card);
        var mails = mock(MailProvider.class);
        var request = new RequestWorkshopBooking(sessions, venues, bookings, waitlist, giftCards,
                mock(CheckoutProvider.class), mails, clock, URI.create("https://eosa.me"));

        var result = request.handle(new RequestWorkshopBooking.Command(
                session.getId(), "Marie", "Curie", "covered@example.com", null, 2, card.getCode(), true));
        created.add(result.booking());

        var confirmed = bookings.read(result.booking().getId()).orElseThrow();
        assertEquals(WorkshopBookingState.CONFIRMED, confirmed.getState());
        assertEquals(2000, confirmed.getGiftCardCents());
        assertEquals(card.getId(), confirmed.getGiftCardId());
        assertEquals(0, new BigDecimal("80.00").compareTo(giftCards.read(card.getId()).orElseThrow().balance()));

        var cancel = new CancelWorkshopBookingByParticipant(bookings, sessions, venues, waitlist, mails, clock, URI.create("https://eosa.me"));
        cancel.handle(new CancelWorkshopBookingByParticipant.Command(confirmed.getToken()));

        var cancelled = bookings.read(confirmed.getId()).orElseThrow();
        assertEquals(WorkshopBookingState.CANCELLED, cancelled.getState());
        assertEquals(WorkshopRefundState.DUE, cancelled.getRefundState());
        assertTrue(bookings.readIdsByRefundState(EnumSet.of(WorkshopRefundState.DUE)).anyMatch(confirmed.getId()::equals));
    }

    @Test
    void readIds_filtersBySessionStateAndEmailIgnoringCase() {
        var session = session(1000, 8);
        var other = session(1000, 8);
        bookings.write(booking(session, "Case@Example.com", 1));
        bookings.write(booking(other, "case@example.com", 1));

        assertEquals(1, bookings.readIds(session.getId(), Set.of(WorkshopBookingState.CONFIRMED), "case@example.com", null).count());
        assertEquals(0, bookings.readIds(session.getId(), Set.of(WorkshopBookingState.CANCELLED), null, null).count());
        assertEquals(Stream.of(1).count(), bookings.readIds(other.getId(), null, null, null).count());
    }

    private WorkshopSession session(Integer amountCents, int capacity) {
        var venue = new WorkshopVenue();
        venue.setName("Café d'essai");
        venue.setDescription("Café de test");
        venue.setAddress("1 rue Test");
        venue.setPostalCode("54000");
        venue.setCity("Nancy");
        venue.setDefaultCapacity(capacity);
        venue.setDefaultDurationMinutes(120);
        venue = venues.write(venue);
        var session = new WorkshopSession();
        session.setVenueId(venue.getId());
        session.setStartsAt(now.plus(Duration.ofDays(5)));
        session.setDurationMinutes(120);
        session.setCapacity(capacity);
        session.setState(WorkshopSessionState.SCHEDULED);
        session.setBookingAmountCents(amountCents);
        return sessions.write(session);
    }

    private WorkshopBooking booking(WorkshopSession session, String email, int seats) {
        var booking = new WorkshopBooking();
        booking.setSessionId(session.getId());
        booking.setFirstName("Marie");
        booking.setLastName("Curie");
        booking.setEmail(email);
        booking.setState(WorkshopBookingState.CONFIRMED);
        booking.setSeats(seats);
        booking.setUnitBookingAmountCents(1000);
        booking.setToken("token-" + java.util.UUID.randomUUID());
        booking.setCreatedAt(now);
        booking.setConfirmedAt(now);
        created.add(booking);
        return booking;
    }

}
