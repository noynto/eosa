package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import me.noynto.eosa.application.ConfirmFreeWorkshopBooking;

/**
 * Bouton « Confirmer ma réservation » d'une réservation gratuite : confirme l'adresse, puis réaffiche la page de la
 * réservation avec son nouvel état.
 */
public record PostWorkshopBookingConfirmHandler(
        ConfirmFreeWorkshopBooking confirmFreeWorkshopBooking
) implements Handler {

    @Override
    public void handle(Context ctx) {
        String token = ctx.pathParam("token");
        try {
            confirmFreeWorkshopBooking.handle(new ConfirmFreeWorkshopBooking.Command(token));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        ctx.redirect("/workshops/bookings/" + token, HttpStatus.SEE_OTHER);
    }

}
