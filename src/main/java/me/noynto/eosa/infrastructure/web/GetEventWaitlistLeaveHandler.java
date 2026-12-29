package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadEventWaitlistEntry;
import me.noynto.eosa.service.EventMails;

import java.util.Map;

/**
 * Page du lien « Quitter la liste d'attente ». Un simple affichage ne désinscrit pas (les messageries
 * ouvrent parfois les liens d'elles-mêmes) : la désinscription se fait avec le bouton, en POST.
 */
public record GetEventWaitlistLeaveHandler(
        ReadEventWaitlistEntry readEventWaitlistEntry,
        String baseUrl
) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadEventWaitlistEntry.Result overview;
        try {
            overview = readEventWaitlistEntry.handle(new ReadEventWaitlistEntry.Command(ctx.pathParam("token")));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        Map<String, Object> model = EventMails.eventModel(overview.event(), overview.collaborator());
        model.put("title", "Eosa — Liste d'attente");
        model.put("description", "Votre inscription en liste d'attente pour un évènement EOSA.");
        model.put("ogImageUrl", baseUrl + "/workshops.webp");
        model.put("canonicalUrl", baseUrl + "/events");
        model.put("noindex", true);
        model.put("token", overview.entry().getToken());
        model.put("firstName", overview.entry().getFirstName());
        model.put("waiting", overview.entry().isWaiting());
        model.put("eventId", overview.event().getId().value());
        ctx.render("event-waitlist-leave.mustache", model);
    }

}
