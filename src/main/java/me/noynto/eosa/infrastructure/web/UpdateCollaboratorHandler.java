package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.UpdateCollaborator;
import me.noynto.eosa.shared.CollaboratorId;

public record UpdateCollaboratorHandler(UpdateCollaborator updateCollaborator) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            updateCollaborator.handle(new UpdateCollaborator.Command(
                    new CollaboratorId(ctx.pathParam("id")),
                    ctx.formParam("name"),
                    ctx.formParam("description"),
                    ctx.formParam("address"),
                    ctx.formParam("postalCode"),
                    ctx.formParam("city"),
                    ctx.formParam("linkUrl")
            ));
            ctx.header("HX-Redirect", "/collaborators/" + ctx.pathParam("id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
