package me.noynto.eosa.application;

import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.shared.CollaboratorId;

import java.util.Comparator;
import java.util.List;

/** Les évènements d'un collaborateur, les plus récents d'abord, avec sa part de chacun. */
public record ReadCollaboratorEvents(
        EventProvider eventProvider,
        EventBookingProvider eventBookingProvider
) {

    public Result handle(Command command) {
        List<Row> rows = eventProvider.readIds()
                .map(id -> eventProvider.read(id).orElseThrow())
                .filter(event -> event.getCollaboratorId().equals(command.collaboratorId()))
                .sorted(Comparator.comparing(Event::getStartsAt).reversed())
                .map(event -> new Row(event, eventBookingProvider
                        .readIds(event.getId(), null, null, null)
                        .map(id -> eventBookingProvider.read(id).orElseThrow())
                        .mapToInt(EventBooking::keptActivityCents)
                        .sum()))
                .toList();
        return new Result(rows);
    }

    public record Command(
            CollaboratorId collaboratorId
    ) {
    }

    /** @param shareCents ce que les réservations laissent au collaborateur aujourd'hui */
    public record Row(
            Event event,
            int shareCents
    ) {
    }

    public record Result(
            List<Row> rows
    ) {
    }

}
