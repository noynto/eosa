package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventWaitlistEntry;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LeaveEventWaitlistTest {

    private final Instant now = Instant.parse("2026-11-10T10:00:00Z");
    private final InMemoryEventWaitlistEntries waitlist = new InMemoryEventWaitlistEntries();

    @Test
    void handle_removesTheEntryOnlyOnce() {
        var entry = new EventWaitlistEntry();
        entry.setEventId(new EventId("event"));
        entry.setToken("token");
        entry.setCreatedAt(now.minus(Duration.ofDays(1)));
        waitlist.write(entry);

        new LeaveEventWaitlist(waitlist, Clock.fixed(now, ZoneOffset.UTC)).handle(new LeaveEventWaitlist.Command("token"));
        new LeaveEventWaitlist(waitlist, Clock.fixed(now.plus(Duration.ofHours(1)), ZoneOffset.UTC))
                .handle(new LeaveEventWaitlist.Command("token"));

        assertEquals(now, entry.getRemovedAt());
    }

    @Test
    void handle_throwsForAnUnknownToken() {
        assertThrows(RuntimeException.class, () ->
                new LeaveEventWaitlist(waitlist, Clock.fixed(now, ZoneOffset.UTC)).handle(new LeaveEventWaitlist.Command("other")));
    }

}
