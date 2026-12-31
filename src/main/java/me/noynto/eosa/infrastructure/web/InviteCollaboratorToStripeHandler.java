package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.InviteCollaboratorToStripe;
import me.noynto.eosa.shared.CollaboratorId;

public record InviteCollaboratorToStripeHandler(InviteCollaboratorToStripe inviteCollaboratorToStripe) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var collaborator = inviteCollaboratorToStripe.handle(
                    new InviteCollaboratorToStripe.Command(new CollaboratorId(ctx.pathParam("id")),
                            "true".equals(ctx.queryParam("renew")))
            ).collaborator();
            ctx.header("HX-Redirect", "/collaborators/" + collaborator.getId().value() + "/edit/account");
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
