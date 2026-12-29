package me.noynto.eosa.event;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventWaitlistEntryTest {

    private final Instant now = Instant.parse("2026-11-21T12:00:00Z");

    @Test
    void canBeEmailed_whenNothingWasSentYet() {
        assertTrue(new EventWaitlistEntry().canBeEmailed(now));
    }

    @Test
    void canBeEmailed_isFalseLessThanTheDelayAfterTheLastEmail() {
        var entry = new EventWaitlistEntry();
        entry.setLastNotifiedAt(now.minus(EventWaitlistEntry.MIN_DELAY_BETWEEN_EMAILS).plusSeconds(1));

        assertFalse(entry.canBeEmailed(now));
    }

    @Test
    void canBeEmailed_isTrueExactlyAtTheDelayAndAfter() {
        var entry = new EventWaitlistEntry();
        entry.setLastNotifiedAt(now.minus(EventWaitlistEntry.MIN_DELAY_BETWEEN_EMAILS));
        assertTrue(entry.canBeEmailed(now));

        entry.setLastNotifiedAt(now.minus(Duration.ofDays(2)));
        assertTrue(entry.canBeEmailed(now));
    }

}
