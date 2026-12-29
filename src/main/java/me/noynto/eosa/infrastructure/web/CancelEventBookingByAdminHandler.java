package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.CancelEventBookingByAdmin;
import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;

public record CancelEventBookingByAdminHandler(CancelEventBookingByAdmin cancelEventBookingByAdmin) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            cancelEventBookingByAdmin.handle(new CancelEventBookingByAdmin.Command(
                    new EventId(ctx.pathParam("id")),
                    new EventBookingId(ctx.pathParam("bookingId"))
            ));
            ctx.header("HX-Refresh", "true");
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
