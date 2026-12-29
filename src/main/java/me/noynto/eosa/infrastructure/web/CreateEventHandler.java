package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.CreateEvent;
import me.noynto.eosa.shared.CollaboratorId;

public record CreateEventHandler(CreateEvent createEvent) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var event = createEvent.handle(new CreateEvent.Command(
                    new CollaboratorId(ctx.formParam("collaboratorId")),
                    EventFormat.parseInputs(ctx.formParam("date"), ctx.formParam("time")),
                    EventFormat.parseInteger(ctx.formParam("durationMinutes")),
                    EventFormat.parseInteger(ctx.formParam("capacity")),
                    ctx.formParam("externalBookingUrl"),
                    EventFormat.parseCents(ctx.formParam("bookingAmount")),
                    ctx.formParam("activityName"),
                    ctx.formParam("activityDescription"),
                    EventFormat.parseCents(ctx.formParam("activityAmount")),
                    EventFormat.parseInteger(ctx.formParam("cancellationHours"))
            )).event();
            ctx.header("HX-Redirect", "/events/" + event.getId().value());
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
