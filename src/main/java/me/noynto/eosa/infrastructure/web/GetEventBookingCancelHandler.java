package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadEventBooking;
import me.noynto.eosa.service.EventMails;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventDates;
import me.noynto.eosa.event.EventJewelPrices;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

/**
 * Page du lien « annuler votre réservation » de l'e-mail récapitulatif. Comme pour la confirmation,
 * un simple affichage n'annule rien : l'annulation se fait avec le bouton, en POST.
 */
public record GetEventBookingCancelHandler(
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
        Instant cancellationDeadline = event.getCancellationDeadline();
        boolean cancelled = booking.getState() == EventBookingState.CANCELLED;
        boolean active = booking.isActive(now) && now.isBefore(event.getStartsAt());
        boolean cancellable = active && now.isBefore(cancellationDeadline);
        boolean tooLate = active && !cancellable;
        boolean notActive = !cancelled && !active;

        Map<String, Object> model = EventMails.eventModel(event, collaborator);
        model.put("title", "Eosa — Annuler ma réservation");
        model.put("description", "Annulation de votre réservation à l'évènement EOSA chez " + collaborator.getName() + ".");
        model.put("ogImageUrl", baseUrl + "/workshops.webp");
        model.put("canonicalUrl", baseUrl + "/events");
        model.put("noindex", true);
        model.put("token", booking.getToken());
        model.put("firstName", booking.getFirstName());
        model.put("cancellationDeadline", EventDates.dateInSentence(cancellationDeadline) + " à " + EventDates.time(cancellationDeadline));
        model.put("cancellable", cancellable);
        model.put("tooLate", tooLate);
        model.put("cancelled", cancelled);
        // Ce qui est rendu : la part payée par carte bancaire et celle de la carte cadeau. Passé le délai, le montant
        // versé reste acquis.
        boolean paidOnline = booking.getConfirmedAt() != null && booking.totalCents() > 0;
        model.put("hasRefund", paidOnline && (cancellable || cancelled));
        model.put("hasCardRefund", booking.cardPaidCents() > 0);
        model.put("cardRefund", EventJewelPrices.euros(booking.cardPaidCents()));
        model.put("hasGiftRefund", booking.getGiftCardCents() > 0);
        model.put("giftRefund", EventJewelPrices.euros(booking.getGiftCardCents()));
        model.put("keptAmount", paidOnline && tooLate);
        model.put("paidTotal", EventJewelPrices.euros(booking.totalCents()));
        model.put("notActive", notActive);
        ctx.render("event-booking-cancel.mustache", model);
    }

}
