package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.RemindEventWaitlist;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventWaitlistEntry;

import java.util.Map;

/**
 * Relance de la liste d'attente d'une session : renvoie le message affiché à côté du bouton.
 */
public record RemindEventWaitlistHandler(RemindEventWaitlist remindEventWaitlist) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var result = remindEventWaitlist.handle(new RemindEventWaitlist.Command(new EventId(ctx.pathParam("id"))));
            ctx.render("admin/partials/event-waitlist-reminded.mustache", Map.of(
                    "message", message(result)
            ));
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

    private static String message(RemindEventWaitlist.Result result) {
        String notified = result.notified() == 0 ? "Personne n'a été prévenue"
                : result.notified() == 1 ? "1 personne prévenue" : result.notified() + " personnes prévenues";
        if (result.skipped() == 0) {
            return notified + ".";
        }
        long hours = EventWaitlistEntry.MIN_DELAY_BETWEEN_EMAILS.toHours();
        String skipped = result.skipped() == 1 ? "1 déjà prévenue" : result.skipped() + " déjà prévenues";
        return notified + ", " + skipped + " il y a moins de " + hours + " h.";
    }

}
