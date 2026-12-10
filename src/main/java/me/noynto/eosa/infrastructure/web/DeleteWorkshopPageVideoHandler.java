package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.RemovePageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;

public record DeleteWorkshopPageVideoHandler(RemovePageVideo removePageVideo) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            removePageVideo.handle(new RemovePageVideo.Command(PageVideoPlacement.WORKSHOPS));
            ctx.header("HX-Redirect", "/workshop-page-video");
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
