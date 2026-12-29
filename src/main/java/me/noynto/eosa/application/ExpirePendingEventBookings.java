package me.noynto.eosa.application;

import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.checkout.CheckoutStatus;
import me.noynto.eosa.checkout.Refund;
import me.noynto.eosa.checkout.RefundProvider;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.service.EventPlaces;
import me.noynto.eosa.shared.CheckoutSessionId;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventRefundState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntry;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.net.URI;
import java.time.Clock;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Rattrape les réservations en attente de paiement, toutes les 5 minutes :
 * <ul>
 *   <li>celle dont la session Stripe est payée est confirmée et son reçu part (la personne n'est pas revenue sur le
 *   site après avoir payé) ;</li>
 *   <li>celle qui n'est pas payée dans le délai passe en EXPIRED, puis la liste d'attente de sa session est prévenue.
 *   Les places sont déjà libres à la fin du délai (une demande expirée n'occupe plus de place) : la tâche met l'état à
 *   jour et fait savoir que la place est libre.</li>
 * </ul>
 * <p>Elle exécute aussi les remboursements demandés (annulation d'une réservation payée, geste commercial) :
 * la part payée par carte bancaire est remboursée par Stripe (clé d'idempotence par réservation, jamais deux fois),
 * la part payée par carte cadeau est recréditée sur la carte (une seule fois). Un remboursement que Stripe refuse
 * pendant plus d'une heure passe en échec : l'administration le voit et le relance.</p>
 *
 * Une session que Stripe ne rend pas n'expire rien (une panne ne doit pas faire perdre une réservation payée) : elle
 * compte comme un échec et sera reprise au passage suivant. Le délai de retenue (32 minutes) dépasse la durée de la
 * session Stripe (31 minutes) : une réservation expirée ici ne peut plus être payée.
 */
public record ExpirePendingEventBookings(
        EventBookingProvider eventBookingProvider,
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        GiftCardProvider giftCardProvider,
        CheckoutProvider checkoutProvider,
        RefundProvider refundProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    /** Au-delà, un remboursement que Stripe refuse encore est déclaré en échec pour que l'administration le voie. */
    static final Duration REFUND_RETRY_WINDOW = Duration.ofHours(1);

    private static final Logger LOGGER = Logger.getLogger(ExpirePendingEventBookings.class.getName());

    public Result handle() {
        Instant now = clock.instant();
        Set<EventId> sessionsWithFreedPlaces = new LinkedHashSet<>();
        int expired = 0;
        int confirmed = 0;
        int failed = 0;
        var pendingIds = eventBookingProvider.readIds(null, EnumSet.of(EventBookingState.PENDING_PAYMENT), null, null).toList();
        for (var id : pendingIds) {
            try {
                EventBooking eventBooking = eventBookingProvider.read(id).orElseThrow();
                if (eventBooking.getState() != EventBookingState.PENDING_PAYMENT) {
                    continue;
                }
                if (isPaid(eventBooking)) {
                    confirm(eventBooking, now);
                    confirmed++;
                } else if (!eventBooking.isAwaitingPayment(now)) {
                    eventBooking.setState(EventBookingState.EXPIRED);
                    eventBookingProvider.write(eventBooking);
                    sessionsWithFreedPlaces.add(eventBooking.getEventId());
                    expired++;
                }
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "La réservation " + id.value() + " n'a pas pu être rattrapée.", e);
                failed++;
            }
        }
        int refunded = 0;
        for (var id : eventBookingProvider.readIdsByRefundState(EnumSet.of(EventRefundState.DUE)).toList()) {
            try {
                if (refund(eventBookingProvider.read(id).orElseThrow(), now)) {
                    refunded++;
                }
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "Le remboursement de la réservation " + id.value() + " n'a pas abouti.", e);
                failed++;
            }
        }
        for (var eventId : sessionsWithFreedPlaces) {
            try {
                notifyWaitlist(eventId, now);
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "La liste d'attente de l'évènement " + eventId.value() + " n'a pas pu être prévenue.", e);
            }
        }
        return new Result(expired, confirmed, refunded, failed);
    }

    /**
     * @param expired   le nombre de réservations expirées
     * @param confirmed le nombre de réservations payées confirmées par ce passage
     * @param refunded  le nombre de remboursements terminés par ce passage
     * @param failed    le nombre de réservations non rattrapées (reprises au passage suivant)
     */
    public record Result(
            int expired,
            int confirmed,
            int refunded,
            int failed
    ) {
    }

    /**
     * Exécute un remboursement demandé. Rend vrai s'il est terminé, faux s'il attend (paiement encore possible chez
     * Stripe) ; lève une exception si Stripe le refuse (repris au prochain passage, en échec après une heure).
     */
    private boolean refund(EventBooking eventBooking, Instant now) {
        // Une réservation jamais confirmée n'a peut-être rien versé : Stripe dit si le paiement a abouti. Une session
        // encore ouverte peut être payée jusqu'à la fin du délai : on attend, sans rembourser ce qui n'est pas payé.
        if (eventBooking.getConfirmedAt() == null) {
            boolean paid = isPaid(eventBooking);
            if (!paid && now.isBefore(eventBooking.getCreatedAt().plus(EventBooking.PAYMENT_HOLD))) {
                return false;
            }
            if (!paid) {
                eventBooking.setRefundState(EventRefundState.NONE);
                eventBookingProvider.write(eventBooking);
                return false;
            }
        }
        try {
            if (eventBooking.cardPaidCents() > 0 && eventBooking.getStripeRefundId() == null) {
                Refund refund = refundProvider.write(new Refund(
                        eventBooking.getStripeCheckoutSessionId(),
                        BigDecimal.valueOf(eventBooking.cardPaidCents(), 2),
                        "workshop-booking-refund-" + eventBooking.getId().value()));
                eventBooking.setStripeRefundId(refund.getId());
                eventBookingProvider.write(eventBooking);
            }
        } catch (RuntimeException e) {
            if (eventBooking.getRefundRequestedAt() != null
                    && eventBooking.getRefundRequestedAt().plus(REFUND_RETRY_WINDOW).isBefore(now)) {
                eventBooking.setRefundState(EventRefundState.FAILED);
                eventBookingProvider.write(eventBooking);
            }
            throw e;
        }
        // La part de la carte cadeau revient sur la carte, une seule fois (le mouvement porte la clé de la réservation).
        if (eventBooking.getGiftCardId() != null && eventBooking.getGiftCardCents() > 0) {
            var giftCard = giftCardProvider.read(eventBooking.getGiftCardId()).orElse(null);
            String key = "workshop-refund:" + eventBooking.getId().value();
            if (giftCard != null && giftCard.getMovements().stream().noneMatch(movement ->
                    movement.getKind() == GiftCardMovementKind.RESTORED && key.equals(movement.getCheckoutSessionId()))) {
                var restored = new GiftCardMovement(GiftCardMovementKind.RESTORED,
                        BigDecimal.valueOf(eventBooking.getGiftCardCents(), 2), "Annulation d'une réservation d'évènement", now);
                restored.setCheckoutSessionId(key);
                giftCard.getMovements().add(restored);
                giftCardProvider.write(giftCard);
            }
        }
        eventBooking.setRefundState(EventRefundState.DONE);
        eventBooking.setRefundedAt(now);
        eventBookingProvider.write(eventBooking);
        return true;
    }

    /**
     * Une réservation sans session Stripe n'a jamais atteint Stripe : elle n'est pas payée. Une session que Stripe ne
     * rend pas est une panne, pas une absence de paiement.
     */
    private boolean isPaid(EventBooking eventBooking) {
        if (eventBooking.getStripeCheckoutSessionId() == null) {
            return false;
        }
        var eventId = new CheckoutSessionId();
        eventId.setStripe(eventBooking.getStripeCheckoutSessionId());
        return checkoutProvider.readIds(eventId, null, null)
                .findFirst()
                .flatMap(checkoutProvider::read)
                .orElseThrow(() -> new RuntimeException("Session Stripe introuvable : " + eventBooking.getStripeCheckoutSessionId()))
                .getStatus() == CheckoutStatus.COMPLETED;
    }

    /** Même effet que {@link ConfirmEventBookingPayment} : confirmée, retirée de la liste d'attente, reçu envoyé. */
    private void confirm(EventBooking eventBooking, Instant now) {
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
    }

    /**
     * La place libérée est annoncée à toute la liste d'attente : la première personne qui réserve l'obtient.
     */
    private void notifyWaitlist(EventId eventId, Instant now) {
        Event event = eventProvider.read(eventId).orElseThrow();
        if (!event.isBookable(now)) {
            return;
        }
        var bookings = eventBookingProvider
                .readIds(event.getId(), EventPlaces.OCCUPYING_STATES, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .toList();
        if (EventPlaces.free(event, bookings, now) == 0) {
            return;
        }
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        for (var entryId : eventWaitlistEntryProvider.readIds(event.getId(), null, null, true).toList()) {
            EventWaitlistEntry entry = eventWaitlistEntryProvider.read(entryId).orElseThrow();
            if (!entry.canBeEmailed(now)) {
                continue;
            }
            try {
                mailProvider.send(EventMails.waitlistPlaceAvailable(entry, event, collaborator, publicBaseUrl));
                entry.setLastNotifiedAt(now);
                eventWaitlistEntryProvider.write(entry);
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "L'e-mail « Place libérée » n'est pas parti pour l'inscription " + entryId.value() + ".", e);
            }
        }
    }

}
