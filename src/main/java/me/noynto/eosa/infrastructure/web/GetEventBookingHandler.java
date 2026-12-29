package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadEventBooking;
import me.noynto.eosa.service.EventPricing;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventDates;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventJewelPrices;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Page d'une réservation, atteinte par son jeton : en attente du paiement, confirmée, expirée ou annulée. Elle
 * n'agit sur rien : la confirmation du paiement a sa propre adresse ({@link GetEventBookingPaidHandler}).
 */
public record GetEventBookingHandler(
        ReadEventBooking readEventBooking,
        Clock clock,
        String baseUrl
) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadEventBooking.Result overview;
        try {
            overview = readEventBooking.handle(new ReadEventBooking.Command(ctx.pathParam("token")));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        var booking = overview.booking();
        var event = overview.event();
        var collaborator = overview.collaborator();
        Instant now = clock.instant();
        boolean awaiting = booking.isAwaitingPayment(now);
        boolean confirmed = booking.getState() == EventBookingState.CONFIRMED
                || booking.getState() == EventBookingState.ATTENDED
                || booking.getState() == EventBookingState.NO_SHOW;
        boolean cancelled = booking.getState() == EventBookingState.CANCELLED;
        boolean expired = !awaiting && !confirmed && !cancelled;
        String collaboratorAddress = collaborator.getAddress() + ", " + collaborator.getPostalCode() + " " + collaborator.getCity();
        boolean hasCollaboratorImage = collaborator.getImageId() != null;
        Instant cancellationDeadline = event.getCancellationDeadline();
        boolean hasAmount = booking.getUnitBookingAmountCents() > 0;

        Map<String, Object> model = new HashMap<>();
        var start = event.getStartsAt().atZone(Event.ZONE);
        model.put("eventName", event.getEventName());
        model.put("day", start.getDayOfMonth());
        model.put("month", start.getMonth().getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.FRENCH));
        model.put("title", confirmed ? "Eosa — Réservation confirmée" : "Eosa — Votre réservation");
        model.put("description", "Votre réservation à l'évènement EOSA chez " + collaborator.getName() + ".");
        model.put("ogImageUrl", baseUrl + "/workshops.webp");
        model.put("canonicalUrl", baseUrl + "/events");
        model.put("noindex", true);
        model.put("token", booking.getToken());
        model.put("eventId", event.getId().value());
        model.put("firstName", booking.getFirstName());
        model.put("email", booking.getEmail());
        model.put("collaboratorName", collaborator.getName());
        model.put("collaboratorAddress", collaboratorAddress);
        model.put("mapUrl", "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(collaboratorAddress, StandardCharsets.UTF_8));
        model.put("hasCollaboratorImage", hasCollaboratorImage);
        model.put("collaboratorImageId", hasCollaboratorImage ? collaborator.getImageId().value() : "");
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("duration", EventDates.duration(event.getDurationMinutes()));
        // Une réservation gratuite attend la confirmation de l'adresse, une payante son paiement.
        model.put("awaiting", awaiting && hasAmount);
        model.put("awaitingConfirmation", awaiting && !hasAmount);
        model.put("confirmed", confirmed);
        model.put("cancelled", cancelled);
        model.put("expired", expired);
        model.put("canStillCancel", confirmed && now.isBefore(cancellationDeadline));
        model.put("cancellationDeadline", EventDates.dateInSentence(cancellationDeadline) + " à " + EventDates.time(cancellationDeadline));
        model.put("hasAmount", hasAmount);
        model.put("seatsLabel", booking.getSeats() + (booking.getSeats() > 1 ? " places" : " place"));
        model.put("heldSentence", booking.getSeats() > 1
                ? "vos " + booking.getSeats() + " places sont retenues" : "votre place est retenue");
        model.put("total", EventJewelPrices.euros(booking.totalCents()));
        model.put("hasGiftCard", booking.getGiftCardCents() > 0);
        model.put("giftCardAmount", EventJewelPrices.euros(booking.getGiftCardCents()));
        model.put("hasCardAmount", booking.cardPaidCents() > 0);
        model.put("cardAmount", EventJewelPrices.euros(booking.cardPaidCents()));
        model.put("necklacePrice", EventJewelPrices.euros(EventJewelPrices.NECKLACE_CENTS));
        model.put("braceletPrice", EventJewelPrices.euros(EventJewelPrices.BRACELET_CENTS));
        model.put("necklaceOnSite", EventJewelPrices.euros(EventPricing.onSite(
                EventJewelPrices.NECKLACE_CENTS, booking.getUnitBookingAmountCents())));
        model.put("braceletOnSite", EventJewelPrices.euros(EventPricing.onSite(
                EventJewelPrices.BRACELET_CENTS, booking.getUnitBookingAmountCents())));
        ctx.render("event-booking.mustache", model);
    }

}
