package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.UploadedFile;
import me.noynto.eosa.application.UploadVideoOfJewel;
import me.noynto.eosa.shared.JewelId;

public record UploadVideoOfJewelHandler(UploadVideoOfJewel uploadVideoOfJewel) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            uploadVideoOfJewel.handle(new UploadVideoOfJewel.Command(
                    new JewelId(ctx.pathParam("id")),
                    VideoUpload.from(ctx.uploadedFile("video"))
            ));
            ctx.header("HX-Redirect", "/jewels/" + ctx.pathParam("id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
