package me.noynto.eosa.application;

import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventRefundState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Les montants des activités encaissés pour les évènements d'un mois, évènement par évènement, nets des
 * remboursements : c'est ce qu'EOSA reverse à chaque collaborateur, depuis la page de l'évènement ou hors du site.
 * La colonne « versé » évite de payer deux fois.
 */
public record ReadEventActivityAmounts(
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventBookingProvider eventBookingProvider,
        Clock clock
) {

    public Result handle(Command command) {
        YearMonth month = command.month() != null ? command.month() : YearMonth.now(clock.withZone(Event.ZONE));
        List<Row> rows = new ArrayList<>();
        var paidStates = EnumSet.of(EventBookingState.CONFIRMED, EventBookingState.ATTENDED,
                EventBookingState.NO_SHOW, EventBookingState.CANCELLED);
        for (var eventId : eventProvider.readIds().toList()) {
            Event event = eventProvider.read(eventId).orElseThrow();
            if (!event.hasActivity()
                    || !YearMonth.from(event.getStartsAt().atZone(Event.ZONE)).equals(month)) {
                continue;
            }
            Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
            int collectedCents = 0;
            int refundedCents = 0;
            int seats = 0;
            int unitCents = 0;
            for (var bookingId : eventBookingProvider.readIds(event.getId(), paidStates, null, null).toList()) {
                EventBooking booking = eventBookingProvider.read(bookingId).orElseThrow();
                if (!booking.hasPaidOnline()) {
                    continue;
                }
                collectedCents += booking.getSeats() * booking.getUnitActivityAmountCents();
                // Le montant par place est celui des réservations, pas celui que la session affiche aujourd'hui.
                unitCents = booking.getUnitActivityAmountCents();
                // Un remboursement demandé, en échec ou fait n'est plus un montant gardé : la personne a droit au
                // remboursement (la part carte cadeau est rendue aussi).
                if (booking.getRefundState() == EventRefundState.DONE || booking.getRefundState() == EventRefundState.DUE
                        || booking.getRefundState() == EventRefundState.FAILED) {
                    refundedCents += booking.getSeats() * booking.getUnitActivityAmountCents();
                } else {
                    seats += booking.getSeats();
                }
            }
            rows.add(new Row(collaborator.getName(), event.getActivityName(), event.getStartsAt().atZone(Event.ZONE).toLocalDate().toString(),
                    event.getState() == EventState.CANCELLED, unitCents,
                    seats, collectedCents, refundedCents, event.isPaidOut() ? event.getPayoutCents() : 0));
        }
        return new Result(month, rows);
    }

    public record Command(
            YearMonth month
    ) {
    }

    /**
     * @param seats          places dont le montant est gardé
     * @param collectedCents montants d'activité versés en ligne (carte bancaire et carte cadeau)
     * @param refundedCents  montants remboursés ou en cours de remboursement
     * @param paidOutCents   montant déjà versé par Stripe
     */
    public record Row(
            String collaboratorName,
            String activityName,
            String date,
            boolean eventCancelled,
            int unitCents,
            int seats,
            int collectedCents,
            int refundedCents,
            int paidOutCents
    ) {
        public int netCents() {
            return collectedCents - refundedCents;
        }
    }

    public record Result(
            YearMonth month,
            List<Row> rows
    ) {
    }

}
