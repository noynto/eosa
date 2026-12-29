package me.noynto.eosa.application;

import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.checkout.CheckoutStatus;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.shared.CheckoutSessionId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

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
public record ConfirmEventBookingPayment(
        EventBookingProvider eventBookingProvider,
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        GiftCardProvider giftCardProvider,
        CheckoutProvider checkoutProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Logger LOGGER = Logger.getLogger(ConfirmEventBookingPayment.class.getName());

    public Result handle(Command command) {
        if (command.token == null || command.token.isBlank()) {
            throw new RuntimeException("Le lien de réservation est incomplet.");
        }
        EventBooking eventBooking = eventBookingProvider.readIds(null, null, null, command.token())
                .findFirst()
                .flatMap(eventBookingProvider::read)
                .orElseThrow(() -> new RuntimeException("Ce lien de réservation n'est pas valide."));
        return new Result(outcomeOf(eventBooking));
    }

    private Outcome outcomeOf(EventBooking eventBooking) {
        Instant now = clock.instant();
        switch (eventBooking.getState()) {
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

        if (eventBooking.getStripeCheckoutSessionId() == null) {
            return Outcome.EXPIRED;
        }
        var eventId = new CheckoutSessionId();
        eventId.setStripe(eventBooking.getStripeCheckoutSessionId());
        // Une session que Stripe ne rend pas est une panne, pas une absence de paiement : on ne fait rien (la tâche
        // périodique réessaie) plutôt que d'expirer une réservation peut-être payée.
        var checkout = checkoutProvider.readIds(eventId, null, null)
                .findFirst()
                .flatMap(checkoutProvider::read)
                .orElse(null);
        if (checkout == null) {
            return Outcome.AWAITING_PAYMENT;
        }
        boolean paid = checkout.getStatus() == CheckoutStatus.COMPLETED;
        if (!paid) {
            if (!eventBooking.isAwaitingPayment(now)) {
                eventBooking.setState(EventBookingState.EXPIRED);
                eventBookingProvider.write(eventBooking);
                return Outcome.EXPIRED;
            }
            return Outcome.AWAITING_PAYMENT;
        }

        eventBooking.setState(EventBookingState.CONFIRMED);
        eventBooking.setConfirmedAt(now);
        eventBookingProvider.write(eventBooking);
        // La part de la carte cadeau, mise de côté à la réservation, devient une utilisation (une seule fois).
        if (eventBooking.getGiftCardId() != null && eventBooking.getGiftCardCents() > 0) {
            var giftCard = giftCardProvider.read(eventBooking.getGiftCardId()).orElse(null);
            if (giftCard != null && giftCard.markUsed(eventBooking.getStripeCheckoutSessionId(),
                    BigDecimal.valueOf(eventBooking.getGiftCardCents(), 2), now)) {
                giftCardProvider.write(giftCard);
            }
        }
        // Elle a ses places : elle sort de la liste d'attente de la session.
        eventWaitlistEntryProvider.readIds(eventBooking.getEventId(), eventBooking.getEmail(), null, true)
                .map(id -> eventWaitlistEntryProvider.read(id).orElseThrow())
                .forEach(entry -> {
                    entry.setRemovedAt(now);
                    eventWaitlistEntryProvider.write(entry);
                });
        // La réservation est confirmée même si le reçu ne part pas : il sera renvoyé plus tard.
        try {
            Event event = eventProvider.read(eventBooking.getEventId()).orElseThrow();
            Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
            mailProvider.send(EventMails.bookingConfirmation(eventBooking, event, collaborator, publicBaseUrl));
            eventBooking.setConfirmationEmailSentAt(now);
            eventBookingProvider.write(eventBooking);
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Le reçu de la réservation " + eventBooking.getId().value()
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
