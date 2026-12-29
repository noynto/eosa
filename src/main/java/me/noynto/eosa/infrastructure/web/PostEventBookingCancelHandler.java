package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import me.noynto.eosa.application.CancelEventBookingByParticipant;

/**
 * Bouton « Confirmer l'annulation » : annule si c'est encore possible, puis réaffiche la page du lien
 * avec le nouvel état (annulée, ou trop tard).
 */
public record PostEventBookingCancelHandler(
        CancelEventBookingByParticipant cancelEventBookingByParticipant
) implements Handler {

    @Override
    public void handle(Context ctx) {
        String token = ctx.pathParam("token");
        try {
            cancelEventBookingByParticipant.handle(new CancelEventBookingByParticipant.Command(token));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        ctx.redirect("/events/bookings/" + token + "/cancel", HttpStatus.SEE_OTHER);
    }

}
