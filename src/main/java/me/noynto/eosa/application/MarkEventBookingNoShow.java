package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventDates;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;

import java.time.Clock;
import java.time.Instant;

/**
 * Marque une participante absente, à partir de 30 minutes après le début (tolérance pour les retards).
 * Son adresse e-mail ne peut alors plus réserver en ligne.
 */
public record MarkEventBookingNoShow(
        EventBookingProvider eventBookingProvider,
        EventProvider eventProvider,
        Clock clock
) {

    public Result handle(Command command) {
        if (command.eventId == null || command.eventBookingId == null || command.eventBookingId.value() == null) {
            throw new RuntimeException("L'évènement et la réservation sont nécessaires.");
        }
        EventBooking eventBooking = eventBookingProvider.read(command.eventBookingId)
                .filter(booking -> booking.getEventId().equals(command.eventId()))
                .orElseThrow(() -> new RuntimeException("Cette réservation n'existe pas sur cet évènement."));
        Event event = eventProvider.read(command.eventId)
                .orElseThrow(() -> new RuntimeException("L'évènement " + command.eventId.value() + " n'existe pas."));
        Instant now = clock.instant();
        if (event.getState() == EventState.CANCELLED) {
            throw new RuntimeException("Cet évènement a été annulé.");
        }
        Instant noShowFrom = event.getStartsAt().plus(EventBooking.NO_SHOW_GRACE_PERIOD);
        if (now.isBefore(noShowFrom)) {
            throw new RuntimeException("Une absence ne peut être marquée qu'à partir de " + EventDates.time(noShowFrom) + ".");
        }
        if (eventBooking.getState() != EventBookingState.CONFIRMED
                && eventBooking.getState() != EventBookingState.ATTENDED
                && eventBooking.getState() != EventBookingState.NO_SHOW) {
            throw new RuntimeException("Seule une réservation confirmée peut être marquée absente.");
        }

        eventBooking.setState(EventBookingState.NO_SHOW);
        return new Result(eventBookingProvider.write(eventBooking));
    }

    public record Result(
            EventBooking booking
    ) {
    }

    public record Command(
            EventId eventId,
            EventBookingId eventBookingId
    ) {
    }

}
