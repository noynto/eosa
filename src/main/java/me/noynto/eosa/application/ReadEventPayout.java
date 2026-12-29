package me.noynto.eosa.application;

import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.checkout.ConnectedAccountProvider;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import java.time.Clock;

/** Où en est le versement de la part du collaborateur pour un évènement. */
public record ReadEventPayout(
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventBookingProvider eventBookingProvider,
        ConnectedAccountProvider connectedAccountProvider,
        Clock clock
) {

    public Result handle(Command command) {
        Event event = eventProvider.read(command.eventId())
                .orElseThrow(() -> new RuntimeException("Cet évènement n'existe pas."));
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        int amountCents = eventBookingProvider.readIds(event.getId(), null, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .mapToInt(EventBooking::keptActivityCents)
                .sum();
        boolean ended = !event.getEndsAt().isAfter(clock.instant());
        boolean accountReady = false;
        boolean stripeUnavailable = false;
        // Stripe n'est interrogé que si un versement est possible.
        if (!event.isPaidOut() && ended && amountCents > 0 && collaborator.getStripeAccountId() != null) {
            try {
                accountReady = connectedAccountProvider.read(collaborator.getStripeAccountId())
                        .map(ConnectedAccount::transfersActive)
                        .orElse(false);
            } catch (RuntimeException e) {
                stripeUnavailable = true;
            }
        }
        return new Result(event, collaborator, amountCents, ended, accountReady, stripeUnavailable);
    }

    public record Command(
            EventId eventId
    ) {
    }

    /**
     * @param amountCents  ce que les réservations laissent au collaborateur aujourd'hui
     * @param accountReady son compte Stripe accepte les transferts ; non vérifié tant qu'il n'y a rien à verser
     */
    public record Result(
            Event event,
            Collaborator collaborator,
            int amountCents,
            boolean ended,
            boolean accountReady,
            boolean stripeUnavailable
    ) {
    }

}
