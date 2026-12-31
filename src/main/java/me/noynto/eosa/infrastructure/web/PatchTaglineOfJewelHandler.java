package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.UpdateTaglineOfJewel;
import me.noynto.eosa.shared.JewelId;

public record PatchTaglineOfJewelHandler(UpdateTaglineOfJewel updateTaglineOfJewel) implements Handler {

    @Override
    public void handle(Context ctx) throws Exception {
        try {
            updateTaglineOfJewel.handle(new UpdateTaglineOfJewel.Command(
                    new JewelId(ctx.pathParam("jewel-id")),
                    ctx.formParam("tagline")
            ));
            ctx.header("HX-Redirect", "/jewels/" + ctx.pathParam("jewel-id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}