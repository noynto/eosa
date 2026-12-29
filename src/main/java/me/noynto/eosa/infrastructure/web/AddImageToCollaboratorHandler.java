package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.AddImageToCollaborator;
import me.noynto.eosa.image.Image;
import me.noynto.eosa.shared.CollaboratorId;

public record AddImageToCollaboratorHandler(AddImageToCollaborator addImageToCollaborator) implements Handler {

    @Override
    public void handle(Context ctx) {
        var uploadedFile = ctx.uploadedFile("image");
        try {
            if (uploadedFile == null) {
                throw new RuntimeException("Une photo est nécessaire.");
            }
            Image image = new Image();
            image.setName(uploadedFile.filename());
            image.setFormat(uploadedFile.contentType());
            image.setContent(uploadedFile.content());
            var collaborator = addImageToCollaborator.handle(new AddImageToCollaborator.Command(
                    new CollaboratorId(ctx.pathParam("id")),
                    image
            )).collaborator();
            ctx.header("HX-Redirect", "/collaborators/" + collaborator.getId().value());
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
