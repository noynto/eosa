package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.CreateCharm;

import java.math.BigDecimal;

public record CreateCharmHandler(CreateCharm createCharm) implements Handler {

    @Override
    public void handle(Context ctx) {
        BigDecimal price;
        try {
            price = new BigDecimal(ctx.formParam("price").strip().replace(',', '.'));
        } catch (NumberFormatException | NullPointerException e) {
            InlineError.render(ctx, "Le prix de la breloque est invalide.");
            return;
        }
        try {
            var charm = createCharm.handle(new CreateCharm.Command(ctx.formParam("name"), price)).charm();
            ctx.header("HX-Redirect", "/charms/" + charm.getId().value());
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
