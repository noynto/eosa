package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;

public record GetGiftCardPurchaseHandler(GiftCardPurchasePage page) implements Handler {

    @Override
    public void handle(Context ctx) {
        // 50 € coché à l'arrivée : l'aperçu de la carte montre un montant.
        page.render(ctx, null, "50", null, null, null);
    }

}
