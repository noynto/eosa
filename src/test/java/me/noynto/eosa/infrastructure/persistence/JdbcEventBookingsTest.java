package me.noynto.eosa.infrastructure.persistence;

import me.noynto.eosa.application.CancelEventBookingByParticipant;
import me.noynto.eosa.application.ConfirmFreeEventBooking;
import me.noynto.eosa.application.RequestEventBooking;
import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardState;
import me.noynto.eosa.infrastructure.persistence.jdbc.JdbcConfiguration;
import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.shared.GiftCardId;
import me.noynto.eosa.event.EventType;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventRefundState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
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
class JdbcEventBookingsTest {

    private static JdbcConfiguration jdbc;
    private static JdbcPersistedEventBookings bookings;
    private static JdbcPersistedEvents events;
    private static JdbcPersistedCollaborators collaborators;
    private static JdbcPersistedEventWaitlistEntries waitlist;
    private static JdbcPersistedGiftCards giftCards;
    private static final List<EventBooking> created = new ArrayList<>();

    private final Instant now = Instant.now();
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);

    @BeforeAll
    static void connect() {
        String user = System.getenv().getOrDefault("EOSA_TEST_JDBC_USERNAME", "eosa");
        String password = System.getenv().getOrDefault("EOSA_TEST_JDBC_PASSWORD", "eosa");
        jdbc = new JdbcConfiguration(System.getenv("EOSA_TEST_JDBC_URL"), user, password);
        bookings = jdbc.eventBookings();
        events = jdbc.events();
        collaborators = jdbc.collaborators();
        waitlist = jdbc.eventWaitlistEntries();
        giftCards = jdbc.giftCards();
    }

    @AfterAll
    static void clean() {
        created.forEach(booking -> bookings.delete(booking.getId()));
    }

    @Test
    void write_persistsEveryFieldOfAPaidBookingAndTheAnonymizationRevokesTheLink() {
        var event = event(1000, 8);
        event.changeActivity("Yoga", "Séance douce", 1500);
        event.setCancellationHours(48);
        events.write(event);
        var reread = events.read(event.getId()).orElseThrow();
        assertEquals("Yoga", reread.getActivityName());
        assertEquals(EventType.COLLABORATION, reread.getType());
        assertEquals("Séance douce", reread.getActivityDescription());
        assertEquals(1500, reread.getActivityAmountCents());
        assertEquals(48, reread.getCancellationHours());
        var booking = booking(event, "marie@example.com", 3);
        booking.setUnitActivityAmountCents(1500);
        booking.setUnitBookingAmountCents(1000);
        booking.setStripeCheckoutSessionId("cs_test_x");
        booking.setGiftCardCents(500);
        booking.setState(EventBookingState.CANCELLED);
        booking.requestRefund(now);
        booking = bookings.write(booking);

        var read = bookings.read(booking.getId()).orElseThrow();
        assertEquals(3, read.getSeats());
        assertEquals(1000, read.getUnitBookingAmountCents());
        assertEquals(1500, read.getUnitActivityAmountCents());
        assertEquals(500, read.getGiftCardCents());
        assertEquals("cs_test_x", read.getStripeCheckoutSessionId());
        assertEquals(EventRefundState.DUE, read.getRefundState());
        assertTrue(bookings.readIdsByRefundState(Set.of(EventRefundState.DUE)).anyMatch(booking.getId()::equals));

        String originalToken = read.getToken();
        read.anonymize();
        bookings.write(read);
        var anonymized = bookings.read(booking.getId()).orElseThrow();
        assertNotEquals(originalToken, anonymized.getToken());
        assertEquals("Anonyme", anonymized.getFirstName());
        assertTrue(bookings.readIds(null, null, null, originalToken).findAny().isEmpty(),
                "l'ancien lien secret ne doit plus ouvrir la réservation");
        assertEquals(3, anonymized.getSeats());
        assertEquals(EventRefundState.DUE, anonymized.getRefundState());
    }

    @Test
    void write_persistsTheStripeAccountAndThePayout() {
        var event = event(1000, 8);
        event.changeActivity("Yoga", null, 1500);
        event.setPayoutAttempts(1);
        events.write(event);
        assertFalse(events.read(event.getId()).orElseThrow().isPaidOut());

        event.markPaidOut("tr_test", 4500, now);
        events.write(event);
        var reread = events.read(event.getId()).orElseThrow();
        assertEquals("tr_test", reread.getPayoutTransferId());
        assertEquals(4500, reread.getPayoutCents());
        assertEquals(1, reread.getPayoutAttempts());
        assertTrue(reread.isPaidOut());

        var collaborator = collaborators.read(event.getCollaboratorId()).orElseThrow();
        collaborator.setStripeAccountId("acct_test");
        collaborator.setContactEmail("contact@example.com");
        collaborator.setStripeSignupToken("token-" + collaborator.getId().value());
        collaborator.setStripeSignupExpiresAt(now);
        collaborators.write(collaborator);
        assertTrue(collaborators.read(collaborator.getId()).orElseThrow().getStripeSignupExpiresAt() != null);
        assertEquals("acct_test", collaborators.read(collaborator.getId()).orElseThrow().getStripeAccountId());
        assertEquals("contact@example.com", collaborators.read(collaborator.getId()).orElseThrow().getContactEmail());
        assertEquals(collaborator.getId(), collaborators.readIds(collaborator.getStripeSignupToken()).findFirst().orElseThrow());
    }

    @Test
    void aFreeBookingIsHeldUntilTheEmailLinkIsUsed() {
        var event = event(null, 8);
        var mails = mock(MailProvider.class);
        var request = new RequestEventBooking(events, collaborators, bookings, waitlist, giftCards,
                mock(CheckoutProvider.class), mails, clock, URI.create("https://eosa.me"));

        var result = request.handle(new RequestEventBooking.Command(
                event.getId(), "Marie", "Curie", "free@example.com", null, 2, null, true));
        created.add(result.booking());

        var held = bookings.read(result.booking().getId()).orElseThrow();
        assertEquals(EventBookingState.PENDING_PAYMENT, held.getState());
        assertEquals(2, held.getSeats());
        var mail = ArgumentCaptor.forClass(Mail.class);
        verify(mails).send(mail.capture());
        assertEquals("event-booking-confirmation-request", mail.getValue().template());

        var confirm = new ConfirmFreeEventBooking(bookings, events, collaborators, waitlist, mails, clock, URI.create("https://eosa.me"));
        var outcome = confirm.handle(new ConfirmFreeEventBooking.Command(held.getToken())).outcome();

        assertEquals(ConfirmFreeEventBooking.Outcome.CONFIRMED, outcome);
        var confirmed = bookings.read(result.booking().getId()).orElseThrow();
        assertEquals(EventBookingState.CONFIRMED, confirmed.getState());
        assertTrue(confirmed.getConfirmedAt() != null && confirmed.getConfirmationEmailSentAt() != null);
    }

    @Test
    void aGiftCardCoversTheBookingAndTheCancellationAsksForTheRefund() {
        var event = event(1000, 8);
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
        var request = new RequestEventBooking(events, collaborators, bookings, waitlist, giftCards,
                mock(CheckoutProvider.class), mails, clock, URI.create("https://eosa.me"));

        var result = request.handle(new RequestEventBooking.Command(
                event.getId(), "Marie", "Curie", "covered@example.com", null, 2, card.getCode(), true));
        created.add(result.booking());

        var confirmed = bookings.read(result.booking().getId()).orElseThrow();
        assertEquals(EventBookingState.CONFIRMED, confirmed.getState());
        assertEquals(2000, confirmed.getGiftCardCents());
        assertEquals(card.getId(), confirmed.getGiftCardId());
        assertEquals(0, new BigDecimal("80.00").compareTo(giftCards.read(card.getId()).orElseThrow().balance()));

        var cancel = new CancelEventBookingByParticipant(bookings, events, collaborators, waitlist, mails, clock, URI.create("https://eosa.me"));
        cancel.handle(new CancelEventBookingByParticipant.Command(confirmed.getToken()));

        var cancelled = bookings.read(confirmed.getId()).orElseThrow();
        assertEquals(EventBookingState.CANCELLED, cancelled.getState());
        assertEquals(EventRefundState.DUE, cancelled.getRefundState());
        assertTrue(bookings.readIdsByRefundState(EnumSet.of(EventRefundState.DUE)).anyMatch(confirmed.getId()::equals));
    }

    @Test
    void readIds_filtersBySessionStateAndEmailIgnoringCase() {
        var event = event(1000, 8);
        var other = event(1000, 8);
        bookings.write(booking(event, "Case@Example.com", 1));
        bookings.write(booking(other, "case@example.com", 1));

        assertEquals(1, bookings.readIds(event.getId(), Set.of(EventBookingState.CONFIRMED), "case@example.com", null).count());
        assertEquals(0, bookings.readIds(event.getId(), Set.of(EventBookingState.CANCELLED), null, null).count());
        assertEquals(Stream.of(1).count(), bookings.readIds(other.getId(), null, null, null).count());
    }

    private Event event(Integer amountCents, int capacity) {
        var collaborator = new Collaborator();
        collaborator.setName("Café d'essai");
        collaborator.setDescription("Café de test");
        collaborator.setAddress("1 rue Test");
        collaborator.setPostalCode("54000");
        collaborator.setCity("Nancy");
        collaborator.setDefaultCapacity(capacity);
        collaborator.setDefaultDurationMinutes(120);
        collaborator = collaborators.write(collaborator);
        var event = new Event();
        event.setCollaboratorId(collaborator.getId());
        event.setStartsAt(now.plus(Duration.ofDays(5)));
        event.setDurationMinutes(120);
        event.setCapacity(capacity);
        event.setState(EventState.SCHEDULED);
        event.setBookingAmountCents(amountCents);
        return events.write(event);
    }

    private EventBooking booking(Event event, String email, int seats) {
        var booking = new EventBooking();
        booking.setEventId(event.getId());
        booking.setFirstName("Marie");
        booking.setLastName("Curie");
        booking.setEmail(email);
        booking.setState(EventBookingState.CONFIRMED);
        booking.setSeats(seats);
        booking.setUnitBookingAmountCents(1000);
        booking.setToken("token-" + java.util.UUID.randomUUID());
        booking.setCreatedAt(now);
        booking.setConfirmedAt(now);
        created.add(booking);
        return booking;
    }

}
