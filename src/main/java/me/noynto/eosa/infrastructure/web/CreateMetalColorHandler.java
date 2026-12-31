package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.CreateMetalColor;

public record CreateMetalColorHandler(CreateMetalColor createMetalColor) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var metalColor = createMetalColor.handle(new CreateMetalColor.Command(ctx.formParam("name"))).metalColor();
            ctx.header("HX-Redirect", "/metal-colors/" + metalColor.getId().value());
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
