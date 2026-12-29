package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.UpdateEvent;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.shared.CollaboratorId;

public record UpdateEventHandler(UpdateEvent updateEvent) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            Integer cancellationHours = EventFormat.parseInteger(ctx.formParam("cancellationHours"));
            var result = updateEvent.handle(new UpdateEvent.Command(
                    new EventId(ctx.pathParam("id")),
                    new CollaboratorId(ctx.formParam("collaboratorId")),
                    EventFormat.parseInputs(ctx.formParam("date"), ctx.formParam("time")),
                    EventFormat.parseInteger(ctx.formParam("durationMinutes")),
                    EventFormat.parseInteger(ctx.formParam("capacity")),
                    ctx.formParam("externalBookingUrl"),
                    EventFormat.parseCents(ctx.formParam("bookingAmount")),
                    ctx.formParam("activityName"),
                    ctx.formParam("activityDescription"),
                    EventFormat.parseCents(ctx.formParam("activityAmount")),
                    cancellationHours != null ? cancellationHours : -1
            ));
            // Des e-mails ne sont pas partis : on ne recharge pas la page, pour que l'administratrice lise le message.
            if (result.failed() > 0) {
                InlineError.render(ctx, "Évènement modifié, mais " + result.failed() + " e-mail(s) de changement d'horaire"
                        + " n'est/ne sont pas parti(s) : prévenez les inscrites vous-même (liste ci-dessous) et rechargez la page.");
                return;
            }
            // La date, l'heure de fin et l'ouverture des réservations affichées dépendent des valeurs saisies.
            ctx.header("HX-Refresh", "true");
            ctx.html("<span class=\"text-success text-xs\">Sauvegardé</span>");
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
