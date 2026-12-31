package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.UpdateStripeAccountOfCollaborator;
import me.noynto.eosa.shared.CollaboratorId;

public record UpdateStripeAccountOfCollaboratorHandler(
        UpdateStripeAccountOfCollaborator updateStripeAccountOfCollaborator
) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            updateStripeAccountOfCollaborator.handle(new UpdateStripeAccountOfCollaborator.Command(
                    new CollaboratorId(ctx.pathParam("id")), ctx.formParam("stripeAccountId")));
            ctx.header("HX-Redirect", "/collaborators/" + ctx.pathParam("id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
