package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.CancelEvent;
import me.noynto.eosa.shared.EventId;

public record CancelEventHandler(CancelEvent cancelEvent) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var event = cancelEvent.handle(
                    new CancelEvent.Command(new EventId(ctx.pathParam("id")))
            ).event();
            ctx.header("HX-Redirect", "/events/" + event.getId().value());
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
