package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.MarkEventBookingNoShow;
import me.noynto.eosa.shared.EventBookingId;
import me.noynto.eosa.shared.EventId;

public record MarkEventBookingNoShowHandler(MarkEventBookingNoShow markEventBookingNoShow) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            markEventBookingNoShow.handle(new MarkEventBookingNoShow.Command(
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
