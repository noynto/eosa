package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;

import java.util.EnumSet;
import java.util.List;

/**
 * Inscrites d'une session pour l'administration : toutes les réservations sauf les demandes jamais confirmées,
 * avec la session, dont dépend ce qu'on peut faire de chacune (annuler, pointer).
 */
public record ReadEventBookings(
        EventBookingProvider eventBookingProvider,
        EventProvider eventProvider
) {

    public Result handle(Command command) {
        if (command.eventId == null || command.eventId.value() == null) {
            throw new RuntimeException("L'identifiant de l'évènement est nécessaire.");
        }
        Event event = eventProvider.read(command.eventId())
                .orElseThrow(() -> new RuntimeException("L'évènement " + command.eventId.value() + " n'existe pas."));
        List<EventBooking> bookings = eventBookingProvider
                .readIds(event.getId(), EnumSet.complementOf(EnumSet.of(EventBookingState.EXPIRED)), null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .toList();
        return new Result(event, bookings);
    }

    public record Command(
            EventId eventId
    ) {
    }

    public record Result(
            Event event,
            List<EventBooking> bookings
    ) {
    }

}
