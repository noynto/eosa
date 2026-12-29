package me.noynto.eosa.application;

import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;

import java.time.Clock;

/**
 * Remboursement demandé à la main par l'administration : un geste commercial après le délai d'annulation ou une absence, ou
 * le nouvel essai d'un remboursement que Stripe a refusé. La tâche périodique l'exécute (Stripe, puis recrédit de la
 * carte cadeau) ; la réservation garde son état.
 */
public record RefundEventBooking(
        EventBookingProvider eventBookingProvider,
        Clock clock
) {

    public Result handle(Command command) {
        if (command.eventId == null || command.eventBookingId == null || command.eventBookingId.value() == null) {
            throw new RuntimeException("L'évènement et la réservation sont nécessaires.");
        }
        EventBooking eventBooking = eventBookingProvider.read(command.eventBookingId)
                .filter(booking -> booking.getEventId().equals(command.eventId()))
                .orElseThrow(() -> new RuntimeException("Cette réservation n'existe pas sur cet évènement."));
        if (eventBooking.getConfirmedAt() == null || eventBooking.totalCents() <= 0
                || eventBooking.getState() == EventBookingState.PENDING_PAYMENT
                || eventBooking.getState() == EventBookingState.EXPIRED) {
            throw new RuntimeException("Cette réservation n'a rien versé en ligne : il n'y a rien à rembourser.");
        }
        switch (eventBooking.getRefundState()) {
            case DUE -> throw new RuntimeException("Le remboursement de cette réservation est déjà en cours.");
            case DONE -> throw new RuntimeException("Cette réservation est déjà remboursée.");
            case NONE, FAILED -> {
                // Peut être demandé (ou redemandé après un échec).
            }
        }
        eventBooking.requestRefund(clock.instant());
        return new Result(eventBookingProvider.write(eventBooking));
    }

    public record Command(
            EventId eventId,
            EventBookingId eventBookingId
    ) {
    }

    public record Result(
            EventBooking booking
    ) {
    }

}
