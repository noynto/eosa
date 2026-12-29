package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;

/**
 * Les adresses {@code /workshops…} d'avant le renommage, encore présentes dans les e-mails envoyés et les moteurs de
 * recherche, mènent à leur nouvelle adresse. La redirection est permanente et garde la méthode (un formulaire déjà
 * ouvert reste un envoi).
 */
public record RedirectFormerWorkshopUrlHandler() implements Handler {

    @Override
    public void handle(Context ctx) {
        String rest = ctx.path().substring("/workshops".length());
        if (rest.startsWith("/sessions/")) {
            rest = rest.substring("/sessions".length());
        }
        String query = ctx.queryString() != null ? "?" + ctx.queryString() : "";
        ctx.redirect("/events" + rest + query, HttpStatus.PERMANENT_REDIRECT);
    }

}
