package me.noynto.eosa.service;

import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
import me.noynto.eosa.workshop.WorkshopJewelPrices;
import me.noynto.eosa.workshop.WorkshopDates;
import me.noynto.eosa.workshop.WorkshopRefundState;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionState;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopWaitlistEntry;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Les e-mails d'atelier qui croisent une réservation (ou une inscription en liste d'attente), sa session et son
 * lieu. Chaque méthode construit le {@link Mail} : l'envoi, et l'enregistrement qu'il est parti, restent au
 * cas d'usage.
 */
public final class WorkshopMails {

    private WorkshopMails() {
    }

    /**
     * Réservation gratuite : la place est retenue, le lien confirme l'adresse (la page agit sur un {@code POST}).
     */
    public static Mail bookingConfirmationRequest(WorkshopBooking booking, WorkshopSession session, WorkshopVenue venue, URI publicBaseUrl) {
        String venueAddress = venue.getAddress() + ", " + venue.getPostalCode() + " " + venue.getCity();
        Map<String, Object> model = new HashMap<>();
        model.put("preheader", "Confirmez votre place du " + WorkshopDates.dateInSentence(session.getStartsAt())
                + " chez " + venue.getName() + " : elle est retenue " + WorkshopBooking.PAYMENT_HOLD.toMinutes() + " minutes.");
        model.put("firstName", booking.getFirstName());
        model.put("venueName", venue.getName());
        model.put("venueAddress", venueAddress);
        model.put("date", WorkshopDates.date(session.getStartsAt()));
        model.put("timeRange", WorkshopDates.timeRange(session));
        model.put("duration", WorkshopDates.duration(session.getDurationMinutes()));
        model.put("seatsLabel", booking.getSeats() + (booking.getSeats() > 1 ? " places" : " place"));
        model.put("holdMinutes", WorkshopBooking.PAYMENT_HOLD.toMinutes());
        model.put("confirmUrl", publicBaseUrl + "/workshops/bookings/" + booking.getToken());
        return new Mail(
                booking.getEmail(),
                "Confirmez votre place — Atelier EOSA chez " + venue.getName(),
                "workshop-booking-confirmation-request",
                model
        );
    }

