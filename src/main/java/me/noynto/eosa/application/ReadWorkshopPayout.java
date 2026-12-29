package me.noynto.eosa.application;

import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.checkout.ConnectedAccountProvider;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;

import java.time.Clock;

/** Où en est le versement de la part du collaborateur pour un évènement. */
public record ReadWorkshopPayout(
        WorkshopSessionProvider workshopSessionProvider,
        WorkshopVenueProvider workshopVenueProvider,
        WorkshopBookingProvider workshopBookingProvider,
        ConnectedAccountProvider connectedAccountProvider,
        Clock clock
) {

    public Result handle(Command command) {
        WorkshopSession session = workshopSessionProvider.read(command.workshopSessionId())
                .orElseThrow(() -> new RuntimeException("Cet évènement n'existe pas."));
        WorkshopVenue venue = workshopVenueProvider.read(session.getVenueId()).orElseThrow();
        int amountCents = workshopBookingProvider.readIds(session.getId(), null, null, null)
                .map(id -> workshopBookingProvider.read(id).orElseThrow())
                .mapToInt(WorkshopBooking::keptActivityCents)
                .sum();
        boolean ended = !session.getEndsAt().isAfter(clock.instant());
        boolean accountReady = false;
        boolean stripeUnavailable = false;
        // Stripe n'est interrogé que si un versement est possible.
        if (!session.isPaidOut() && ended && amountCents > 0 && venue.getStripeAccountId() != null) {
            try {
                accountReady = connectedAccountProvider.read(venue.getStripeAccountId())
                        .map(ConnectedAccount::transfersActive)
                        .orElse(false);
            } catch (RuntimeException e) {
                stripeUnavailable = true;
            }
        }
        return new Result(session, venue, amountCents, ended, accountReady, stripeUnavailable);
    }

    public record Command(
            WorkshopSessionId workshopSessionId
    ) {
    }

    /**
     * @param amountCents  ce que les réservations laissent au collaborateur aujourd'hui
     * @param accountReady son compte Stripe accepte les transferts ; non vérifié tant qu'il n'y a rien à verser
     */
    public record Result(
            WorkshopSession session,
            WorkshopVenue venue,
            int amountCents,
            boolean ended,
            boolean accountReady,
            boolean stripeUnavailable
    ) {
    }

}
