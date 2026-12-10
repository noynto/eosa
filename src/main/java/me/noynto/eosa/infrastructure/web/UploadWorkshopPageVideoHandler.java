package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.UploadPageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;

public record UploadWorkshopPageVideoHandler(UploadPageVideo uploadPageVideo) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            uploadPageVideo.handle(new UploadPageVideo.Command(
                    PageVideoPlacement.WORKSHOPS,
                    VideoUpload.from(ctx.uploadedFile("video"))
            ));
            ctx.header("HX-Redirect", "/workshop-page-video");
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
