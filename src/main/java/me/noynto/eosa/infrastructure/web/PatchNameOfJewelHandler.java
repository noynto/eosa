package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.UpdateNameOfJewel;
import me.noynto.eosa.shared.JewelId;


public record PatchNameOfJewelHandler(UpdateNameOfJewel updateNameOfJewel) implements Handler {

    @Override
    public void handle(Context ctx) throws Exception {
        try {
            updateNameOfJewel.handle(new UpdateNameOfJewel.Command(
                    new JewelId(ctx.pathParam("jewel-id")),
                    ctx.formParam("name")
            ));
            ctx.header("HX-Redirect", "/jewels/" + ctx.pathParam("jewel-id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
