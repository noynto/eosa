package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;

/**
 * Raccourci de fin d'atelier : marque présentes toutes les inscrites encore seulement « confirmées »,
 * sans toucher à celles déjà marquées présentes ou absentes.
 */
public record MarkAllEventBookingsAttended(
        EventBookingProvider eventBookingProvider,
        EventProvider eventProvider,
        Clock clock
) {

    public Result handle(Command command) {
        if (command.eventId == null || command.eventId.value() == null) {
            throw new RuntimeException("L'identifiant de l'évènement est nécessaire.");
        }
        Event event = eventProvider.read(command.eventId)
                .orElseThrow(() -> new RuntimeException("L'évènement " + command.eventId.value() + " n'existe pas."));
        Instant now = clock.instant();
        if (event.getState() == EventState.CANCELLED) {
            throw new RuntimeException("Cet évènement a été annulé.");
        }
        if (now.isBefore(event.getStartsAt())) {
            throw new RuntimeException("La séance n'a pas encore commencé.");
        }

        int marked = 0;
        var confirmedIds = eventBookingProvider
                .readIds(event.getId(), EnumSet.of(EventBookingState.CONFIRMED), null, null)
                .toList();
        for (var id : confirmedIds) {
            EventBooking eventBooking = eventBookingProvider.read(id).orElseThrow();
            eventBooking.setState(EventBookingState.ATTENDED);
            eventBookingProvider.write(eventBooking);
            marked++;
        }
        return new Result(marked);
    }

    /**
     * @param marked le nombre de participantes marquées présentes
     */
    public record Result(
            int marked
    ) {
    }

    public record Command(
            EventId eventId
    ) {
    }

}
