package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.PayEventCollaborator;
import me.noynto.eosa.shared.EventId;

public record PayEventCollaboratorHandler(PayEventCollaborator payEventCollaborator) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var event = payEventCollaborator.handle(
                    new PayEventCollaborator.Command(new EventId(ctx.pathParam("id")))
            ).event();
            ctx.header("HX-Redirect", "/events/" + event.getId().value());
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
