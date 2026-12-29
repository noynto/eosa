package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import me.noynto.eosa.application.LeaveEventWaitlist;

/**
 * Bouton « Quitter la liste d'attente » : désinscrit, puis réaffiche la page du lien.
 */
public record PostEventWaitlistLeaveHandler(
        LeaveEventWaitlist leaveEventWaitlist
) implements Handler {

    @Override
    public void handle(Context ctx) {
        String token = ctx.pathParam("token");
        try {
            leaveEventWaitlist.handle(new LeaveEventWaitlist.Command(token));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        ctx.redirect("/events/waitlist/" + token + "/leave", HttpStatus.SEE_OTHER);
    }

}
