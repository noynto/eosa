package me.noynto.eosa.application;

import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.checkout.CheckoutStatus;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.WorkshopMails;
import me.noynto.eosa.shared.CheckoutSessionId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
import me.noynto.eosa.workshop.WorkshopWaitlistEntryProvider;

import java.net.URI;
import java.time.Clock;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Confirme une réservation dont le paiement a abouti : au retour de la personne sur le site (le site interroge Stripe),
 * ou depuis la tâche de rattrapage. Idempotent : recharger la page ne confirme rien de plus et n'envoie pas deux reçus.
 */
public record ConfirmWorkshopBookingPayment(
        WorkshopBookingProvider workshopBookingProvider,
        WorkshopSessionProvider workshopSessionProvider,
        WorkshopVenueProvider workshopVenueProvider,
        WorkshopWaitlistEntryProvider workshopWaitlistEntryProvider,
        GiftCardProvider giftCardProvider,
        CheckoutProvider checkoutProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Logger LOGGER = Logger.getLogger(ConfirmWorkshopBookingPayment.class.getName());

    public Result handle(Command command) {
        if (command.token == null || command.token.isBlank()) {
            throw new RuntimeException("Le lien de réservation est incomplet.");
        }
        WorkshopBooking workshopBooking = workshopBookingProvider.readIds(null, null, null, command.token())
                .findFirst()
                .flatMap(workshopBookingProvider::read)
                .orElseThrow(() -> new RuntimeException("Ce lien de réservation n'est pas valide."));
        return new Result(outcomeOf(workshopBooking));
    }

    private Outcome outcomeOf(WorkshopBooking workshopBooking) {
        Instant now = clock.instant();
        switch (workshopBooking.getState()) {
            case CONFIRMED, ATTENDED, NO_SHOW -> {
                return Outcome.ALREADY_CONFIRMED;
            }
            case CANCELLED -> {
                return Outcome.CANCELLED;
            }
            case EXPIRED -> {
                return Outcome.EXPIRED;
            }
            case PENDING_PAYMENT -> {
                // Passe plus bas : Stripe dit si le paiement a abouti.
            }
        }

        if (workshopBooking.getStripeCheckoutSessionId() == null) {
            return Outcome.EXPIRED;
        }
        var sessionId = new CheckoutSessionId();
        sessionId.setStripe(workshopBooking.getStripeCheckoutSessionId());
        // Une session que Stripe ne rend pas est une panne, pas une absence de paiement : on ne fait rien (la tâche
        // périodique réessaie) plutôt que d'expirer une réservation peut-être payée.
        var checkout = checkoutProvider.readIds(sessionId, null, null)
                .findFirst()
                .flatMap(checkoutProvider::read)
                .orElse(null);
        if (checkout == null) {
            return Outcome.AWAITING_PAYMENT;
        }
        boolean paid = checkout.getStatus() == CheckoutStatus.COMPLETED;
        if (!paid) {
            if (!workshopBooking.isAwaitingPayment(now)) {
                workshopBooking.setState(WorkshopBookingState.EXPIRED);
                workshopBookingProvider.write(workshopBooking);
                return Outcome.EXPIRED;
            }
            return Outcome.AWAITING_PAYMENT;
        }

        workshopBooking.setState(WorkshopBookingState.CONFIRMED);
        workshopBooking.setConfirmedAt(now);
        workshopBookingProvider.write(workshopBooking);
        // La part de la carte cadeau, mise de côté à la réservation, devient une utilisation (une seule fois).
        if (workshopBooking.getGiftCardId() != null && workshopBooking.getGiftCardCents() > 0) {
            var giftCard = giftCardProvider.read(workshopBooking.getGiftCardId()).orElse(null);
            if (giftCard != null && giftCard.markUsed(workshopBooking.getStripeCheckoutSessionId(),
                    BigDecimal.valueOf(workshopBooking.getGiftCardCents(), 2), now)) {
                giftCardProvider.write(giftCard);
            }
        }
        // Elle a ses places : elle sort de la liste d'attente de la session.
        workshopWaitlistEntryProvider.readIds(workshopBooking.getSessionId(), workshopBooking.getEmail(), null, true)
                .map(id -> workshopWaitlistEntryProvider.read(id).orElseThrow())
                .forEach(entry -> {
                    entry.setRemovedAt(now);
                    workshopWaitlistEntryProvider.write(entry);
                });
        // La réservation est confirmée même si le reçu ne part pas : il sera renvoyé plus tard.
        try {
            WorkshopSession workshopSession = workshopSessionProvider.read(workshopBooking.getSessionId()).orElseThrow();
            WorkshopVenue workshopVenue = workshopVenueProvider.read(workshopSession.getVenueId()).orElseThrow();
            mailProvider.send(WorkshopMails.bookingConfirmation(workshopBooking, workshopSession, workshopVenue, publicBaseUrl));
            workshopBooking.setConfirmationEmailSentAt(now);
            workshopBookingProvider.write(workshopBooking);
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Le reçu de la réservation " + workshopBooking.getId().value()
                    + " n'est pas parti, il sera renvoyé plus tard.", e);
        }
        return Outcome.CONFIRMED;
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
        /** Le paiement vient d'être constaté : la réservation est confirmée. */
        CONFIRMED,
        /** La réservation était déjà confirmée (page rechargée). */
        ALREADY_CONFIRMED,
        /** Stripe n'a pas encore confirmé le paiement ; la personne peut être encore chez Stripe. */
        AWAITING_PAYMENT,
        /** Le délai est dépassé sans paiement : les places ont été libérées. */
        EXPIRED,
        CANCELLED
    }

}
