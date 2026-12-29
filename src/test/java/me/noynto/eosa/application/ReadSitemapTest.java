package me.noynto.eosa.application;

import me.noynto.eosa.jewel.JewelProvider;
import me.noynto.eosa.jewel.JewelState;
import me.noynto.eosa.shared.JewelId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReadSitemapTest {

    @Mock JewelProvider jewelProvider;
    @Mock EventProvider eventProvider;

    private final Instant now = Instant.parse("2026-11-03T10:00:00Z");

    @Test
    void handle_listsPublishedJewelsAndSessionsNotEndedYet() {
        when(jewelProvider.readIds(Set.of(JewelState.PUBLISHED), Set.of()))
                .thenReturn(Stream.of(new JewelId("j1"), new JewelId("j2")));
        var ended = session("ended", now.minus(Duration.ofHours(3)), EventState.SCHEDULED);
        var inProgress = session("in-progress", now.minus(Duration.ofMinutes(30)), EventState.SCHEDULED);
        var cancelled = session("cancelled", now.plus(Duration.ofDays(2)), EventState.CANCELLED);
        when(eventProvider.readIds()).thenReturn(Stream.of(ended.getId(), inProgress.getId(), cancelled.getId()));
        for (var session : List.of(ended, inProgress, cancelled)) {
            when(eventProvider.read(session.getId())).thenReturn(Optional.of(session));
        }

        var result = new ReadSitemap(jewelProvider, eventProvider, Clock.fixed(now, ZoneOffset.UTC)).handle();

        assertEquals(List.of(new JewelId("j1"), new JewelId("j2")), result.jewelIds());
        assertEquals(List.of(inProgress.getId(), cancelled.getId()), result.eventIds());
    }

    private static Event session(String id, Instant startsAt, EventState state) {
        var session = new Event();
        session.setId(new EventId(id));
        session.setStartsAt(startsAt);
        session.setDurationMinutes(120);
        session.setState(state);
        return session;
    }

}
