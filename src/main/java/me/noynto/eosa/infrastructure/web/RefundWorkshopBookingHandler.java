package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.RefundWorkshopBooking;
import me.noynto.eosa.shared.WorkshopBookingId;
import me.noynto.eosa.shared.WorkshopSessionId;

public record RefundWorkshopBookingHandler(RefundWorkshopBooking refundWorkshopBooking) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            refundWorkshopBooking.handle(new RefundWorkshopBooking.Command(
                    new WorkshopSessionId(ctx.pathParam("id")),
                    new WorkshopBookingId(ctx.pathParam("bookingId"))
            ));
            ctx.header("HX-Refresh", "true");
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
