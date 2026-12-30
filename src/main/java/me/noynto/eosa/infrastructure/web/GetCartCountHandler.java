package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadCart;
import me.noynto.eosa.shared.CartId;

import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * La pastille du panier dans l'en-tête. Elle ne crée jamais de panier : sans cookie, ou avec un panier disparu,
 * elle est vide.
 */
public record GetCartCountHandler(ReadCart readCart) implements Handler {

    private static final Logger LOGGER = Logger.getLogger(GetCartCountHandler.class.getName());

    @Override
    public void handle(Context ctx) {
        ctx.header("Cache-Control", "no-store");
        ctx.render("partials/cart-count.mustache", model(count(ctx.cookie("cart"))));
    }

    private int count(String cartId) {
        if (cartId == null || cartId.isBlank()) {
            return 0;
        }
        try {
            return readCart.handle(new ReadCart.Command(new CartId(cartId))).cart().getItems().stream().mapToInt(item -> item.quantity()).sum();
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Le panier n'a pas pu être lu : la pastille reste vide.", e);
            return 0;
        }
    }

    static Map<String, Object> model(int count) {
        return Map.of(
                "hasItems", count > 0,
                "count", count,
                "countLabel", count + " article" + (count > 1 ? "s" : "")
        );
    }

}
