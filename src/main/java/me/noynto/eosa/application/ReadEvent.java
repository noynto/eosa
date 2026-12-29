package me.noynto.eosa.application;

import me.noynto.eosa.service.EventPlaces;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.time.Clock;
import java.time.Instant;

/**
 * Une session avec son lieu, ses places occupées et le nombre de personnes en liste d'attente.
 */
public record ReadEvent(
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventBookingProvider eventBookingProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        Clock clock
) {

    public Result handle(Command command) {
        if (command.eventId == null || command.eventId.value() == null) {
            throw new RuntimeException("L'identifiant de l'évènement est nécessaire.");
        }
        Event event = eventProvider.read(command.eventId())
                .orElseThrow(() -> new RuntimeException("L'évènement " + command.eventId.value() + " n'existe pas."));
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        Instant now = clock.instant();
        var bookings = eventBookingProvider
                .readIds(event.getId(), EventPlaces.OCCUPYING_STATES, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .toList();
        int waitlistCount = (int) eventWaitlistEntryProvider.readIds(event.getId(), null, null, true).count();
        return new Result(event, collaborator, EventPlaces.occupied(bookings, now), waitlistCount);
    }

    public record Command(
            EventId eventId
    ) {
    }

    public record Result(
            Event event,
            Collaborator collaborator,
            int occupiedPlaces,
            int waitlistCount
    ) {
    }

}
