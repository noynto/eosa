package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.RemovePageVideo;

public record DeletePageVideoHandler(RemovePageVideo removePageVideo) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            AdminPageVideo page = AdminPageVideo.of(ctx);
            removePageVideo.handle(new RemovePageVideo.Command(page.placement));
            ctx.header("HX-Redirect", page.path());
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
