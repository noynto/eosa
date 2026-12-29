package me.noynto.eosa.application;

import me.noynto.eosa.service.EventPlaces;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/** Les prochaines sessions d'atelier à venir et non annulées, par date croissante, avec leurs places occupées. */
public record ReadDashboardEvents(
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventBookingProvider eventBookingProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        Clock clock
) {

    static final int COUNT = 3;

    public Result handle() {
        Instant now = clock.instant();
        return new Result(eventProvider.readIds()
                .map(id -> eventProvider.read(id).orElseThrow())
                .filter(event -> event.getState() == EventState.SCHEDULED)
                .filter(event -> event.getEndsAt().isAfter(now))
                .limit(COUNT)
                .map(event -> overviewOf(event, now))
                .toList());
    }

    private Overview overviewOf(Event event, Instant now) {
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        var bookings = eventBookingProvider
                .readIds(event.getId(), EventPlaces.OCCUPYING_STATES, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .toList();
        int occupiedPlaces = EventPlaces.occupied(bookings, now);
        int waitlistCount = (int) eventWaitlistEntryProvider.readIds(event.getId(), null, null, true).count();
        return new Overview(event, collaborator, occupiedPlaces, waitlistCount);
    }

    public record Result(
            List<Overview> overviews
    ) {
    }

    public record Overview(
            Event event,
            Collaborator collaborator,
            int occupiedPlaces,
            int waitlistCount
    ) {
    }

}
