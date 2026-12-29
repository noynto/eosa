package me.noynto.eosa.application;

import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Confirme une réservation gratuite depuis le bouton de la page ouverte par le lien de l'e-mail : l'adresse est ainsi
 * prouvée. Appelé par un {@code POST} seulement (les messageries ouvrent les liens d'elles-mêmes). Idempotent.
 */
public record ConfirmFreeEventBooking(
        EventBookingProvider eventBookingProvider,
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Logger LOGGER = Logger.getLogger(ConfirmFreeEventBooking.class.getName());

    public Result handle(Command command) {
        if (command.token == null || command.token.isBlank()) {
            throw new RuntimeException("Le lien de réservation est incomplet.");
        }
        EventBooking eventBooking = eventBookingProvider.readIds(null, null, null, command.token())
                .findFirst()
                .flatMap(eventBookingProvider::read)
                .orElseThrow(() -> new RuntimeException("Ce lien de réservation n'est pas valide."));
        Instant now = clock.instant();
        switch (eventBooking.getState()) {
            case CONFIRMED, ATTENDED, NO_SHOW -> {
                return new Result(Outcome.ALREADY_CONFIRMED);
            }
            case CANCELLED -> {
                return new Result(Outcome.CANCELLED);
            }
            case EXPIRED -> {
                return new Result(Outcome.EXPIRED);
            }
            case PENDING_PAYMENT -> {
                // Passe plus bas.
            }
        }
        // Seule une réservation gratuite se confirme ainsi : une réservation payante attend son paiement.
        if (eventBooking.totalCents() > 0) {
            throw new RuntimeException("Cette réservation se confirme par son paiement.");
        }
        if (!eventBooking.isAwaitingPayment(now)) {
            eventBooking.setState(EventBookingState.EXPIRED);
            eventBookingProvider.write(eventBooking);
            return new Result(Outcome.EXPIRED);
        }

        eventBooking.setState(EventBookingState.CONFIRMED);
        eventBooking.setConfirmedAt(now);
        eventBooking = eventBookingProvider.write(eventBooking);
        try {
            EventBooking confirmed = eventBooking;
            eventWaitlistEntryProvider.readIds(confirmed.getEventId(), confirmed.getEmail(), null, true)
                    .map(id -> eventWaitlistEntryProvider.read(id).orElseThrow())
                    .forEach(entry -> {
                        entry.setRemovedAt(now);
                        eventWaitlistEntryProvider.write(entry);
                    });
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "La liste d'attente n'a pas été mise à jour pour la réservation "
                    + eventBooking.getId().value() + ".", e);
        }
        // Confirmée même si le récapitulatif ne part pas : il sera renvoyé plus tard.
        try {
            var event = eventProvider.read(eventBooking.getEventId()).orElseThrow();
            var collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
            mailProvider.send(EventMails.bookingConfirmation(eventBooking, event, collaborator, publicBaseUrl));
            eventBooking.setConfirmationEmailSentAt(now);
            eventBookingProvider.write(eventBooking);
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Le récapitulatif de la réservation " + eventBooking.getId().value()
                    + " n'est pas parti, il sera renvoyé plus tard.", e);
        }
        return new Result(Outcome.CONFIRMED);
    }

    public record Command(
            String token
    ) {
    }

    public record Result(
            Outcome outcome
    ) {
    }

    public enum Outcome {
        CONFIRMED,
        ALREADY_CONFIRMED,
        /** Le délai est dépassé : la place a été libérée. */
        EXPIRED,
        CANCELLED
    }

}
