package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.UpdateDefaultsOfCollaborator;
import me.noynto.eosa.shared.CollaboratorId;

public record UpdateDefaultsOfCollaboratorHandler(UpdateDefaultsOfCollaborator updateDefaultsOfCollaborator) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            updateDefaultsOfCollaborator.handle(new UpdateDefaultsOfCollaborator.Command(
                    new CollaboratorId(ctx.pathParam("id")),
                    parseInteger(ctx.formParam("defaultCapacity")),
                    parseInteger(ctx.formParam("defaultDurationMinutes")),
                    EventFormat.parseCents(ctx.formParam("defaultBookingAmount"))
            ));
            ctx.header("HX-Redirect", "/collaborators/" + ctx.pathParam("id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

    private static Integer parseInteger(String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

}
