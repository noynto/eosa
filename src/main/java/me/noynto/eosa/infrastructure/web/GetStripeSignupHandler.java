package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadStripeSignup;
import me.noynto.eosa.event.InvalidSignupLinkException;

import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Page du lien donné à un collaborateur ; l'inscription chez Stripe s'ouvre avec le bouton, en POST. */
public record GetStripeSignupHandler(ReadStripeSignup readStripeSignup, String baseUrl) implements Handler {

    private static final Logger LOGGER = Logger.getLogger(GetStripeSignupHandler.class.getName());

    @Override
    public void handle(Context ctx) {
        Map<String, Object> model = new HashMap<>();
        model.put("title", "Eosa — Recevoir votre part");
        model.put("description", "Inscription d'un collaborateur EOSA pour recevoir sa part.");
        model.put("ogImageUrl", baseUrl + "/workshops.webp");
        model.put("canonicalUrl", baseUrl + "/events");
        model.put("noindex", true);
        ctx.header("Cache-Control", "no-store");
        ReadStripeSignup.Result result;
        try {
            result = readStripeSignup.handle(new ReadStripeSignup.Command(ctx.pathParam("token")));
        } catch (InvalidSignupLinkException e) {
            model.put("invalid", true);
            ctx.status(404).render("collaborator-signup.mustache", model);
            return;
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "La page d'inscription d'un collaborateur n'a pas pu être lue.", e);
            model.put("unavailable", true);
            ctx.status(503).render("collaborator-signup.mustache", model);
            return;
        }
        var account = result.account();
        boolean done = account.transfersActive() && !account.informationDue();
        model.put("token", ctx.pathParam("token"));
        model.put("collaboratorName", result.collaborator().getName());
        model.put("done", done);
        model.put("pending", !done && !account.informationDue());
        model.put("due", !done && account.informationDue());
        ctx.render("collaborator-signup.mustache", model);
    }

}
