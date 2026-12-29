package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;

import java.time.Clock;
import java.time.Instant;

/**
 * Marque une participante présente, dès le début de la séance. Corrige aussi une absence marquée par
 * erreur, ce qui lui rend la réservation en ligne.
 */
public record MarkEventBookingAttended(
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
        if (now.isBefore(event.getStartsAt())) {
            throw new RuntimeException("La séance n'a pas encore commencé.");
        }
        if (eventBooking.getState() != EventBookingState.CONFIRMED
                && eventBooking.getState() != EventBookingState.NO_SHOW
                && eventBooking.getState() != EventBookingState.ATTENDED) {
            throw new RuntimeException("Seule une réservation confirmée peut être marquée présente.");
        }

        eventBooking.setState(EventBookingState.ATTENDED);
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