    /**
     * Récapitulatif d'une réservation confirmée.
     */
    public static Mail bookingConfirmation(WorkshopBooking booking, WorkshopSession session, WorkshopVenue venue, URI publicBaseUrl) {
        String venueAddress = venue.getAddress() + ", " + venue.getPostalCode() + " " + venue.getCity();
        var cancellationDeadline = session.getStartsAt().minus(WorkshopBooking.SELF_CANCELLATION_DEADLINE);
        Map<String, Object> model = new HashMap<>();
        model.put("preheader", "Votre place est réservée : rendez-vous le " + WorkshopDates.dateInSentence(session.getStartsAt())
                + " à " + WorkshopDates.time(session.getStartsAt()) + " chez " + venue.getName() + ".");
        model.put("firstName", booking.getFirstName());
        model.put("venueName", venue.getName());
        model.put("venueAddress", venueAddress);
        model.put("mapUrl", "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(venueAddress, StandardCharsets.UTF_8));
        model.put("date", WorkshopDates.date(session.getStartsAt()));
        model.put("timeRange", WorkshopDates.timeRange(session));
        model.put("duration", WorkshopDates.duration(session.getDurationMinutes()));
        model.put("cancellationDeadline", WorkshopDates.dateInSentence(cancellationDeadline) + " à " + WorkshopDates.time(cancellationDeadline));
        model.put("cancelUrl", publicBaseUrl + "/workshops/bookings/" + booking.getToken() + "/cancel");
        // Le reçu : ce qui a été payé en ligne, et ce qui reste à régler sur place selon le bijou.
        boolean paid = booking.getUnitBookingAmountCents() > 0;
        boolean deposit = booking.getBookingAmountKind() == WorkshopBookingAmountKind.DEPOSIT;
        model.put("paid", paid);
        model.put("seatsLabel", booking.getSeats() + (booking.getSeats() > 1 ? " places" : " place"));
        model.put("isDeposit", deposit);
        model.put("amountLabel", deposit ? "Acompte" : "Supplément");
        model.put("unit", WorkshopJewelPrices.euros(booking.getUnitBookingAmountCents()));
        model.put("total", WorkshopJewelPrices.euros(booking.getSeats() * booking.getUnitBookingAmountCents()));
        model.put("hasGiftCard", booking.getGiftCardCents() > 0);
        model.put("giftCardAmount", WorkshopJewelPrices.euros(booking.getGiftCardCents()));
        model.put("hasCardAmount", booking.cardPaidCents() > 0);
        model.put("cardAmount", WorkshopJewelPrices.euros(booking.cardPaidCents()));
        model.put("necklacePrice", WorkshopJewelPrices.euros(WorkshopJewelPrices.NECKLACE_CENTS));
        model.put("braceletPrice", WorkshopJewelPrices.euros(WorkshopJewelPrices.BRACELET_CENTS));
        model.put("necklaceOnSite", WorkshopJewelPrices.euros(WorkshopPricing.onSite(
                booking.getBookingAmountKind(), WorkshopJewelPrices.NECKLACE_CENTS, booking.getUnitBookingAmountCents())));
        model.put("braceletOnSite", WorkshopJewelPrices.euros(WorkshopPricing.onSite(
                booking.getBookingAmountKind(), WorkshopJewelPrices.BRACELET_CENTS, booking.getUnitBookingAmountCents())));
        return new Mail(
                booking.getEmail(),
                "Votre réservation est confirmée — Atelier EOSA chez " + venue.getName(),
                "workshop-booking-confirmation",
                model
        );
    }

    /**
     * L'horaire d'une session change : l'ancien et le nouveau sont indiqués, avec le lien d'annulation
     * (le délai de 72 h se calcule sur le nouvel horaire).
     */
    public static Mail bookingRescheduled(WorkshopBooking booking, WorkshopSession session, WorkshopVenue venue,
                                          Instant previousStartsAt, int previousDurationMinutes, URI publicBaseUrl) {
        String venueAddress = venue.getAddress() + ", " + venue.getPostalCode() + " " + venue.getCity();
        var previousSession = new WorkshopSession();
        previousSession.setStartsAt(previousStartsAt);
        previousSession.setDurationMinutes(previousDurationMinutes);
        var cancellationDeadline = session.getStartsAt().minus(WorkshopBooking.SELF_CANCELLATION_DEADLINE);
        Map<String, Object> model = new HashMap<>();
        model.put("preheader", "Votre atelier chez " + venue.getName() + " a lieu le "
                + WorkshopDates.dateInSentence(session.getStartsAt()) + " à " + WorkshopDates.time(session.getStartsAt()) + ".");
        model.put("firstName", booking.getFirstName());
        model.put("venueName", venue.getName());
        model.put("venueAddress", venueAddress);
        model.put("mapUrl", "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(venueAddress, StandardCharsets.UTF_8));
        model.put("previousDate", WorkshopDates.date(previousStartsAt));
        model.put("previousTimeRange", WorkshopDates.timeRange(previousSession));
        model.put("date", WorkshopDates.date(session.getStartsAt()));
        model.put("timeRange", WorkshopDates.timeRange(session));
        model.put("duration", WorkshopDates.duration(session.getDurationMinutes()));
        model.put("cancellationDeadline", WorkshopDates.dateInSentence(cancellationDeadline) + " à " + WorkshopDates.time(cancellationDeadline));
        model.put("cancelUrl", publicBaseUrl + "/workshops/bookings/" + booking.getToken() + "/cancel");
        return new Mail(
                booking.getEmail(),
                "Votre atelier a changé — Atelier EOSA chez " + venue.getName(),
                "workshop-booking-rescheduled",
                model
        );
    }

    /**
     * Annulation d'une réservation. Le message diffère selon que la session entière est annulée ou seulement
     * la réservation.
     */
    public static Mail bookingCancellation(WorkshopBooking booking, WorkshopSession session, WorkshopVenue venue, URI publicBaseUrl) {
        boolean sessionCancelled = session.getState() == WorkshopSessionState.CANCELLED;
        Map<String, Object> model = new HashMap<>();
        model.put("preheader", sessionCancelled
                ? "L'atelier du " + WorkshopDates.dateInSentence(session.getStartsAt()) + " chez " + venue.getName() + " est annulé."
                : "Votre réservation pour l'atelier du " + WorkshopDates.dateInSentence(session.getStartsAt()) + " est annulée.");
        model.put("firstName", booking.getFirstName());
        model.put("sessionCancelled", sessionCancelled);
        model.put("venueName", venue.getName());
        model.put("date", WorkshopDates.date(session.getStartsAt()));
        model.put("timeRange", WorkshopDates.timeRange(session));
        model.put("workshopsUrl", publicBaseUrl + "/workshops");
        // Ce qui est rendu : la part payée par carte bancaire (remboursée par Stripe) et celle de la carte cadeau
        // (recréditée sur la carte). Une demande jamais confirmée n'avait rien versé.
        boolean refunded = booking.getConfirmedAt() != null && booking.totalCents() > 0
                && booking.getRefundState() != WorkshopRefundState.NONE;
        model.put("hasRefund", refunded);
        model.put("hasCardRefund", refunded && booking.cardPaidCents() > 0);
        model.put("cardRefund", WorkshopJewelPrices.euros(booking.cardPaidCents()));
        model.put("hasGiftRefund", refunded && booking.getGiftCardCents() > 0);
        model.put("giftRefund", WorkshopJewelPrices.euros(booking.getGiftCardCents()));
        return new Mail(
                booking.getEmail(),
                (sessionCancelled ? "Atelier annulé" : "Réservation annulée") + " — Atelier EOSA chez " + venue.getName(),
                "workshop-booking-cancellation",
                model
        );
    }

    /**
     * Annulation de la session, pour une personne qui était en liste d'attente.
     */
    public static Mail waitlistSessionCancellation(WorkshopWaitlistEntry entry, WorkshopSession session, WorkshopVenue venue, URI publicBaseUrl) {
        Map<String, Object> model = new HashMap<>();
        model.put("preheader", "L'atelier du " + WorkshopDates.dateInSentence(session.getStartsAt())
                + " chez " + venue.getName() + " est annulé.");
        model.put("firstName", entry.getFirstName());
        model.put("sessionCancelled", true);
        model.put("waitlisted", true);
        model.put("venueName", venue.getName());
        model.put("date", WorkshopDates.date(session.getStartsAt()));
        model.put("timeRange", WorkshopDates.timeRange(session));
        model.put("workshopsUrl", publicBaseUrl + "/workshops");
        return new Mail(
                entry.getEmail(),
                "Atelier annulé — Atelier EOSA chez " + venue.getName(),
                "workshop-booking-cancellation",
                model
        );
    }

    /**
     * Relance manuelle de la liste d'attente : il reste des places sur une session ouverte aux réservations.
     */
    public static Mail waitlistReminder(WorkshopWaitlistEntry entry, WorkshopSession session, WorkshopVenue venue, int freePlaces, URI publicBaseUrl) {
        Map<String, Object> model = new HashMap<>();
        model.put("preheader", "Il reste des places pour l'atelier du "
                + WorkshopDates.dateInSentence(session.getStartsAt()) + " chez " + venue.getName() + ".");
        model.put("firstName", entry.getFirstName());
        model.put("placesLabel", freePlaces == 1 ? "il reste une place" : "il reste " + freePlaces + " places");
        model.put("venueName", venue.getName());
        model.put("date", WorkshopDates.date(session.getStartsAt()));
        model.put("timeRange", WorkshopDates.timeRange(session));
        model.put("sessionUrl", publicBaseUrl + "/workshops/sessions/" + session.getId().value());
        model.put("leaveUrl", publicBaseUrl + "/workshops/waitlist/" + entry.getToken() + "/leave");
        return new Mail(
                entry.getEmail(),
                "Il reste des places — Atelier EOSA chez " + venue.getName(),
                "workshop-waitlist-reminder",
                model
        );
    }

    /**
     * Une place s'est libérée, pour une personne en liste d'attente.
     */
    public static Mail waitlistPlaceAvailable(WorkshopWaitlistEntry entry, WorkshopSession session, WorkshopVenue venue, URI publicBaseUrl) {
        Map<String, Object> model = new HashMap<>();
        model.put("preheader", "Une place vient de se libérer pour l'atelier du "
                + WorkshopDates.dateInSentence(session.getStartsAt()) + " chez " + venue.getName() + ".");
        model.put("firstName", entry.getFirstName());
        model.put("venueName", venue.getName());
        model.put("date", WorkshopDates.date(session.getStartsAt()));
        model.put("timeRange", WorkshopDates.timeRange(session));
        model.put("sessionUrl", publicBaseUrl + "/workshops/sessions/" + session.getId().value());
        model.put("leaveUrl", publicBaseUrl + "/workshops/waitlist/" + entry.getToken() + "/leave");
        return new Mail(
                entry.getEmail(),
                "Une place s'est libérée — Atelier EOSA chez " + venue.getName(),
                "workshop-waitlist-place-available",
                model
        );
    }

}
