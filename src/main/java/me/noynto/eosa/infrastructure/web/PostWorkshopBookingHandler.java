package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.RequestWorkshopBooking;
import me.noynto.eosa.shared.WorkshopSessionId;
import io.javalin.http.HttpStatus;

import java.util.Map;

/**
 * Demande de réservation depuis la page d'une session : les places sont retenues et la personne est envoyée payer
 * chez Stripe. Un refus s'affiche sous le formulaire (voir {@link WorkshopFormResponse}).
 */
public record PostWorkshopBookingHandler(
        RequestWorkshopBooking requestWorkshopBooking,
        RequestRateLimiter requestRateLimiter,
        String baseUrl
) implements Handler {

    /**
     * Champ caché aux humains (hors écran, sans tabulation) : seuls les robots le remplissent.
     */
    private static final String HONEYPOT = "website";

    @Override
    public void handle(Context ctx) {
        String firstName = valueOf(ctx, "firstName");
        String email = valueOf(ctx, "email");

        // Robot : on fait comme si la demande était partie, sans rien enregistrer ni envoyer.
        String honeypot = ctx.formParam(HONEYPOT);
        if (honeypot != null && !honeypot.isBlank()) {
            // Un robot n'a rien payé : on le renvoie sur la page des ateliers.
            ctx.redirect("/workshops", HttpStatus.SEE_OTHER);
            return;
        }
        if (!requestRateLimiter.tryAcquire(RequestRateLimiter.clientOf(ctx))) {
            WorkshopFormResponse.error(ctx, baseUrl, "Trop de demandes depuis votre connexion. Réessayez dans une heure, "
                    + "ou écrivez-nous sur Instagram (@eosa.bijoux).");
            return;
        }

        RequestWorkshopBooking.Result result;
        try {
            result = requestWorkshopBooking.handle(new RequestWorkshopBooking.Command(
                    new WorkshopSessionId(ctx.pathParam("id")),
                    firstName,
                    valueOf(ctx, "lastName"),
                    email,
                    valueOf(ctx, "phone"),
                    WorkshopSessionFormat.parseInteger(ctx.formParam("seats")),
                    valueOf(ctx, "giftCard"),
                    ctx.formParam("acceptedConditions") != null
            ));
        } catch (RuntimeException e) {
            WorkshopFormResponse.error(ctx, baseUrl, e.getMessage());
            return;
        }
        // Les places sont retenues : la personne va payer chez Stripe. Une carte cadeau qui couvre tout ne laisse rien à
        // payer : la réservation est déjà confirmée, la personne arrive sur sa page.
        String destination = result.paymentUri() != null
                ? result.paymentUri().toString()
                : "/workshops/bookings/" + result.booking().getToken();
        if (WorkshopFormResponse.isHtmx(ctx)) {
            ctx.header("HX-Redirect", destination);
            ctx.status(HttpStatus.NO_CONTENT);
            return;
        }
        ctx.redirect(destination, HttpStatus.SEE_OTHER);
    }

    private static String valueOf(Context ctx, String field) {
        String value = ctx.formParam(field);
        return value != null ? value : "";
    }

}
