package me.noynto.eosa.application;

import me.noynto.eosa.checkout.Transfer;
import me.noynto.eosa.checkout.TransferProvider;
import me.noynto.eosa.checkout.TransferRefusedException;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import java.time.Clock;

/**
 * Verse au collaborateur, après l'évènement, les montants de son activité encaissés par EOSA : un seul versement par
 * évènement, sans retenue de frais.
 */
public record PayEventCollaborator(
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventBookingProvider eventBookingProvider,
        TransferProvider transferProvider,
        Clock clock
) {

    public Result handle(Command command) {
        Event event = eventProvider.read(command.eventId())
                .orElseThrow(() -> new RuntimeException("Cet évènement n'existe pas."));
        if (!event.hasActivity()) {
            throw new RuntimeException("Cet évènement n'a pas d'activité : il n'y a rien à verser.");
        }
        if (event.getState() == EventState.CANCELLED) {
            throw new RuntimeException("Cet évènement est annulé.");
        }
        if (event.getEndsAt().isAfter(clock.instant())) {
            throw new RuntimeException("Le versement se fait après l'évènement.");
        }
        if (event.isPaidOut()) {
            throw new RuntimeException("La part de cet évènement est déjà versée.");
        }

        String group = "event-" + event.getId().value();
        // Un transfert déjà fait (réponse perdue, base non écrite) est repris au lieu d'en faire un second.
        var existing = transferProvider.readIds(group).findFirst();
        Transfer transfer = existing.isPresent()
                ? transferProvider.read(existing.get()).orElseThrow()
                : transfer(event, group);

        event.markPaidOut(transfer.id(), transfer.amountCents(), clock.instant());
        return new Result(eventProvider.write(event));
    }

    private Transfer transfer(Event event, String group) {
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        if (collaborator.getStripeAccountId() == null) {
            throw new RuntimeException("Le compte Stripe du collaborateur n'est pas renseigné.");
        }
        int amountCents = eventBookingProvider.readIds(event.getId(), null, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .mapToInt(EventBooking::keptActivityCents)
                .sum();
        if (amountCents <= 0) {
            throw new RuntimeException("Aucune réservation payée : il n'y a rien à verser.");
        }
        try {
            return transferProvider.write(new Transfer(null, collaborator.getStripeAccountId(), amountCents, group,
                    group + "-" + event.getPayoutAttempts()));
            } catch (TransferRefusedException e) {
            // Stripe rejoue un refus pour la même clé pendant 24 h : le prochain essai en prend une autre. Une erreur
            // douteuse garde la clé, qui empêche un second transfert.
            Event current = eventProvider.read(event.getId()).orElseThrow();
            if (!current.isPaidOut()) {
                current.setPayoutAttempts(current.getPayoutAttempts() + 1);
                eventProvider.write(current);
            }
            throw e;
        }
    }

    public record Command(
            EventId eventId
    ) {
    }

    public record Result(
            Event event
    ) {
    }

}
