package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.MarkAllEventBookingsAttended;
import me.noynto.eosa.shared.EventId;

public record MarkAllEventBookingsAttendedHandler(MarkAllEventBookingsAttended markAllEventBookingsAttended) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            markAllEventBookingsAttended.handle(new MarkAllEventBookingsAttended.Command(new EventId(ctx.pathParam("id"))));
            ctx.header("HX-Refresh", "true");
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
