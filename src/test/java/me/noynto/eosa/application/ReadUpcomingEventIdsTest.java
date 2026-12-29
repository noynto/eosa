package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReadUpcomingEventIdsTest {

    final Instant now = Instant.parse("2026-11-20T10:00:00Z");
    final Clock clock = Clock.fixed(now, ZoneOffset.UTC);

    @Mock EventProvider eventProvider;

    @Test
    void handle_keepsScheduledSessionsThatHaveNotStartedInTheirOrder() {
        var started = event("started", now.minusSeconds(60), EventState.SCHEDULED);
        var cancelled = event("cancelled", now.plusSeconds(3600), EventState.CANCELLED);
        var first = event("first", now.plusSeconds(7200), EventState.SCHEDULED);
        var second = event("second", now.plusSeconds(86400), EventState.SCHEDULED);
        sessionsAre(started, cancelled, first, second);

        var ids = handle(5);

        assertEquals(List.of(new EventId("first"), new EventId("second")), ids);
    }

    @Test
    void handle_stopsAtTheLimit() {
        sessionsAre(
                event("a", now.plusSeconds(60), EventState.SCHEDULED),
                event("b", now.plusSeconds(120), EventState.SCHEDULED),
                event("c", now.plusSeconds(180), EventState.SCHEDULED)
        );

        assertEquals(List.of(new EventId("a"), new EventId("b")), handle(2));
    }

    @Test
    void handle_returnsNothingWhenNoSessionIsUpcoming() {
        sessionsAre(event("past", now.minusSeconds(60), EventState.SCHEDULED));

        assertEquals(List.of(), handle(3));
    }

    private List<EventId> handle(int limit) {
        return new ReadUpcomingEventIds(eventProvider, clock)
                .handle(new ReadUpcomingEventIds.Query(limit))
                .eventIds();
    }

    private void sessionsAre(Event... events) {
        when(eventProvider.readIds()).thenReturn(Stream.of(events).map(Event::getId));
        // La lecture s'arrête à la limite : les dernières sessions ne sont pas toujours lues.
        for (Event event : events) {
            lenient().when(eventProvider.read(event.getId())).thenReturn(Optional.of(event));
        }
    }

    private static Event event(String id, Instant startsAt, EventState state) {
        var event = new Event();
        event.setId(new EventId(id));
        event.setStartsAt(startsAt);
        event.setState(state);
        return event;
    }

}
