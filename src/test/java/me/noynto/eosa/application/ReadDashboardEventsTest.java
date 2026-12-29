package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntryProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReadDashboardEventsTest {

    @Mock EventProvider eventProvider;
    @Mock CollaboratorProvider collaboratorProvider;
    @Mock EventBookingProvider bookingProvider;
    @Mock EventWaitlistEntryProvider waitlistProvider;

    private final Instant now = Instant.parse("2026-11-18T11:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final CollaboratorId collaboratorId = new CollaboratorId("collaborator");

    @BeforeEach
    void setUp() {
        var collaborator = new Collaborator();
        collaborator.setId(collaboratorId);
        collaborator.setName("Bar Le Comptoir");
        when(collaboratorProvider.read(collaboratorId)).thenReturn(Optional.of(collaborator));
        when(bookingProvider.readIds(any(), any(), any(), any())).thenAnswer(inv -> Stream.empty());
        when(waitlistProvider.readIds(any(), any(), any(), any())).thenAnswer(inv -> Stream.empty());
    }

    private Event event(String id, Instant startsAt, EventState state) {
        var event = new Event();
        event.setId(new EventId(id));
        event.setCollaboratorId(collaboratorId);
        event.setStartsAt(startsAt);
        event.setDurationMinutes(180);
        event.setCapacity(6);
        event.setState(state);
        when(eventProvider.read(event.getId())).thenReturn(Optional.of(event));
        return event;
    }

    @Test
    void handle_listsTheNextThreeScheduledSessionsStillToCome() {
        var past = event("past", now.minus(Duration.ofDays(2)), EventState.SCHEDULED);
        var cancelled = event("cancelled", now.plus(Duration.ofDays(1)), EventState.CANCELLED);
        var first = event("first", now.plus(Duration.ofDays(3)), EventState.SCHEDULED);
        var second = event("second", now.plus(Duration.ofDays(10)), EventState.SCHEDULED);
        var third = event("third", now.plus(Duration.ofDays(20)), EventState.SCHEDULED);
        var fourth = event("fourth", now.plus(Duration.ofDays(30)), EventState.SCHEDULED);
        when(eventProvider.readIds()).thenAnswer(inv ->
                Stream.of(past, cancelled, first, second, third, fourth).map(Event::getId));

        var overviews = new ReadDashboardEvents(eventProvider, collaboratorProvider, bookingProvider, waitlistProvider, clock)
                .handle().overviews();

        assertEquals(List.of("first", "second", "third"),
                overviews.stream().map(overview -> overview.event().getId().value()).toList());
        assertEquals("Bar Le Comptoir", overviews.getFirst().collaborator().getName());
        assertEquals(0, overviews.getFirst().occupiedPlaces());
    }

    @Test
    void handle_isEmptyWithoutUpcomingSession() {
        when(eventProvider.readIds()).thenAnswer(inv -> Stream.empty());

        assertEquals(0, new ReadDashboardEvents(eventProvider, collaboratorProvider, bookingProvider, waitlistProvider, clock)
                .handle().overviews().size());
    }

}
