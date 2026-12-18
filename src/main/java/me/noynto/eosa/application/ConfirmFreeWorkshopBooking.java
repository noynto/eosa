package me.noynto.eosa.application;

import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.WorkshopMails;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
import me.noynto.eosa.workshop.WorkshopWaitlistEntryProvider;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Confirme une réservation gratuite depuis le bouton de la page ouverte par le lien de l'e-mail : l'adresse est ainsi
 * prouvée. Appelé par un {@code POST} seulement (les messageries ouvrent les liens d'elles-mêmes). Idempotent.
 */
public record ConfirmFreeWorkshopBooking(
        WorkshopBookingProvider workshopBookingProvider,
        WorkshopSessionProvider workshopSessionProvider,
        WorkshopVenueProvider workshopVenueProvider,
        WorkshopWaitlistEntryProvider workshopWaitlistEntryProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Logger LOGGER = Logger.getLogger(ConfirmFreeWorkshopBooking.class.getName());

    public Result handle(Command command) {
        if (command.token == null || command.token.isBlank()) {
            throw new RuntimeException("Le lien de réservation est incomplet.");
        }
        WorkshopBooking workshopBooking = workshopBookingProvider.readIds(null, null, null, command.token())
                .findFirst()
                .flatMap(workshopBookingProvider::read)
                .orElseThrow(() -> new RuntimeException("Ce lien de réservation n'est pas valide."));
        Instant now = clock.instant();
        switch (workshopBooking.getState()) {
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
        if (workshopBooking.totalCents() > 0) {
            throw new RuntimeException("Cette réservation se confirme par son paiement.");
        }
        if (!workshopBooking.isAwaitingPayment(now)) {
            workshopBooking.setState(WorkshopBookingState.EXPIRED);
            workshopBookingProvider.write(workshopBooking);
            return new Result(Outcome.EXPIRED);
        }

        workshopBooking.setState(WorkshopBookingState.CONFIRMED);
        workshopBooking.setConfirmedAt(now);
        workshopBooking = workshopBookingProvider.write(workshopBooking);
        try {
            WorkshopBooking confirmed = workshopBooking;
            workshopWaitlistEntryProvider.readIds(confirmed.getSessionId(), confirmed.getEmail(), null, true)
                    .map(id -> workshopWaitlistEntryProvider.read(id).orElseThrow())
                    .forEach(entry -> {
                        entry.setRemovedAt(now);
                        workshopWaitlistEntryProvider.write(entry);
                    });
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "La liste d'attente n'a pas été mise à jour pour la réservation "
                    + workshopBooking.getId().value() + ".", e);
        }
        // Confirmée même si le récapitulatif ne part pas : il sera renvoyé plus tard.
        try {
            var workshopSession = workshopSessionProvider.read(workshopBooking.getSessionId()).orElseThrow();
            var workshopVenue = workshopVenueProvider.read(workshopSession.getVenueId()).orElseThrow();
            mailProvider.send(WorkshopMails.bookingConfirmation(workshopBooking, workshopSession, workshopVenue, publicBaseUrl));
            workshopBooking.setConfirmationEmailSentAt(now);
            workshopBookingProvider.write(workshopBooking);
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Le récapitulatif de la réservation " + workshopBooking.getId().value()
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
