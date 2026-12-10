package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.RemoveVideoFromJewel;
import me.noynto.eosa.shared.JewelId;

public record DeleteVideoOfJewelHandler(RemoveVideoFromJewel removeVideoFromJewel) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            removeVideoFromJewel.handle(new RemoveVideoFromJewel.Command(new JewelId(ctx.pathParam("id"))));
            ctx.header("HX-Redirect", "/jewels/" + ctx.pathParam("id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
