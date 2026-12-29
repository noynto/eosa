package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadWorkshopBooking;
import me.noynto.eosa.service.WorkshopPricing;
import me.noynto.eosa.workshop.WorkshopBooking;
import me.noynto.eosa.workshop.WorkshopBookingState;
import me.noynto.eosa.workshop.WorkshopDates;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopJewelPrices;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Page d'une réservation, atteinte par son jeton : en attente du paiement, confirmée, expirée ou annulée. Elle
 * n'agit sur rien : la confirmation du paiement a sa propre adresse ({@link GetWorkshopBookingPaidHandler}).
 */
public record GetWorkshopBookingHandler(
        ReadWorkshopBooking readWorkshopBooking,
        Clock clock,
        String baseUrl
) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadWorkshopBooking.Result overview;
        try {
            overview = readWorkshopBooking.handle(new ReadWorkshopBooking.Command(ctx.pathParam("token")));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        var booking = overview.booking();
        var session = overview.session();
        var venue = overview.venue();
        Instant now = clock.instant();
        boolean awaiting = booking.isAwaitingPayment(now);
        boolean confirmed = booking.getState() == WorkshopBookingState.CONFIRMED
                || booking.getState() == WorkshopBookingState.ATTENDED
                || booking.getState() == WorkshopBookingState.NO_SHOW;
        boolean cancelled = booking.getState() == WorkshopBookingState.CANCELLED;
        boolean expired = !awaiting && !confirmed && !cancelled;
        String venueAddress = venue.getAddress() + ", " + venue.getPostalCode() + " " + venue.getCity();
        boolean hasVenueImage = venue.getImageId() != null;
        Instant cancellationDeadline = session.getCancellationDeadline();
        boolean hasAmount = booking.getUnitBookingAmountCents() > 0;

        Map<String, Object> model = new HashMap<>();
        var start = session.getStartsAt().atZone(WorkshopSession.ZONE);
        model.put("eventName", session.getEventName());
        model.put("day", start.getDayOfMonth());
        model.put("month", start.getMonth().getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.FRENCH));
        model.put("title", confirmed ? "Eosa — Réservation confirmée" : "Eosa — Votre réservation");
        model.put("description", "Votre réservation à l'évènement EOSA chez " + venue.getName() + ".");
        model.put("ogImageUrl", baseUrl + "/workshops.webp");
        model.put("canonicalUrl", baseUrl + "/workshops");
        model.put("noindex", true);
        model.put("token", booking.getToken());
        model.put("sessionId", session.getId().value());
        model.put("firstName", booking.getFirstName());
        model.put("email", booking.getEmail());
        model.put("venueName", venue.getName());
        model.put("venueAddress", venueAddress);
        model.put("mapUrl", "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(venueAddress, StandardCharsets.UTF_8));
        model.put("hasVenueImage", hasVenueImage);
        model.put("venueImageId", hasVenueImage ? venue.getImageId().value() : "");
        model.put("date", WorkshopDates.date(session.getStartsAt()));
        model.put("timeRange", WorkshopDates.timeRange(session));
        model.put("duration", WorkshopDates.duration(session.getDurationMinutes()));
        // Une réservation gratuite attend la confirmation de l'adresse, une payante son paiement.
        model.put("awaiting", awaiting && hasAmount);
        model.put("awaitingConfirmation", awaiting && !hasAmount);
        model.put("confirmed", confirmed);
        model.put("cancelled", cancelled);
        model.put("expired", expired);
        model.put("canStillCancel", confirmed && now.isBefore(cancellationDeadline));
        model.put("cancellationDeadline", WorkshopDates.dateInSentence(cancellationDeadline) + " à " + WorkshopDates.time(cancellationDeadline));
        model.put("hasAmount", hasAmount);
        model.put("seatsLabel", booking.getSeats() + (booking.getSeats() > 1 ? " places" : " place"));
        model.put("heldSentence", booking.getSeats() > 1
                ? "vos " + booking.getSeats() + " places sont retenues" : "votre place est retenue");
        model.put("total", WorkshopJewelPrices.euros(booking.totalCents()));
        model.put("hasGiftCard", booking.getGiftCardCents() > 0);
        model.put("giftCardAmount", WorkshopJewelPrices.euros(booking.getGiftCardCents()));
        model.put("hasCardAmount", booking.cardPaidCents() > 0);
        model.put("cardAmount", WorkshopJewelPrices.euros(booking.cardPaidCents()));
        model.put("necklacePrice", WorkshopJewelPrices.euros(WorkshopJewelPrices.NECKLACE_CENTS));
        model.put("braceletPrice", WorkshopJewelPrices.euros(WorkshopJewelPrices.BRACELET_CENTS));
        model.put("necklaceOnSite", WorkshopJewelPrices.euros(WorkshopPricing.onSite(
                WorkshopJewelPrices.NECKLACE_CENTS, booking.getUnitBookingAmountCents())));
        model.put("braceletOnSite", WorkshopJewelPrices.euros(WorkshopPricing.onSite(
                WorkshopJewelPrices.BRACELET_CENTS, booking.getUnitBookingAmountCents())));
        ctx.render("workshop-booking.mustache", model);
    }

}
