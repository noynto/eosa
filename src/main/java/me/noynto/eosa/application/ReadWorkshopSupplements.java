package me.noynto.eosa.application;

import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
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
 * Les suppléments encaissés pour les sessions d'un mois, session par session, nets des remboursements. Le café facture
 * EOSA après coup : cette lecture sert à contrôler sa facture. Le site ne produit ni facture ni reversement.
 */
public record ReadWorkshopSupplements(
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
            if (session.getBookingAmountKind() != WorkshopBookingAmountKind.SUPPLEMENT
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
                collectedCents += booking.totalCents();
                // Le montant par place est celui des réservations, pas celui que la session affiche aujourd'hui.
                unitCents = booking.getUnitBookingAmountCents();
                // Un remboursement demandé, en échec ou fait n'est plus un supplément gardé : la personne a droit au
                // remboursement (la part carte cadeau est rendue aussi).
                if (booking.getRefundState() == WorkshopRefundState.DONE || booking.getRefundState() == WorkshopRefundState.DUE
                        || booking.getRefundState() == WorkshopRefundState.FAILED) {
                    refundedCents += booking.totalCents();
                } else {
                    seats += booking.getSeats();
                }
            }
            rows.add(new Row(venue.getName(), session.getStartsAt().atZone(WorkshopSession.ZONE).toLocalDate().toString(),
                    session.getState() == WorkshopSessionState.CANCELLED, unitCents,
                    seats, collectedCents, refundedCents));
        }
        return new Result(month, rows);
    }

    public record Command(
            YearMonth month
    ) {
    }

    /**
     * @param seats          places dont le supplément est gardé
     * @param collectedCents suppléments versés en ligne (carte bancaire et carte cadeau)
     * @param refundedCents  suppléments remboursés ou en cours de remboursement
     */
    public record Row(
            String venueName,
            String date,
            boolean sessionCancelled,
            int unitCents,
            int seats,
            int collectedCents,
            int refundedCents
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
