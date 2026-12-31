package me.noynto.eosa.application;

import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.service.EventPlaces;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

public record ReadEvents(
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventBookingProvider eventBookingProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        Clock clock
) {

    /**
     * Toutes les sessions, par date de début croissante, avec leur lieu et leurs places occupées.
     */
    public Result handle() {
        return new Result(eventProvider.readIds()
                .map(id -> overviewOf(eventProvider.read(id).orElseThrow()))
                .toList());
    }

    Overview overviewOf(Event event) {
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        Instant now = clock.instant();
        var bookings = eventBookingProvider
                .readIds(event.getId(), EventPlaces.OCCUPYING_STATES, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .toList();
        int occupiedPlaces = EventPlaces.occupied(bookings, now);
        int waitlistCount = (int) eventWaitlistEntryProvider.readIds(event.getId(), null, null, true).count();
        // Ce qui reste à verser au collaborateur une fois l'évènement passé.
        int dueCents = 0;
        if (event.hasActivity() && !event.isPaidOut() && event.getState() != EventState.CANCELLED && !event.getEndsAt().isAfter(now)) {
            dueCents = eventBookingProvider.readIds(event.getId(), null, null, null)
                    .map(id -> eventBookingProvider.read(id).orElseThrow())
                    .mapToInt(EventBooking::keptActivityCents)
                    .sum();
        }
        return new Overview(event, collaborator, occupiedPlaces, waitlistCount, dueCents);
    }

    public record Result(
            List<Overview> overviews
    ) {
    }

    public record Overview(
            Event event,
            Collaborator collaborator,
            int occupiedPlaces,
            int waitlistCount,
            int dueCents
    ) {
    }

}
