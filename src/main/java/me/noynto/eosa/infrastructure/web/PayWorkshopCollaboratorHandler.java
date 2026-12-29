package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.PayWorkshopCollaborator;
import me.noynto.eosa.shared.WorkshopSessionId;

public record PayWorkshopCollaboratorHandler(PayWorkshopCollaborator payWorkshopCollaborator) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var session = payWorkshopCollaborator.handle(
                    new PayWorkshopCollaborator.Command(new WorkshopSessionId(ctx.pathParam("id")))
            ).session();
            ctx.header("HX-Redirect", "/workshops/" + session.getId().value());
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
