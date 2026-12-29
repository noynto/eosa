package me.noynto.eosa.application;

import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopBookingState;

import java.time.Clock;

/**
 * Remboursement demandé à la main par l'administration : un geste commercial après le délai d'annulation ou une absence, ou
 * le nouvel essai d'un remboursement que Stripe a refusé. La tâche périodique l'exécute (Stripe, puis recrédit de la
 * carte cadeau) ; la réservation garde son état.
 */
public record RefundWorkshopBooking(
        WorkshopBookingProvider workshopBookingProvider,
        Clock clock
) {

    public Result handle(Command command) {
        if (command.workshopSessionId == null || command.workshopBookingId == null || command.workshopBookingId.value() == null) {
            throw new RuntimeException("L'évènement et la réservation sont nécessaires.");
        }
        WorkshopBooking workshopBooking = workshopBookingProvider.read(command.workshopBookingId)
                .filter(booking -> booking.getSessionId().equals(command.workshopSessionId()))
                .orElseThrow(() -> new RuntimeException("Cette réservation n'existe pas sur cet évènement."));
        if (workshopBooking.getConfirmedAt() == null || workshopBooking.totalCents() <= 0
                || workshopBooking.getState() == WorkshopBookingState.PENDING_PAYMENT
                || workshopBooking.getState() == WorkshopBookingState.EXPIRED) {
            throw new RuntimeException("Cette réservation n'a rien versé en ligne : il n'y a rien à rembourser.");
        }
        switch (workshopBooking.getRefundState()) {
            case DUE -> throw new RuntimeException("Le remboursement de cette réservation est déjà en cours.");
            case DONE -> throw new RuntimeException("Cette réservation est déjà remboursée.");
            case NONE, FAILED -> {
                // Peut être demandé (ou redemandé après un échec).
            }
        }
        workshopBooking.requestRefund(clock.instant());
        return new Result(workshopBookingProvider.write(workshopBooking));
    }

    public record Command(
            WorkshopSessionId workshopSessionId,
            WorkshopBookingId workshopBookingId
    ) {
    }

    public record Result(
            WorkshopBooking booking
    ) {
    }

}
