package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ArchiveCollaborator;
import me.noynto.eosa.shared.CollaboratorId;

public record ArchiveCollaboratorHandler(ArchiveCollaborator archiveCollaborator) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            archiveCollaborator.handle(new ArchiveCollaborator.Command(new CollaboratorId(ctx.pathParam("id"))));
            ctx.header("HX-Redirect", "/collaborators");
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
