package me.noynto.eosa.application;

import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopRefundState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;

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
public record ReadWorkshopActivityAmounts(
        WorkshopSessionProvider workshopSessionProvider,
        WorkshopVenueProvider workshopVenueProvider,
        WorkshopBookingProvider workshopBookingProvider,
        Clock clock
) {

    public Result handle(Command command) {
        YearMonth month = command.month() != null ? command.month() : YearMonth.now(clock.withZone(WorkshopSession.ZONE));
        List<Row> rows = new ArrayList<>();
        var paidStates = EnumSet.of(WorkshopBookingState.CONFIRMED, WorkshopBookingState.ATTENDED,
                WorkshopBookingState.NO_SHOW, WorkshopBookingState.CANCELLED);
        for (var sessionId : workshopSessionProvider.readIds().toList()) {
            WorkshopSession session = workshopSessionProvider.read(sessionId).orElseThrow();
            if (!session.hasActivity()
                    || !YearMonth.from(session.getStartsAt().atZone(WorkshopSession.ZONE)).equals(month)) {
                continue;
            }
            WorkshopVenue venue = workshopVenueProvider.read(session.getVenueId()).orElseThrow();
            int collectedCents = 0;
            int refundedCents = 0;
            int seats = 0;
            int unitCents = 0;
            for (var bookingId : workshopBookingProvider.readIds(session.getId(), paidStates, null, null).toList()) {
                WorkshopBooking booking = workshopBookingProvider.read(bookingId).orElseThrow();
                if (!booking.hasPaidOnline()) {
                    continue;
                }
                collectedCents += booking.getSeats() * booking.getUnitActivityAmountCents();
                // Le montant par place est celui des réservations, pas celui que la session affiche aujourd'hui.
                unitCents = booking.getUnitActivityAmountCents();
                // Un remboursement demandé, en échec ou fait n'est plus un montant gardé : la personne a droit au
                // remboursement (la part carte cadeau est rendue aussi).
                if (booking.getRefundState() == WorkshopRefundState.DONE || booking.getRefundState() == WorkshopRefundState.DUE
                        || booking.getRefundState() == WorkshopRefundState.FAILED) {
                    refundedCents += booking.getSeats() * booking.getUnitActivityAmountCents();
                } else {
                    seats += booking.getSeats();
                }
            }
            rows.add(new Row(venue.getName(), session.getActivityName(), session.getStartsAt().atZone(WorkshopSession.ZONE).toLocalDate().toString(),
                    session.getState() == WorkshopSessionState.CANCELLED, unitCents,
                    seats, collectedCents, refundedCents, session.isPaidOut() ? session.getPayoutCents() : 0));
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
            String venueName,
            String activityName,
            String date,
            boolean sessionCancelled,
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
