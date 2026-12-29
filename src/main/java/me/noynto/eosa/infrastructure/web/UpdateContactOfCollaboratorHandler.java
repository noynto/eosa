package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.UpdateContactOfCollaborator;
import me.noynto.eosa.shared.CollaboratorId;

public record UpdateContactOfCollaboratorHandler(UpdateContactOfCollaborator updateContactOfCollaborator) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            updateContactOfCollaborator.handle(new UpdateContactOfCollaborator.Command(
                    new CollaboratorId(ctx.pathParam("id")),
                    ctx.formParam("contactName"), ctx.formParam("contactEmail"), ctx.formParam("contactPhone")));
            ctx.header("HX-Trigger", "stripe-account-changed");
            ctx.html("<span class=\"text-success text-xs\">Sauvegardé</span>");
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
