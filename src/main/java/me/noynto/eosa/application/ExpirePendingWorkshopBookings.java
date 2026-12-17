package me.noynto.eosa.application;

import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.checkout.CheckoutStatus;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.WorkshopMails;
import me.noynto.eosa.service.WorkshopPlaces;
import me.noynto.eosa.shared.CheckoutSessionId;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
import me.noynto.eosa.workshop.WorkshopWaitlistEntry;
import me.noynto.eosa.workshop.WorkshopWaitlistEntryProvider;

import java.net.URI;
import java.time.Clock;
import java.math.BigDecimal;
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
 * Une session que Stripe ne rend pas n'expire rien (une panne ne doit pas faire perdre une réservation payée) : elle
 * compte comme un échec et sera reprise au passage suivant. Le délai de retenue (32 minutes) dépasse la durée de la
 * session Stripe (31 minutes) : une réservation expirée ici ne peut plus être payée.
 */
public record ExpirePendingWorkshopBookings(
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

    private static final Logger LOGGER = Logger.getLogger(ExpirePendingWorkshopBookings.class.getName());

    public Result handle() {
        Instant now = clock.instant();
        Set<WorkshopSessionId> sessionsWithFreedPlaces = new LinkedHashSet<>();
        int expired = 0;
        int confirmed = 0;
        int failed = 0;
        var pendingIds = workshopBookingProvider.readIds(null, EnumSet.of(WorkshopBookingState.PENDING_PAYMENT), null, null).toList();
        for (var id : pendingIds) {
            try {
                WorkshopBooking workshopBooking = workshopBookingProvider.read(id).orElseThrow();
                if (workshopBooking.getState() != WorkshopBookingState.PENDING_PAYMENT) {
                    continue;
                }
                if (isPaid(workshopBooking)) {
                    confirm(workshopBooking, now);
                    confirmed++;
                } else if (!workshopBooking.isAwaitingPayment(now)) {
                    workshopBooking.setState(WorkshopBookingState.EXPIRED);
                    workshopBookingProvider.write(workshopBooking);
                    sessionsWithFreedPlaces.add(workshopBooking.getSessionId());
                    expired++;
                }
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "La réservation " + id.value() + " n'a pas pu être rattrapée.", e);
                failed++;
            }
        }
        for (var sessionId : sessionsWithFreedPlaces) {
            try {
                notifyWaitlist(sessionId, now);
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "La liste d'attente de la session " + sessionId.value() + " n'a pas pu être prévenue.", e);
            }
        }
        return new Result(expired, confirmed, failed);
    }

    /**
     * @param expired   le nombre de réservations expirées
     * @param confirmed le nombre de réservations payées confirmées par ce passage
     * @param failed    le nombre de réservations non rattrapées (reprises au passage suivant)
     */
    public record Result(
            int expired,
            int confirmed,
            int failed
    ) {
    }

    /**
     * Une réservation sans session Stripe n'a jamais atteint Stripe : elle n'est pas payée. Une session que Stripe ne
     * rend pas est une panne, pas une absence de paiement.
     */
    private boolean isPaid(WorkshopBooking workshopBooking) {
        if (workshopBooking.getStripeCheckoutSessionId() == null) {
            return false;
        }
        var sessionId = new CheckoutSessionId();
        sessionId.setStripe(workshopBooking.getStripeCheckoutSessionId());
        return checkoutProvider.readIds(sessionId, null, null)
                .findFirst()
                .flatMap(checkoutProvider::read)
                .orElseThrow(() -> new RuntimeException("Session Stripe introuvable : " + workshopBooking.getStripeCheckoutSessionId()))
                .getStatus() == CheckoutStatus.COMPLETED;
    }

    /** Même effet que {@link ConfirmWorkshopBookingPayment} : confirmée, retirée de la liste d'attente, reçu envoyé. */
    private void confirm(WorkshopBooking workshopBooking, Instant now) {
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
    }

    /**
     * La place libérée est annoncée à toute la liste d'attente : la première personne qui réserve l'obtient.
     */
    private void notifyWaitlist(WorkshopSessionId sessionId, Instant now) {
        WorkshopSession workshopSession = workshopSessionProvider.read(sessionId).orElseThrow();
        if (!workshopSession.isBookable(now)) {
            return;
        }
        var bookings = workshopBookingProvider
                .readIds(workshopSession.getId(), WorkshopPlaces.OCCUPYING_STATES, null, null)
                .map(id -> workshopBookingProvider.read(id).orElseThrow())
                .toList();
        if (WorkshopPlaces.free(workshopSession, bookings, now) == 0) {
            return;
        }
        WorkshopVenue workshopVenue = workshopVenueProvider.read(workshopSession.getVenueId()).orElseThrow();
        for (var entryId : workshopWaitlistEntryProvider.readIds(workshopSession.getId(), null, null, true).toList()) {
            WorkshopWaitlistEntry entry = workshopWaitlistEntryProvider.read(entryId).orElseThrow();
            if (!entry.canBeEmailed(now)) {
                continue;
            }
            try {
                mailProvider.send(WorkshopMails.waitlistPlaceAvailable(entry, workshopSession, workshopVenue, publicBaseUrl));
                entry.setLastNotifiedAt(now);
                workshopWaitlistEntryProvider.write(entry);
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "L'e-mail « Place libérée » n'est pas parti pour l'inscription " + entryId.value() + ".", e);
            }
        }
    }

}
