package me.noynto.eosa.application;

import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

/**
 * Réservation retrouvée par le jeton de ses liens (confirmation, annulation), avec sa session et son lieu.
 */
public record ReadEventBooking(
        EventBookingProvider eventBookingProvider,
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider
) {

    public Result handle(Command command) {
        if (command.token == null || command.token.isBlank()) {
            throw new RuntimeException("Le lien de réservation est incomplet.");
        }
        EventBooking eventBooking = eventBookingProvider.readIds(null, null, null, command.token())
                .findFirst()
                .flatMap(eventBookingProvider::read)
                .orElseThrow(() -> new RuntimeException("Ce lien de réservation n'est pas valide."));
        Event event = eventProvider.read(eventBooking.getEventId()).orElseThrow();
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        return new Result(eventBooking, event, collaborator);
    }

    public record Command(
            String token
    ) {
    }

    public record Result(
            EventBooking booking,
            Event event,
            Collaborator collaborator
    ) {
    }

}
