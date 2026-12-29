package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import me.noynto.eosa.application.StartStripeSignup;

import java.util.logging.Level;
import java.util.logging.Logger;

public record PostStripeSignupHandler(StartStripeSignup startStripeSignup, String baseUrl) implements Handler {

    private static final Logger LOGGER = Logger.getLogger(PostStripeSignupHandler.class.getName());

    @Override
    public void handle(Context ctx) {
        String page = "/collaborators/signup/" + ctx.pathParam("token");
        try {
            var url = startStripeSignup.handle(
                    new StartStripeSignup.Command(ctx.pathParam("token"), baseUrl + page)).url();
            ctx.redirect(url, HttpStatus.SEE_OTHER);
        } catch (RuntimeException e) {
            // La page dit où en est l'inscription, ou répond 404 si le lien ne vaut plus.
            LOGGER.log(Level.WARNING, "L'inscription chez Stripe n'a pas pu s'ouvrir.", e);
            ctx.redirect(page, HttpStatus.SEE_OTHER);
        }
    }

}
