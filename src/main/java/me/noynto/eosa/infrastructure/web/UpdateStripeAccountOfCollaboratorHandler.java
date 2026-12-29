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
            // L'état du compte, sous le formulaire, se relit.
            ctx.header("HX-Trigger", "stripe-account-changed");
            ctx.html("<span class=\"text-success text-xs\">Sauvegardé</span>");
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
