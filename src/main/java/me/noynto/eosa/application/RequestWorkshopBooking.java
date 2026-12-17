package me.noynto.eosa.application;

import me.noynto.eosa.checkout.Checkout;
import me.noynto.eosa.checkout.CheckoutItem;
import me.noynto.eosa.checkout.CheckoutProvider;
import me.noynto.eosa.service.WorkshopPlaces;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopDates;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;

import java.math.BigDecimal;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Demande de réservation : les places sont retenues le temps du paiement, et la personne est envoyée payer chez
 * Stripe. La réservation n'est confirmée qu'au paiement ({@link ConfirmWorkshopBookingPayment}) ; sans paiement dans
 * le délai, les places sont libérées.
 */
public record RequestWorkshopBooking(
        WorkshopSessionProvider workshopSessionProvider,
        WorkshopVenueProvider workshopVenueProvider,
        WorkshopBookingProvider workshopBookingProvider,
        CheckoutProvider checkoutProvider,
        Clock clock
) {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^[0-9 +().-]{6,30}$");
    private static final int MAX_NAME_LENGTH = 100;
    private static final SecureRandom RANDOM = new SecureRandom();

    public Result handle(Command command) {
        // 1. Vérification de la saisie.
        if (command.workshopSessionId == null || command.workshopSessionId.value() == null) {
            throw new RuntimeException("La session est requise.");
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
        if (command.seats == null || command.seats < 1 || command.seats > WorkshopBooking.MAX_SEATS) {
            throw new RuntimeException("Choisissez entre 1 et " + WorkshopBooking.MAX_SEATS + " places.");
        }
        int seats = command.seats;
        if (!command.acceptedConditions()) {
            throw new RuntimeException("Merci d'accepter les conditions de réservation.");
        }

        // 2. La session doit être ouverte à la réservation, et avoir un montant.
        WorkshopSession workshopSession = workshopSessionProvider.read(command.workshopSessionId)
                .orElseThrow(() -> new RuntimeException("Cette session n'existe pas."));
        Instant now = clock.instant();
        if (workshopSession.getState() != WorkshopSessionState.SCHEDULED) {
            throw new RuntimeException("Cette session a été annulée.");
        }
        if (workshopSession.isBookedElsewhere()) {
            throw new RuntimeException("Les inscriptions à cet atelier se font sur le site du lieu.");
        }
        if (workshopSession.getBookingAmountCents() == null) {
            throw new RuntimeException("Cette session ne se réserve pas encore en ligne.");
        }
        if (now.isBefore(workshopSession.getBookingOpensAt())) {
            throw new RuntimeException("Les réservations ne sont pas encore ouvertes.");
        }
        if (!now.isBefore(workshopSession.getStartsAt())) {
            throw new RuntimeException("Cet atelier a déjà commencé.");
        }
        WorkshopVenue workshopVenue = workshopVenueProvider.read(workshopSession.getVenueId()).orElseThrow();

        // 3. Une absence passée bloque la réservation en ligne.
        boolean missedAWorkshop = workshopBookingProvider
                .readIds(null, EnumSet.of(WorkshopBookingState.NO_SHOW), email, null)
                .findAny()
                .isPresent();
        if (missedAWorkshop) {
            throw new RuntimeException("La réservation en ligne n'est pas possible pour cette adresse : "
                    + "contactez-nous sur Instagram (@eosa.bijoux) pour réserver.");
        }

        // 4. Une seule réservation active par adresse sur la session ; une demande non payée à temps n'en est plus une.
        List<WorkshopBooking> activeBookings = workshopBookingProvider
                .readIds(workshopSession.getId(), EnumSet.of(WorkshopBookingState.PENDING_PAYMENT, WorkshopBookingState.CONFIRMED), email, null)
                .map(id -> workshopBookingProvider.read(id).orElseThrow())
                .toList();
        for (WorkshopBooking activeBooking : activeBookings) {
            if (activeBooking.getState() == WorkshopBookingState.PENDING_PAYMENT && !activeBooking.isAwaitingPayment(now)) {
                activeBooking.setState(WorkshopBookingState.EXPIRED);
                workshopBookingProvider.write(activeBooking);
            } else if (activeBooking.getState() == WorkshopBookingState.PENDING_PAYMENT) {
                throw new RuntimeException("Un paiement est déjà en cours pour cette adresse : "
                        + "terminez-le, ou attendez quelques minutes pour recommencer.");
            } else {
                throw new RuntimeException("Vous avez déjà une réservation pour cette session.");
            }
        }

        // 5. Réservation des places. Le montant vient de la session, jamais du formulaire.
        WorkshopBooking workshopBooking = new WorkshopBooking();
        workshopBooking.setSessionId(workshopSession.getId());
        workshopBooking.setFirstName(firstName);
        workshopBooking.setLastName(lastName);
        workshopBooking.setEmail(email);
        workshopBooking.setPhone(phone);
        workshopBooking.setSeats(seats);
        workshopBooking.setBookingAmountKind(workshopSession.getBookingAmountKind());
        workshopBooking.setUnitBookingAmountCents(workshopSession.getBookingAmountCents());
        workshopBooking.setState(WorkshopBookingState.PENDING_PAYMENT);
        workshopBooking.setToken(newToken());
        workshopBooking.setCreatedAt(now);
        workshopBooking = workshopBookingProvider.write(workshopBooking);

        // 6. Demandes simultanées : la réservation est enregistrée avant d'être recomptée. Les réservations les plus
        //    récentes au-delà de la capacité se retirent d'elles-mêmes ; chaque demande faisant le même calcul, il ne
        //    peut pas y avoir plus de places réservées que de places.
        List<WorkshopBooking> occupying = workshopBookingProvider
                .readIds(workshopSession.getId(), WorkshopPlaces.OCCUPYING_STATES, null, null)
                .map(id -> workshopBookingProvider.read(id).orElseThrow())
                .filter(booking -> booking.occupiesAPlace(now))
                .toList();
        int seatsUpToMine = 0;
        for (WorkshopBooking booking : occupying) {
            seatsUpToMine += booking.getSeats();
            if (booking.getId().equals(workshopBooking.getId())) {
                break;
            }
        }
        if (seatsUpToMine > workshopSession.getCapacity()) {
            workshopBooking.setState(WorkshopBookingState.EXPIRED);
            workshopBookingProvider.write(workshopBooking);
            int free = Math.max(0, workshopSession.getCapacity() - (seatsUpToMine - seats));
            throw new RuntimeException(free == 0
                    ? "Désolée, cette session est complète."
                    : "Désolée, il ne reste que " + free + " place" + (free > 1 ? "s" : "") + " sur cette session.");
        }

        // 7. Session de paiement. Sans elle, la réservation ne pourrait jamais être payée : elle expire.
        CheckoutItem item = new CheckoutItem();
        item.setName((workshopBooking.getBookingAmountKind() == WorkshopBookingAmountKind.DEPOSIT
                ? "Acompte" : "Supplément")
                + " — atelier EOSA chez " + workshopVenue.getName() + ", " + WorkshopDates.dateInSentence(workshopSession.getStartsAt()));
        item.setUnitPrice(BigDecimal.valueOf(workshopBooking.getUnitBookingAmountCents(), 2));
        item.setQuantity(seats);
        Checkout checkout = new Checkout();
        checkout.setItems(List.of(item));
        checkout.setWorkshopBookingId(workshopBooking.getId());
        checkout.setWorkshopBookingToken(workshopBooking.getToken());
        checkout.setCustomerEmail(email);
        checkout.setExpiresAt(now.plus(WorkshopBooking.PAYMENT_SESSION_DURATION));
        try {
            checkout = checkoutProvider.write(checkout);
        } catch (RuntimeException e) {
            workshopBooking.setState(WorkshopBookingState.EXPIRED);
            workshopBookingProvider.write(workshopBooking);
            throw new RuntimeException("Le paiement n'a pas pu être préparé. Réessayez dans un instant.", e);
        }
        workshopBooking.setStripeCheckoutSessionId(checkout.getSession().getId().getStripe());
        workshopBooking = workshopBookingProvider.write(workshopBooking);
        return new Result(workshopBooking, checkout.getSession().getUri());
    }

    /**
     * @param paymentUri page de paiement où envoyer la personne
     */
    public record Result(
            WorkshopBooking booking,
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
            WorkshopSessionId workshopSessionId,
            String firstName,
            String lastName,
            String email,
            String phone,
            Integer seats,
            boolean acceptedConditions
    ) {
    }

}
