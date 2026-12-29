package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.SpendGiftCardAtEvent;
import me.noynto.eosa.shared.GiftCardId;

public record SpendGiftCardAtEventHandler(SpendGiftCardAtEvent spendGiftCardAtEvent) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            spendGiftCardAtEvent.handle(new SpendGiftCardAtEvent.Command(
                    new GiftCardId(ctx.pathParam("id")),
                    PromoCodeForm.decimal(ctx.formParam("amount"), "Le montant"),
                    ctx.formParam("reason")
            ));
            ctx.header("HX-Redirect", "/gift-cards/" + ctx.pathParam("id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
