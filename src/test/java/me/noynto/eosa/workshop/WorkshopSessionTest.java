package me.noynto.eosa.workshop;

import org.junit.jupiter.api.Test;

import me.noynto.eosa.workshop.WorkshopJewelPrices;

import java.time.Instant;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkshopSessionTest {

    @Test
    void bookingOpensFourteenDaysBeforeAtTheSameParisTime() {
        var session = sessionStartingAt(LocalDateTime.of(2026, 11, 14, 14, 0));

        assertEquals(
                LocalDateTime.of(2026, 10, 31, 14, 0),
                LocalDateTime.ofInstant(session.getBookingOpensAt(), WorkshopSession.ZONE)
        );
    }

    @Test
    void bookingOpeningKeepsTheParisTimeAcrossDaylightSavingChange() {
        // Passage à l'heure d'hiver le 25 octobre 2026, entre l'ouverture et le début : 14 jours ≠ 336 heures.
        var session = sessionStartingAt(LocalDateTime.of(2026, 10, 29, 14, 0));

        assertEquals(
                LocalDateTime.of(2026, 10, 15, 14, 0),
                LocalDateTime.ofInstant(session.getBookingOpensAt(), WorkshopSession.ZONE)
        );
    }

    @Test
    void endsAtAddsTheDuration() {
        var session = new WorkshopSession();
        session.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        session.setDurationMinutes(150);

        assertEquals(Instant.parse("2026-11-14T15:30:00Z"), session.getEndsAt());
    }

    @Test
    void isBookableBetweenTheOpeningAndTheStart() {
        var session = sessionStartingAt(LocalDateTime.of(2026, 11, 14, 14, 0));
        session.setState(WorkshopSessionState.SCHEDULED);

        assertFalse(session.isBookable(session.getBookingOpensAt().minusSeconds(1)));
        assertTrue(session.isBookable(session.getBookingOpensAt()));
        assertTrue(session.isBookable(session.getStartsAt().minusSeconds(1)));
        assertFalse(session.isBookable(session.getStartsAt()));
    }

    @Test
    void isNotBookableHereWhenBookingsAreOnTheVenueSite() {
        var session = sessionStartingAt(LocalDateTime.of(2026, 11, 14, 14, 0));
        session.setState(WorkshopSessionState.SCHEDULED);
        session.setExternalBookingUrl("https://cafe.example/atelier");

        assertTrue(session.isBookedElsewhere());
        assertFalse(session.isBookable(session.getBookingOpensAt()));
    }

    @Test
    void normalizeExternalBookingUrlKeepsOnlyWebAddresses() {
        assertEquals(null, WorkshopSession.normalizeExternalBookingUrl(" "));
        assertEquals("https://cafe.example/a?b=1", WorkshopSession.normalizeExternalBookingUrl(" https://cafe.example/a?b=1 "));
        assertThrows(RuntimeException.class, () -> WorkshopSession.normalizeExternalBookingUrl("ftp://cafe.example"));
        assertThrows(RuntimeException.class, () -> WorkshopSession.normalizeExternalBookingUrl("cafe.example/atelier"));
        assertThrows(RuntimeException.class, () -> WorkshopSession.normalizeExternalBookingUrl("https://"));
    }

    @Test
    void isNotBookableOnceCancelled() {
        var session = sessionStartingAt(LocalDateTime.of(2026, 11, 14, 14, 0));
        session.setState(WorkshopSessionState.CANCELLED);

        assertFalse(session.isBookable(session.getBookingOpensAt().plusSeconds(1)));
    }

    @Test
    void checkCapacityAcceptsOneToTheMaximum() {
        assertDoesNotThrow(() -> WorkshopSession.checkCapacity(1));
        assertDoesNotThrow(() -> WorkshopSession.checkCapacity(WorkshopSession.MAX_CAPACITY));
    }

    @Test
    void checkCapacityRefusesNothingZeroAndMoreThanTheMaximum() {
        assertThrows(RuntimeException.class, () -> WorkshopSession.checkCapacity(null));
        assertThrows(RuntimeException.class, () -> WorkshopSession.checkCapacity(0));
        assertThrows(RuntimeException.class, () -> WorkshopSession.checkCapacity(WorkshopSession.MAX_CAPACITY + 1));
    }

    @Test
    void checkDurationAcceptsTheBoundsAndRefusesWhatIsOutside() {
        assertDoesNotThrow(() -> WorkshopSession.checkDuration(WorkshopSession.MIN_DURATION_MINUTES));
        assertDoesNotThrow(() -> WorkshopSession.checkDuration(WorkshopSession.MAX_DURATION_MINUTES));
        assertThrows(RuntimeException.class, () -> WorkshopSession.checkDuration(null));
        assertThrows(RuntimeException.class, () -> WorkshopSession.checkDuration(WorkshopSession.MIN_DURATION_MINUTES - 1));
        assertThrows(RuntimeException.class, () -> WorkshopSession.checkDuration(WorkshopSession.MAX_DURATION_MINUTES + 1));
    }

    @Test
    void checkBookingAmountAcceptsAnEmptyAmountAndValidOnes() {
        assertDoesNotThrow(() -> WorkshopSession.checkBookingAmount(null));
        assertDoesNotThrow(() -> WorkshopSession.checkBookingAmount(1000));
        assertDoesNotThrow(() -> WorkshopSession.checkBookingAmount(WorkshopJewelPrices.BRACELET_CENTS - 1));
    }

    @Test
    void checkBookingAmountRefusesWhatBreaksTheRule() {
        assertThrows(RuntimeException.class, () -> WorkshopSession.checkBookingAmount(0));
        assertThrows(RuntimeException.class, () -> WorkshopSession.checkBookingAmount(WorkshopJewelPrices.BRACELET_CENTS));
    }

    @Test
    void anActivityNeedsADepositAndABlankNameRemovesIt() {
        var session = new WorkshopSession();
        assertThrows(RuntimeException.class, () -> session.changeActivity("Yoga", null, 1500));

        session.setBookingAmountCents(1000);
        session.changeActivity("Yoga", "", 1500);
        assertEquals("Bijoux & Yoga", session.getEventName());
        assertEquals(2500, session.onlinePerPlaceCents());

        session.changeActivity(" ", "ignorée", 1500);
        assertEquals("Création de bijoux", session.getEventName());
        assertEquals(1000, session.onlinePerPlaceCents());
    }

    @Test
    void theCancellationDeadlineFollowsTheDelayOfTheSession() {
        var session = sessionStartingAt(LocalDateTime.of(2026, 11, 14, 14, 0));
        assertEquals(session.getStartsAt().minusSeconds(72 * 3600), session.getCancellationDeadline());

        session.setCancellationHours(24);
        assertEquals(session.getStartsAt().minusSeconds(24 * 3600), session.getCancellationDeadline());
        assertThrows(RuntimeException.class, () -> WorkshopSession.checkCancellationHours(-1));
    }

    @Test
    void eurosWritesWholeAndPartialAmounts() {
        assertEquals("23 €", WorkshopJewelPrices.euros(2300));
        assertEquals("5,50 €", WorkshopJewelPrices.euros(550));
    }

    private WorkshopSession sessionStartingAt(LocalDateTime parisTime) {
        var session = new WorkshopSession();
        session.setStartsAt(parisTime.atZone(WorkshopSession.ZONE).toInstant());
        return session;
    }

}
