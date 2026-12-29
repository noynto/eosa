package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.CreateCollaborator;

public record CreateCollaboratorHandler(CreateCollaborator createCollaborator) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var collaborator = createCollaborator.handle(new CreateCollaborator.Command(
                    ctx.formParam("name"),
                    ctx.formParam("address"),
                    ctx.formParam("postalCode"),
                    ctx.formParam("city")
            )).collaborator();
            ctx.header("HX-Redirect", "/collaborators/" + collaborator.getId().value());
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
