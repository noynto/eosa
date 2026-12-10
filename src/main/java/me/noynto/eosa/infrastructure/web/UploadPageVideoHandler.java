package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.UploadedFile;
import me.noynto.eosa.application.UploadPageVideo;
import me.noynto.eosa.image.Image;

public record UploadPageVideoHandler(UploadPageVideo uploadPageVideo) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            AdminPageVideo page = AdminPageVideo.of(ctx);
            uploadPageVideo.handle(new UploadPageVideo.Command(
                    page.placement,
                    VideoUpload.from(ctx.uploadedFile("video")),
                    toPoster(ctx.uploadedFile("poster"))
            ));
            ctx.header("HX-Redirect", page.path());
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
