package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import me.noynto.eosa.application.ConfirmWorkshopBookingPayment;

/**
 * Retour de la personne après le paiement : le site interroge Stripe et confirme la réservation si le paiement a
 * abouti, puis affiche la page de la réservation. Il constate un paiement que Stripe a déjà décidé, il n'en
 * déclenche aucun, et ce n'est pas un lien d'e-mail : un {@code GET} suffit, comme pour les cartes cadeau.
 */
public record GetWorkshopBookingPaidHandler(
        ConfirmWorkshopBookingPayment confirmWorkshopBookingPayment
) implements Handler {

    @Override
    public void handle(Context ctx) {
        String token = ctx.pathParam("token");
        try {
            confirmWorkshopBookingPayment.handle(new ConfirmWorkshopBookingPayment.Command(token));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        ctx.redirect("/workshops/bookings/" + token, HttpStatus.SEE_OTHER);
    }

}
