package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import me.noynto.eosa.application.ConfirmFreeEventBooking;

/**
 * Bouton « Confirmer ma réservation » d'une réservation gratuite : confirme l'adresse, puis réaffiche la page de la
 * réservation avec son nouvel état.
 */
public record PostEventBookingConfirmHandler(
        ConfirmFreeEventBooking confirmFreeEventBooking
) implements Handler {

    @Override
    public void handle(Context ctx) {
        String token = ctx.pathParam("token");
        try {
            confirmFreeEventBooking.handle(new ConfirmFreeEventBooking.Command(token));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        ctx.redirect("/events/bookings/" + token, HttpStatus.SEE_OTHER);
    }

}
