package me.noynto.eosa.application;

import me.noynto.eosa.checkout.Transfer;
import me.noynto.eosa.checkout.TransferProvider;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;

import java.time.Clock;

/**
 * Verse au collaborateur, après l'évènement, les montants de son activité encaissés par EOSA : un seul versement par
 * évènement, sans retenue de frais.
 */
public record PayWorkshopCollaborator(
        WorkshopSessionProvider workshopSessionProvider,
        WorkshopVenueProvider workshopVenueProvider,
        WorkshopBookingProvider workshopBookingProvider,
        TransferProvider transferProvider,
        Clock clock
) {

    public Result handle(Command command) {
        WorkshopSession session = workshopSessionProvider.read(command.workshopSessionId())
                .orElseThrow(() -> new RuntimeException("Cet évènement n'existe pas."));
        if (!session.hasActivity()) {
            throw new RuntimeException("Cet évènement n'a pas d'activité : il n'y a rien à verser.");
        }
        if (session.getState() == WorkshopSessionState.CANCELLED) {
            throw new RuntimeException("Cet évènement est annulé.");
        }
        if (session.getEndsAt().isAfter(clock.instant())) {
            throw new RuntimeException("Le versement se fait après l'évènement.");
        }
        if (session.isPaidOut()) {
            throw new RuntimeException("La part de cet évènement est déjà versée.");
        }

        String group = "workshop-" + session.getId().value();
        // Un transfert déjà fait (réponse perdue, base non écrite) est repris au lieu d'en faire un second.
        var existing = transferProvider.readIds(group).findFirst();
        Transfer transfer = existing.isPresent()
                ? transferProvider.read(existing.get()).orElseThrow()
                : transfer(session, group);

        session.markPaidOut(transfer.id(), transfer.amountCents(), clock.instant());
        return new Result(workshopSessionProvider.write(session));
    }

    private Transfer transfer(WorkshopSession session, String group) {
        WorkshopVenue venue = workshopVenueProvider.read(session.getVenueId()).orElseThrow();
        if (venue.getStripeAccountId() == null) {
            throw new RuntimeException("Le compte Stripe du collaborateur n'est pas renseigné.");
        }
        int amountCents = workshopBookingProvider.readIds(session.getId(), null, null, null)
                .map(id -> workshopBookingProvider.read(id).orElseThrow())
                .mapToInt(WorkshopBooking::keptActivityCents)
                .sum();
        if (amountCents <= 0) {
            throw new RuntimeException("Aucune réservation payée : il n'y a rien à verser.");
        }
        try {
            return transferProvider.write(new Transfer(null, venue.getStripeAccountId(), amountCents, group,
                    group + "-" + session.getPayoutAttempts()));
        } catch (RuntimeException e) {
            // Stripe rejoue un refus pour la même clé pendant 24 h : le prochain essai en prend une autre.
            session.setPayoutAttempts(session.getPayoutAttempts() + 1);
            workshopSessionProvider.write(session);
            throw e;
        }
    }

    public record Command(
            WorkshopSessionId workshopSessionId
    ) {
    }

    public record Result(
            WorkshopSession session
    ) {
    }

}
