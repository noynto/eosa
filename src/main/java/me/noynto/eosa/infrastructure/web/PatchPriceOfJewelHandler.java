package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.UpdatePriceOfJewel;
import me.noynto.eosa.shared.JewelId;

import java.math.BigDecimal;

public record PatchPriceOfJewelHandler(UpdatePriceOfJewel updatePriceOfJewel) implements Handler {

    @Override
    public void handle(Context ctx) throws Exception {
        BigDecimal price;
        try {
            price = new BigDecimal(ctx.formParam("price").strip().replace(',', '.'));
        } catch (NumberFormatException | NullPointerException e) {
            price = null;
        }
        try {
            updatePriceOfJewel.handle(new UpdatePriceOfJewel.Command(
                    new JewelId(ctx.pathParam("jewel-id")),
                    price
            ));
            ctx.header("HX-Redirect", "/jewels/" + ctx.pathParam("jewel-id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}