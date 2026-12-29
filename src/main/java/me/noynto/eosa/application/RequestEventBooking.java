package me.noynto.eosa.application;

import me.noynto.eosa.checkout.Checkout;
import me.noynto.eosa.checkout.CheckoutItem;
import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.checkout.CheckoutStatus;
import me.noynto.eosa.shared.CheckoutSessionId;
import me.noynto.eosa.shared.GiftCardId;
import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.service.EventPlaces;
import me.noynto.eosa.service.EventPricing;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventDates;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntryProvider;

import java.math.BigDecimal;
import java.net.URI;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Demande de réservation : les places sont retenues le temps du paiement, et la personne est envoyée payer chez
 * Stripe. La réservation n'est confirmée qu'au paiement ({@link ConfirmEventBookingPayment}) ; sans paiement dans
 * le délai, les places sont libérées. Une carte cadeau saisie paie d'abord : son solde est réservé avant d'ouvrir le
 * paiement, et le reste va chez Stripe sous forme de coupon. Si la carte couvre tout, il n'y a pas de paiement : la
 * réservation est confirmée tout de suite. Une session sans montant est gratuite : même chose, sans carte ni paiement
 * (le bijou se règle sur place).
 */
public record RequestEventBooking(
        EventProvider eventProvider,
        CollaboratorProvider collaboratorProvider,
        EventBookingProvider eventBookingProvider,
        EventWaitlistEntryProvider eventWaitlistEntryProvider,
        GiftCardProvider giftCardProvider,
        CheckoutProvider checkoutProvider,
        MailProvider mailProvider,
        Clock clock,
        URI publicBaseUrl
) {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^[0-9 +().-]{6,30}$");
    private static final int MAX_NAME_LENGTH = 100;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Logger LOGGER = Logger.getLogger(RequestEventBooking.class.getName());

    public Result handle(Command command) {
        // 1. Vérification de la saisie.
        if (command.eventId == null || command.eventId.value() == null) {
            throw new RuntimeException("L'évènement est requis.");
        }
        String firstName = strip(command.firstName());
        String lastName = strip(command.lastName());
        String email = strip(command.email());
        String phone = strip(command.phone());
        if (firstName == null || firstName.length() > MAX_NAME_LENGTH) {
            throw new RuntimeException("Votre prénom est requis.");
        }
        if (lastName == null || lastName.length() > MAX_NAME_LENGTH) {
            throw new RuntimeException("Votre nom est requis.");
        }
        if (email == null || !EMAIL.matcher(email).matches()) {
            throw new RuntimeException("Une adresse e-mail valide est requise.");
        }
        if (phone != null && !PHONE.matcher(phone).matches()) {
            throw new RuntimeException("Le numéro de téléphone est invalide.");
        }
        if (command.seats == null || command.seats < 1 || command.seats > EventBooking.MAX_SEATS) {
            throw new RuntimeException("Choisissez entre 1 et " + EventBooking.MAX_SEATS + " places.");
        }
        int seats = command.seats;
        if (!command.acceptedConditions()) {
            throw new RuntimeException("Merci d'accepter les conditions de réservation.");
        }

        // 2. La session doit être ouverte à la réservation, et avoir un montant.
        Event event = eventProvider.read(command.eventId)
                .orElseThrow(() -> new RuntimeException("Cet évènement n'existe pas."));
        Instant now = clock.instant();
        if (event.getState() != EventState.SCHEDULED) {
            throw new RuntimeException("Cet évènement a été annulé.");
        }
        if (event.isBookedElsewhere()) {
            throw new RuntimeException("Les inscriptions à cet évènement se font sur le site du lieu.");
        }
        if (now.isBefore(event.getBookingOpensAt())) {
            throw new RuntimeException("Les réservations ne sont pas encore ouvertes.");
        }
        if (!now.isBefore(event.getStartsAt())) {
            throw new RuntimeException("Cet évènement a déjà commencé.");
        }
        Collaborator collaborator = collaboratorProvider.read(event.getCollaboratorId()).orElseThrow();
        // Une réservation gratuite ne coûte rien à celui qui la fait : peu de places par adresse.
        if (event.getBookingAmountCents() == null && seats > EventBooking.MAX_FREE_SEATS) {
            throw new RuntimeException("Une réservation gratuite est limitée à " + EventBooking.MAX_FREE_SEATS
                    + " places par adresse e-mail.");
        }

        // 3. Une absence passée bloque la réservation en ligne.
        boolean missedAEvent = eventBookingProvider
                .readIds(null, EnumSet.of(EventBookingState.NO_SHOW), email, null)
                .findAny()
                .isPresent();
        if (missedAEvent) {
            throw new RuntimeException("La réservation en ligne n'est pas possible pour cette adresse : "
                    + "contactez-nous sur Instagram (@eosa.bijoux) pour réserver.");
        }

        // 4. Une seule réservation active par adresse sur la session ; une demande non payée à temps n'en est plus une.
        List<EventBooking> activeBookings = eventBookingProvider
                .readIds(event.getId(), EnumSet.of(EventBookingState.PENDING_PAYMENT, EventBookingState.CONFIRMED), email, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .toList();
        for (EventBooking activeBooking : activeBookings) {
            if (activeBooking.getState() == EventBookingState.PENDING_PAYMENT && !activeBooking.isAwaitingPayment(now)) {
                // Le délai est passé, mais la personne a pu payer sans revenir sur le site : Stripe en décide. Une
                // demande payée n'expire pas (la tâche périodique la confirme), une session illisible non plus.
                var staleSessionId = new CheckoutSessionId();
                staleSessionId.setStripe(activeBooking.getStripeCheckoutSessionId());
                boolean mayBePaid = activeBooking.getStripeCheckoutSessionId() != null
                        && checkoutProvider.readIds(staleSessionId, null, null)
                                .findFirst()
                                .flatMap(checkoutProvider::read)
                                .map(checkout -> checkout.getStatus() == CheckoutStatus.COMPLETED)
                                .orElse(true);
                if (mayBePaid) {
                    throw new RuntimeException("Votre paiement précédent est en cours de confirmation : "
                            + "vous recevrez votre reçu par e-mail dans quelques minutes.");
                }
                activeBooking.setState(EventBookingState.EXPIRED);
                eventBookingProvider.write(activeBooking);
            } else if (activeBooking.getState() == EventBookingState.PENDING_PAYMENT) {
                throw new RuntimeException(event.getBookingAmountCents() == null
                        ? "Une demande est déjà en attente de confirmation pour cette adresse : "
                                + "ouvrez le lien reçu par e-mail, ou attendez quelques minutes pour recommencer."
                        : "Un paiement est déjà en cours pour cette adresse : "
                                + "terminez-le, ou attendez quelques minutes pour recommencer.");
            } else {
                throw new RuntimeException("Vous avez déjà une réservation pour cet évènement.");
            }
        }

        // 5. Montants : le montant vient de la session, jamais du formulaire. Un code de carte saisi doit être valable.
        boolean freeSession = event.getBookingAmountCents() == null;
        int unitCents = freeSession ? 0 : event.getBookingAmountCents();
        // Une réservation gratuite n'a rien à payer : un code de carte cadeau saisi n'a pas d'objet.
        String code = freeSession || command.giftCardCode() == null ? "" : Normalizer.normalize(command.giftCardCode(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[\\s-]+", "");
        GiftCard giftCard = code.isEmpty() ? null : giftCardProvider.readIds(code, null).findFirst()
                .flatMap(giftCardProvider::read)
                .orElse(null);
        int activityCents = freeSession || event.getActivityAmountCents() == null ? 0 : event.getActivityAmountCents();
        var quote = EventPricing.quote(unitCents, activityCents,
                seats, giftCard, !code.isEmpty(), now);
        if (quote.giftCardRefusal() != null) {
            throw new RuntimeException(quote.giftCardRefusal());
        }

        // 6. Réservation des places.
        EventBooking eventBooking = new EventBooking();
        eventBooking.setEventId(event.getId());
        eventBooking.setFirstName(firstName);
        eventBooking.setLastName(lastName);
        eventBooking.setEmail(email);
        eventBooking.setPhone(phone);
        eventBooking.setSeats(seats);
        eventBooking.setUnitBookingAmountCents(unitCents);
        eventBooking.setUnitActivityAmountCents(activityCents);
        eventBooking.setState(EventBookingState.PENDING_PAYMENT);
        eventBooking.setToken(newToken());
        eventBooking.setCreatedAt(now);
        eventBooking = eventBookingProvider.write(eventBooking);

        // 7. Demandes simultanées : la réservation est enregistrée avant d'être recomptée. Les réservations les plus
        //    récentes au-delà de la capacité se retirent d'elles-mêmes ; chaque demande faisant le même calcul, il ne
        //    peut pas y avoir plus de places réservées que de places.
        List<EventBooking> occupying = eventBookingProvider
                .readIds(event.getId(), EventPlaces.OCCUPYING_STATES, null, null)
                .map(id -> eventBookingProvider.read(id).orElseThrow())
                .filter(booking -> booking.occupiesAPlace(now))
                .toList();
        int seatsUpToMine = 0;
        for (EventBooking booking : occupying) {
            seatsUpToMine += booking.getSeats();
            if (booking.getId().equals(eventBooking.getId())) {
                break;
            }
        }
        if (seatsUpToMine > event.getCapacity()) {
            eventBooking.setState(EventBookingState.EXPIRED);
            eventBookingProvider.write(eventBooking);
            int free = Math.max(0, event.getCapacity() - (seatsUpToMine - seats));
            throw new RuntimeException(free == 0
                    ? "Désolée, cet évènement est complet."
                    : "Désolée, il ne reste que " + free + " place" + (free > 1 ? "s" : "") + " sur cet évènement.");
        }

        // 8. Carte cadeau : le solde est réservé avant d'ouvrir le paiement, pour que deux réservations en même temps
        //    ne dépassent pas le solde. Une réservation de plus qui le dépasserait est rendue et la demande refusée.
        GiftCardMovement reservation = null;
        if (quote.hasGiftCard()) {
            Instant reservedAt = clock.instant();
            reservation = giftCard.reserve(BigDecimal.valueOf(quote.giftCardCents(), 2), reservedAt);
            if (quote.coveredByGiftCard()) {
                // Sans paiement Stripe, la réservation est rattachée à la réservation d'atelier dès sa création.
                reservation.setCheckoutSessionId(giftCardKeyOf(eventBooking));
            }
            giftCard = giftCardProvider.write(giftCard);
            String reservationId = reservation.getId().value();
            GiftCardId giftCardId = giftCard.getId();
            try {
                GiftCard fresh = giftCardProvider.read(giftCardId).orElseThrow();
                GiftCardMovement own = fresh.getMovements().stream()
                        .filter(movement -> movement.getId() != null && reservationId.equals(movement.getId().value()))
                        .findFirst()
                        .orElseThrow();
                if (fresh.balance().signum() < 0) {
                    fresh.release(own, clock.instant());
                    giftCardProvider.write(fresh);
                    eventBooking.setState(EventBookingState.EXPIRED);
                    eventBookingProvider.write(eventBooking);
                    throw new RuntimeException("Le solde de cette carte ne suffit plus. Réessayez dans un instant.");
                }
                giftCard = fresh;
                reservation = own;
                eventBooking.setGiftCardId(giftCardId);
                eventBooking.setGiftCardCents(quote.giftCardCents());
                eventBooking = eventBookingProvider.write(eventBooking);
            } catch (RuntimeException e) {
                // Une panne entre la mise de côté et la suite ne doit pas laisser le solde bloqué.
                releaseQuietly(giftCardId, reservationId);
                throw e;
            }
        }

        // 8 bis. Une session gratuite : la place est retenue le temps de confirmer l'adresse par le lien de l'e-mail
        //        (rien n'est confirmé sans ce lien, pour qu'on ne puisse pas réserver au nom d'une autre adresse).
        if (freeSession) {
            try {
                mailProvider.send(EventMails.bookingConfirmationRequest(eventBooking, event, collaborator, publicBaseUrl));
            } catch (RuntimeException e) {
                eventBooking.setState(EventBookingState.EXPIRED);
                eventBookingProvider.write(eventBooking);
                throw new RuntimeException("L'e-mail de confirmation n'a pas pu être envoyé. Réessayez dans un instant.", e);
            }
            return new Result(eventBooking, null);
        }

        // 9. La carte couvre tout : pas de paiement, la réservation est confirmée tout de suite.
        if (quote.coveredByGiftCard()) {
            try {
                if (quote.hasGiftCard()) {
                    giftCard.markUsed(giftCardKeyOf(eventBooking), BigDecimal.valueOf(quote.giftCardCents(), 2), now);
                    giftCardProvider.write(giftCard);
                }
                eventBooking.setState(EventBookingState.CONFIRMED);
                eventBooking.setConfirmedAt(now);
                eventBooking = eventBookingProvider.write(eventBooking);
            } catch (RuntimeException e) {
                // Pas confirmée : le solde mis de côté revient à la carte.
                if (reservation != null) {
                    releaseQuietly(giftCard.getId(), reservation.getId().value());
                }
                throw e;
            }
            confirm(eventBooking, event, collaborator, now);
            return new Result(eventBooking, null);
        }

        // 10. Session de paiement. Sans elle, la réservation ne pourrait jamais être payée : elle expire et le solde
        //     mis de côté est rendu.
        String where = " chez " + collaborator.getName() + ", " + EventDates.dateInSentence(event.getStartsAt());
        List<CheckoutItem> items = new ArrayList<>();
        items.add(item("Acompte — création de bijoux EOSA" + where, eventBooking.getUnitBookingAmountCents(), seats));
        if (activityCents > 0) {
            items.add(item("Réservation — " + event.getActivityName() + where, activityCents, seats));
        }
        Checkout checkout = new Checkout();
        checkout.setItems(items);
        checkout.setEventBookingId(eventBooking.getId());
        checkout.setEventBookingToken(eventBooking.getToken());
        checkout.setCustomerEmail(email);
        // Stripe veut au moins 30 minutes après la création de la session : on part de l'instant présent, pas de celui du début de la demande.
        checkout.setExpiresAt(clock.instant().plus(EventBooking.PAYMENT_SESSION_DURATION));
        if (reservation != null) {
            checkout.setUsedGiftCardId(giftCard.getId());
            checkout.setUsedGiftCardAmount(BigDecimal.valueOf(quote.giftCardCents(), 2));
        }
        try {
            checkout = checkoutProvider.write(checkout);
        } catch (RuntimeException e) {
            if (reservation != null) {
                giftCard.release(reservation, clock.instant());
                giftCardProvider.write(giftCard);
            }
            eventBooking.setState(EventBookingState.EXPIRED);
            eventBookingProvider.write(eventBooking);
            throw new RuntimeException("Le paiement n'a pas pu être préparé. Réessayez dans un instant.", e);
        }
        eventBooking.setStripeCheckoutSessionId(checkout.getSession().getId().getStripe());
        eventBooking = eventBookingProvider.write(eventBooking);
        if (reservation != null) {
            // La réservation suit la session : à la confirmation elle devient une utilisation, sinon elle est rendue.
            reservation.setCheckoutSessionId(checkout.getSession().getId().getStripe());
            giftCardProvider.write(giftCard);
        }
        return new Result(eventBooking, checkout.getSession().getUri());
    }

    private static CheckoutItem item(String name, int unitCents, int quantity) {
        CheckoutItem item = new CheckoutItem();
        item.setName(name);
        item.setUnitPrice(BigDecimal.valueOf(unitCents, 2));
        item.setQuantity(quantity);
        return item;
    }

    /** Même effet que {@link ConfirmEventBookingPayment} : retirée de la liste d'attente, reçu envoyé. */
    private void confirm(EventBooking eventBooking, Event event, Collaborator collaborator,
                         Instant now) {
        try {
            eventWaitlistEntryProvider.readIds(eventBooking.getEventId(), eventBooking.getEmail(), null, true)
                    .map(id -> eventWaitlistEntryProvider.read(id).orElseThrow())
                    .forEach(entry -> {
                        entry.setRemovedAt(now);
                        eventWaitlistEntryProvider.write(entry);
                    });
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "La liste d'attente n'a pas été mise à jour pour la réservation "
                    + eventBooking.getId().value() + ".", e);
        }
        // La réservation est confirmée même si le reçu ne part pas : il sera renvoyé plus tard.
        try {
            mailProvider.send(EventMails.bookingConfirmation(eventBooking, event, collaborator, publicBaseUrl));
            eventBooking.setConfirmationEmailSentAt(now);
            eventBookingProvider.write(eventBooking);
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Le reçu de la réservation " + eventBooking.getId().value()
                    + " n'est pas parti, il sera renvoyé plus tard.", e);
        }
    }

    /** Rend au solde une réservation mise de côté, sans jamais masquer l'erreur d'origine. */
    private void releaseQuietly(GiftCardId giftCardId, String reservationId) {
        try {
            GiftCard card = giftCardProvider.read(giftCardId).orElse(null);
            if (card == null) {
                return;
            }
            card.getMovements().stream()
                    .filter(movement -> movement.getId() != null && reservationId.equals(movement.getId().value()))
                    .findFirst()
                    .ifPresent(own -> card.release(own, clock.instant()));
            giftCardProvider.write(card);
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Le solde réservé sur la carte " + giftCardId.value() + " n'a pas pu être rendu.", e);
        }
    }

    /** Clé du journal de la carte pour une réservation couverte sans session Stripe. */
    static String giftCardKeyOf(EventBooking eventBooking) {
        return "event-booking:" + eventBooking.getId().value();
    }

    /**
     * @param paymentUri page de paiement où envoyer la personne ; null quand une carte cadeau couvre tout
     *                   (la réservation est alors déjà confirmée)
     */
    public record Result(
            EventBooking booking,
            URI paymentUri
    ) {
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String strip(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public record Command(
            EventId eventId,
            String firstName,
            String lastName,
            String email,
            String phone,
            Integer seats,
            String giftCardCode,
            boolean acceptedConditions
    ) {
    }

}
