package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.UploadedFile;
import me.noynto.eosa.application.UploadCollectionMedia;
import me.noynto.eosa.image.Image;
import me.noynto.eosa.shared.CollectionId;

public record UploadCollectionMediaHandler(UploadCollectionMedia uploadCollectionMedia) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            uploadCollectionMedia.handle(new UploadCollectionMedia.Command(
                    new CollectionId(ctx.pathParam("id")),
                    VideoUpload.from(ctx.uploadedFile("video")),
                    toPoster(ctx.uploadedFile("poster"))
            ));
            ctx.header("HX-Redirect", "/collections/" + ctx.pathParam("id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

    private static Image toPoster(UploadedFile file) {
        if (file == null || file.filename().isBlank()) {
            return null;
        }
        Image image = new Image();
        image.setName(file.filename());
        image.setFormat(file.contentType());
        image.setContent(file.content());
        return image;
    }

}
