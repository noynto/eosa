package me.noynto.eosa.service;

import me.noynto.eosa.mail.Mail;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.event.EventDates;
import me.noynto.eosa.event.EventRefundState;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.EventWaitlistEntry;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;

/**
 * Les e-mails d'atelier qui croisent une réservation (ou une inscription en liste d'attente), sa session et son
 * lieu. Chaque méthode construit le {@link Mail} : l'envoi, et l'enregistrement qu'il est parti, restent au
 * cas d'usage.
 */
public final class EventMails {

    private EventMails() {
    }

    /** Ce que tous les e-mails d'un évènement affichent : son nom, sa date, son lieu et l'activité du collaborateur. */
    public static Map<String, Object> eventModel(Event event, Collaborator collaborator) {
        String collaboratorAddress = collaborator.getAddress() + ", " + collaborator.getPostalCode() + " " + collaborator.getCity();
        var start = event.getStartsAt().atZone(Event.ZONE);
        Map<String, Object> model = new HashMap<>();
        model.put("label", "Évènement collaboratif");
        model.put("eventName", event.getEventName());
        // Dans une phrase : « pour l’atelier bijoux », ou « pour Bijoux & Yoga ».
        model.put("eventPhrase", event.hasActivity() ? event.getEventName() : "la création de bijoux");
        model.put("hasActivity", event.hasActivity());
        model.put("activityName", event.hasActivity() ? event.getActivityName() : "");
        model.put("activityDescription", event.getActivityDescription() != null ? event.getActivityDescription() : "");
        model.put("day", String.valueOf(start.getDayOfMonth()));
        model.put("month", start.getMonth().getDisplayName(TextStyle.SHORT, Locale.FRENCH));
        model.put("collaboratorName", collaborator.getName());
        model.put("collaboratorAddress", collaboratorAddress);
        model.put("mapUrl", "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(collaboratorAddress, StandardCharsets.UTF_8));
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("duration", EventDates.duration(event.getDurationMinutes()));
        return model;
    }

    /** « Bijoux & Yoga chez … », ou « Création de bijoux chez … » sans activité : pour l'objet des e-mails. */
    public static String subjectName(Event event, Collaborator collaborator) {
        return event.getEventName() + " chez " + collaborator.getName();
    }

    /** Ce qui a été payé en ligne par la réservation, et ce qui reste à régler sur place selon le bijou. */
    public static void putAmounts(Map<String, Object> model, EventBooking booking) {
        int seats = booking.getSeats();
        int deposit = booking.getUnitBookingAmountCents();
        model.put("paid", deposit > 0);
        model.put("seats", seats);
        model.put("seatsLabel", seats + (seats > 1 ? " places" : " place"));
        model.put("seatsSentence", seats > 1 ? "Vos " + seats + " places sont réservées" : "Votre place est réservée");
        model.put("unit", EventJewelPrices.euros(deposit));
        model.put("depositTotal", EventJewelPrices.euros(seats * deposit));
        model.put("activityUnit", EventJewelPrices.euros(booking.getUnitActivityAmountCents()));
        model.put("activityTotal", EventJewelPrices.euros(seats * booking.getUnitActivityAmountCents()));
        model.put("total", EventJewelPrices.euros(booking.totalCents()));
        model.put("hasGiftCard", booking.getGiftCardCents() > 0);
        model.put("giftCardAmount", EventJewelPrices.euros(booking.getGiftCardCents()));
        model.put("hasCardAmount", booking.cardPaidCents() > 0);
        model.put("cardAmount", EventJewelPrices.euros(booking.cardPaidCents()));
        model.put("necklacePrice", EventJewelPrices.euros(EventJewelPrices.NECKLACE_CENTS));
        model.put("braceletPrice", EventJewelPrices.euros(EventJewelPrices.BRACELET_CENTS));
        model.put("necklaceOnSite", EventJewelPrices.euros(EventPricing.onSite(EventJewelPrices.NECKLACE_CENTS, deposit)));
        model.put("braceletOnSite", EventJewelPrices.euros(EventPricing.onSite(EventJewelPrices.BRACELET_CENTS, deposit)));
    }

    /**
     * Réservation gratuite : la place est retenue, le lien confirme l'adresse (la page agit sur un {@code POST}).
     */
    public static Mail bookingConfirmationRequest(EventBooking booking, Event event, Collaborator collaborator, URI publicBaseUrl) {
        String collaboratorAddress = collaborator.getAddress() + ", " + collaborator.getPostalCode() + " " + collaborator.getCity();
        Map<String, Object> model = eventModel(event, collaborator);
        model.put("preheader", "Confirmez votre place du " + EventDates.dateInSentence(event.getStartsAt())
                + " chez " + collaborator.getName() + " : elle est retenue " + EventBooking.PAYMENT_HOLD.toMinutes() + " minutes.");
        model.put("firstName", booking.getFirstName());
        model.put("collaboratorName", collaborator.getName());
        model.put("collaboratorAddress", collaboratorAddress);
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("duration", EventDates.duration(event.getDurationMinutes()));
        model.put("seatsLabel", booking.getSeats() + (booking.getSeats() > 1 ? " places" : " place"));
        model.put("holdMinutes", EventBooking.PAYMENT_HOLD.toMinutes());
        model.put("confirmUrl", publicBaseUrl + "/events/bookings/" + booking.getToken());
        return new Mail(
                booking.getEmail(),
                "Confirmez votre place — " + subjectName(event, collaborator),
                "event-booking-confirmation-request",
                model
        );
    }

    /**
     * Récapitulatif d'une réservation confirmée.
     */
    public static Mail bookingConfirmation(EventBooking booking, Event event, Collaborator collaborator, URI publicBaseUrl) {
        String collaboratorAddress = collaborator.getAddress() + ", " + collaborator.getPostalCode() + " " + collaborator.getCity();
        var cancellationDeadline = event.getCancellationDeadline();
        Map<String, Object> model = eventModel(event, collaborator);
        model.put("preheader", "Votre place est réservée : rendez-vous le " + EventDates.dateInSentence(event.getStartsAt())
                + " à " + EventDates.time(event.getStartsAt()) + " chez " + collaborator.getName() + ".");
        model.put("firstName", booking.getFirstName());
        model.put("collaboratorName", collaborator.getName());
        model.put("collaboratorAddress", collaboratorAddress);
        model.put("mapUrl", "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(collaboratorAddress, StandardCharsets.UTF_8));
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("duration", EventDates.duration(event.getDurationMinutes()));
        model.put("cancellationDeadline", EventDates.dateInSentence(cancellationDeadline) + " à " + EventDates.time(cancellationDeadline));
        model.put("cancelUrl", publicBaseUrl + "/events/bookings/" + booking.getToken() + "/cancel");
        // Réservée après la limite, la réservation n'a jamais été annulable.
        model.put("refundable", booking.getConfirmedAt() == null || booking.getConfirmedAt().isBefore(cancellationDeadline));
        putAmounts(model, booking);
        return new Mail(
                booking.getEmail(),
                "Votre réservation est confirmée — " + subjectName(event, collaborator),
                "event-booking-confirmation",
                model
        );
    }

    /**
     * L'horaire d'une session change : l'ancien et le nouveau sont indiqués, avec le lien d'annulation
     * (le délai d'annulation se calcule sur le nouvel horaire).
     */
    public static Mail bookingRescheduled(EventBooking booking, Event event, Collaborator collaborator,
                                          Instant previousStartsAt, int previousDurationMinutes, URI publicBaseUrl) {
        String collaboratorAddress = collaborator.getAddress() + ", " + collaborator.getPostalCode() + " " + collaborator.getCity();
        var previousEvent = new Event();
        previousEvent.setStartsAt(previousStartsAt);
        previousEvent.setDurationMinutes(previousDurationMinutes);
        var cancellationDeadline = event.getCancellationDeadline();
        Map<String, Object> model = eventModel(event, collaborator);
        model.put("preheader", "Votre évènement chez " + collaborator.getName() + " a lieu le "
                + EventDates.dateInSentence(event.getStartsAt()) + " à " + EventDates.time(event.getStartsAt()) + ".");
        model.put("firstName", booking.getFirstName());
        model.put("collaboratorName", collaborator.getName());
        model.put("collaboratorAddress", collaboratorAddress);
        model.put("mapUrl", "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(collaboratorAddress, StandardCharsets.UTF_8));
        model.put("previousDate", EventDates.date(previousStartsAt));
        model.put("previousTimeRange", EventDates.timeRange(previousEvent));
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("duration", EventDates.duration(event.getDurationMinutes()));
        model.put("cancellationDeadline", EventDates.dateInSentence(cancellationDeadline) + " à " + EventDates.time(cancellationDeadline));
        model.put("cancelUrl", publicBaseUrl + "/events/bookings/" + booking.getToken() + "/cancel");
        return new Mail(
                booking.getEmail(),
                "Votre évènement a changé — " + subjectName(event, collaborator),
                "event-booking-rescheduled",
                model
        );
    }

    /**
     * Annulation d'une réservation. Le message diffère selon que la session entière est annulée ou seulement
     * la réservation.
     */
    public static Mail bookingCancellation(EventBooking booking, Event event, Collaborator collaborator, URI publicBaseUrl) {
        boolean eventCancelled = event.getState() == EventState.CANCELLED;
        Map<String, Object> model = eventModel(event, collaborator);
        model.put("preheader", eventCancelled
                ? "L'évènement du " + EventDates.dateInSentence(event.getStartsAt()) + " chez " + collaborator.getName() + " est annulé."
                : "Votre réservation pour l'évènement du " + EventDates.dateInSentence(event.getStartsAt()) + " est annulée.");
        model.put("firstName", booking.getFirstName());
        model.put("eventCancelled", eventCancelled);
        model.put("collaboratorName", collaborator.getName());
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("eventsUrl", publicBaseUrl + "/events");
        // Ce qui est rendu : la part payée par carte bancaire (remboursée par Stripe) et celle de la carte cadeau
        // (recréditée sur la carte). Une demande jamais confirmée n'avait rien versé.
        boolean refunded = booking.getConfirmedAt() != null && booking.totalCents() > 0
                && booking.getRefundState() != EventRefundState.NONE;
        model.put("hasRefund", refunded);
        model.put("hasCardRefund", refunded && booking.cardPaidCents() > 0);
        model.put("cardRefund", EventJewelPrices.euros(booking.cardPaidCents()));
        model.put("hasGiftRefund", refunded && booking.getGiftCardCents() > 0);
        model.put("giftRefund", EventJewelPrices.euros(booking.getGiftCardCents()));
        return new Mail(
                booking.getEmail(),
                (eventCancelled ? "Évènement annulé" : "Réservation annulée") + " — " + subjectName(event, collaborator),
                "event-booking-cancellation",
                model
        );
    }

    /**
     * Annulation de la session, pour une personne qui était en liste d'attente.
     */
    public static Mail waitlistEventCancellation(EventWaitlistEntry entry, Event event, Collaborator collaborator, URI publicBaseUrl) {
        Map<String, Object> model = eventModel(event, collaborator);
        model.put("preheader", "L'évènement du " + EventDates.dateInSentence(event.getStartsAt())
                + " chez " + collaborator.getName() + " est annulé.");
        model.put("firstName", entry.getFirstName());
        model.put("eventCancelled", true);
        model.put("waitlisted", true);
        model.put("collaboratorName", collaborator.getName());
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("eventsUrl", publicBaseUrl + "/events");
        return new Mail(
                entry.getEmail(),
                "Évènement annulé — " + subjectName(event, collaborator),
                "event-booking-cancellation",
                model
        );
    }

    /**
     * Relance manuelle de la liste d'attente : il reste des places sur une session ouverte aux réservations.
     */
    public static Mail waitlistReminder(EventWaitlistEntry entry, Event event, Collaborator collaborator, int freePlaces, URI publicBaseUrl) {
        Map<String, Object> model = eventModel(event, collaborator);
        model.put("preheader", "Il reste des places pour l'évènement du "
                + EventDates.dateInSentence(event.getStartsAt()) + " chez " + collaborator.getName() + ".");
        model.put("firstName", entry.getFirstName());
        model.put("placesLabel", freePlaces == 1 ? "il reste une place" : "il reste " + freePlaces + " places");
        model.put("collaboratorName", collaborator.getName());
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("eventUrl", publicBaseUrl + "/events/" + event.getId().value());
        model.put("leaveUrl", publicBaseUrl + "/events/waitlist/" + entry.getToken() + "/leave");
        return new Mail(
                entry.getEmail(),
                "Il reste des places — " + subjectName(event, collaborator),
                "event-waitlist-reminder",
                model
        );
    }

    /**
     * Une place s'est libérée, pour une personne en liste d'attente.
     */
    public static Mail waitlistPlaceAvailable(EventWaitlistEntry entry, Event event, Collaborator collaborator, URI publicBaseUrl) {
        Map<String, Object> model = eventModel(event, collaborator);
        model.put("preheader", "Une place vient de se libérer pour l'évènement du "
                + EventDates.dateInSentence(event.getStartsAt()) + " chez " + collaborator.getName() + ".");
        model.put("firstName", entry.getFirstName());
        model.put("collaboratorName", collaborator.getName());
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("eventUrl", publicBaseUrl + "/events/" + event.getId().value());
        model.put("leaveUrl", publicBaseUrl + "/events/waitlist/" + entry.getToken() + "/leave");
        return new Mail(
                entry.getEmail(),
                "Une place s'est libérée — " + subjectName(event, collaborator),
                "event-waitlist-place-available",
                model
        );
    }

}
