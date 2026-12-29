package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadWorkshopWaitlistEntry;
import me.noynto.eosa.service.WorkshopMails;

import java.util.Map;

/**
 * Page du lien « Quitter la liste d'attente ». Un simple affichage ne désinscrit pas (les messageries
 * ouvrent parfois les liens d'elles-mêmes) : la désinscription se fait avec le bouton, en POST.
 */
public record GetWorkshopWaitlistLeaveHandler(
        ReadWorkshopWaitlistEntry readWorkshopWaitlistEntry,
        String baseUrl
) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadWorkshopWaitlistEntry.Result overview;
        try {
            overview = readWorkshopWaitlistEntry.handle(new ReadWorkshopWaitlistEntry.Command(ctx.pathParam("token")));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        Map<String, Object> model = WorkshopMails.eventModel(overview.session(), overview.venue());
        model.put("title", "Eosa — Liste d'attente");
        model.put("description", "Votre inscription en liste d'attente pour un évènement EOSA.");
        model.put("ogImageUrl", baseUrl + "/workshops.webp");
        model.put("canonicalUrl", baseUrl + "/workshops");
        model.put("noindex", true);
        model.put("token", overview.entry().getToken());
        model.put("firstName", overview.entry().getFirstName());
        model.put("waiting", overview.entry().isWaiting());
        model.put("sessionId", overview.session().getId().value());
        ctx.render("workshop-waitlist-leave.mustache", model);
    }

}
