package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadStripeSignup;

import java.util.HashMap;
import java.util.Map;

/** Page du lien donné à un collaborateur ; l'inscription chez Stripe s'ouvre avec le bouton, en POST. */
public record GetStripeSignupHandler(ReadStripeSignup readStripeSignup, String baseUrl) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadStripeSignup.Result result;
        try {
            result = readStripeSignup.handle(new ReadStripeSignup.Command(ctx.pathParam("token")));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        var account = result.account();
        boolean done = account.transfersActive() && !account.informationDue();
        Map<String, Object> model = new HashMap<>();
        model.put("title", "Eosa — Recevoir votre part");
        model.put("description", "Inscription d'un collaborateur EOSA pour recevoir sa part.");
        model.put("ogImageUrl", baseUrl + "/workshops.webp");
        model.put("canonicalUrl", baseUrl + "/events");
        model.put("noindex", true);
        model.put("token", ctx.pathParam("token"));
        model.put("collaboratorName", result.collaborator().getName());
        model.put("done", done);
        model.put("pending", !done && !account.informationDue());
        model.put("due", !done && account.informationDue());
        ctx.header("Cache-Control", "no-store");
        ctx.render("collaborator-signup.mustache", model);
    }

}
