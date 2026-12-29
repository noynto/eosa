package me.noynto.eosa.event;

import org.junit.jupiter.api.Test;

import me.noynto.eosa.event.EventJewelPrices;

import java.time.Instant;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventTest {

    @Test
    void bookingOpensFourteenDaysBeforeAtTheSameParisTime() {
        var event = eventStartingAt(LocalDateTime.of(2026, 11, 14, 14, 0));

        assertEquals(
                LocalDateTime.of(2026, 10, 31, 14, 0),
                LocalDateTime.ofInstant(event.getBookingOpensAt(), Event.ZONE)
        );
    }

    @Test
    void bookingOpeningKeepsTheParisTimeAcrossDaylightSavingChange() {
        // Passage à l'heure d'hiver le 25 octobre 2026, entre l'ouverture et le début : 14 jours ≠ 336 heures.
        var event = eventStartingAt(LocalDateTime.of(2026, 10, 29, 14, 0));

        assertEquals(
                LocalDateTime.of(2026, 10, 15, 14, 0),
                LocalDateTime.ofInstant(event.getBookingOpensAt(), Event.ZONE)
        );
    }

    @Test
    void endsAtAddsTheDuration() {
        var event = new Event();
        event.setStartsAt(Instant.parse("2026-11-14T13:00:00Z"));
        event.setDurationMinutes(150);

        assertEquals(Instant.parse("2026-11-14T15:30:00Z"), event.getEndsAt());
    }

    @Test
    void isBookableBetweenTheOpeningAndTheStart() {
        var event = eventStartingAt(LocalDateTime.of(2026, 11, 14, 14, 0));
        event.setState(EventState.SCHEDULED);

        assertFalse(event.isBookable(event.getBookingOpensAt().minusSeconds(1)));
        assertTrue(event.isBookable(event.getBookingOpensAt()));
        assertTrue(event.isBookable(event.getStartsAt().minusSeconds(1)));
        assertFalse(event.isBookable(event.getStartsAt()));
    }

    @Test
    void isNotBookableHereWhenBookingsAreOnTheCollaboratorSite() {
        var event = eventStartingAt(LocalDateTime.of(2026, 11, 14, 14, 0));
        event.setState(EventState.SCHEDULED);
        event.setExternalBookingUrl("https://cafe.example/atelier");

        assertTrue(event.isBookedElsewhere());
        assertFalse(event.isBookable(event.getBookingOpensAt()));
    }

    @Test
    void normalizeExternalBookingUrlKeepsOnlyWebAddresses() {
        assertEquals(null, Event.normalizeExternalBookingUrl(" "));
        assertEquals("https://cafe.example/a?b=1", Event.normalizeExternalBookingUrl(" https://cafe.example/a?b=1 "));
        assertThrows(RuntimeException.class, () -> Event.normalizeExternalBookingUrl("ftp://cafe.example"));
        assertThrows(RuntimeException.class, () -> Event.normalizeExternalBookingUrl("cafe.example/atelier"));
        assertThrows(RuntimeException.class, () -> Event.normalizeExternalBookingUrl("https://"));
    }

    @Test
    void isNotBookableOnceCancelled() {
        var event = eventStartingAt(LocalDateTime.of(2026, 11, 14, 14, 0));
        event.setState(EventState.CANCELLED);

        assertFalse(event.isBookable(event.getBookingOpensAt().plusSeconds(1)));
    }

    @Test
    void checkCapacityAcceptsOneToTheMaximum() {
        assertDoesNotThrow(() -> Event.checkCapacity(1));
        assertDoesNotThrow(() -> Event.checkCapacity(Event.MAX_CAPACITY));
    }

    @Test
    void checkCapacityRefusesNothingZeroAndMoreThanTheMaximum() {
        assertThrows(RuntimeException.class, () -> Event.checkCapacity(null));
        assertThrows(RuntimeException.class, () -> Event.checkCapacity(0));
        assertThrows(RuntimeException.class, () -> Event.checkCapacity(Event.MAX_CAPACITY + 1));
    }

    @Test
    void checkDurationAcceptsTheBoundsAndRefusesWhatIsOutside() {
        assertDoesNotThrow(() -> Event.checkDuration(Event.MIN_DURATION_MINUTES));
        assertDoesNotThrow(() -> Event.checkDuration(Event.MAX_DURATION_MINUTES));
        assertThrows(RuntimeException.class, () -> Event.checkDuration(null));
        assertThrows(RuntimeException.class, () -> Event.checkDuration(Event.MIN_DURATION_MINUTES - 1));
        assertThrows(RuntimeException.class, () -> Event.checkDuration(Event.MAX_DURATION_MINUTES + 1));
    }

    @Test
    void checkBookingAmountAcceptsAnEmptyAmountAndValidOnes() {
        assertDoesNotThrow(() -> Event.checkBookingAmount(null));
        assertDoesNotThrow(() -> Event.checkBookingAmount(1000));
        assertDoesNotThrow(() -> Event.checkBookingAmount(EventJewelPrices.BRACELET_CENTS - 1));
    }

    @Test
    void checkBookingAmountRefusesWhatBreaksTheRule() {
        assertThrows(RuntimeException.class, () -> Event.checkBookingAmount(0));
        assertThrows(RuntimeException.class, () -> Event.checkBookingAmount(EventJewelPrices.BRACELET_CENTS));
    }

    @Test
    void anActivityNeedsADepositAndABlankNameRemovesIt() {
        var event = new Event();
        assertThrows(RuntimeException.class, () -> event.changeActivity("Yoga", null, 1500));

        event.setBookingAmountCents(1000);
        event.changeActivity("Yoga", "", 1500);
        assertEquals("Bijoux & Yoga", event.getEventName());
        assertEquals(2500, event.onlinePerPlaceCents());

        event.changeActivity(" ", "ignorée", 1500);
        assertEquals("Création de bijoux", event.getEventName());
        assertEquals(1000, event.onlinePerPlaceCents());
    }

    @Test
    void theCancellationDeadlineFollowsTheDelayOfTheSession() {
        var event = eventStartingAt(LocalDateTime.of(2026, 11, 14, 14, 0));
        assertEquals(event.getStartsAt().minusSeconds(72 * 3600), event.getCancellationDeadline());

        event.setCancellationHours(24);
        assertEquals(event.getStartsAt().minusSeconds(24 * 3600), event.getCancellationDeadline());
        assertThrows(RuntimeException.class, () -> Event.checkCancellationHours(-1));
    }

    @Test
    void eurosWritesWholeAndPartialAmounts() {
        assertEquals("23 €", EventJewelPrices.euros(2300));
        assertEquals("5,50 €", EventJewelPrices.euros(550));
    }

    private Event eventStartingAt(LocalDateTime parisTime) {
        var event = new Event();
        event.setStartsAt(parisTime.atZone(Event.ZONE).toInstant());
        return event;
    }

}
