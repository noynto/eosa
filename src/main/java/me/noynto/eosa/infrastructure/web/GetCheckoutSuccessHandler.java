package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ConfirmCheckoutSession;
import me.noynto.eosa.checkout.CheckoutStatus;
import me.noynto.eosa.shared.CheckoutSessionId;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public record GetCheckoutSuccessHandler(
        ConfirmCheckoutSession confirmCheckoutSession,
        String baseUrl
) implements Handler {

    private static final Logger LOGGER = Logger.getLogger(GetCheckoutSuccessHandler.class.getName());

    @Override
    public void handle(Context ctx) throws Exception {
        String stripeSessionId = ctx.queryParam("session_id");
        CheckoutSessionId checkoutSessionId = new CheckoutSessionId();
        checkoutSessionId.setStripe(stripeSessionId);
        ConfirmCheckoutSession.Result confirmed;
        try {
            confirmed = confirmCheckoutSession.handle(new ConfirmCheckoutSession.Command(checkoutSessionId));
        } catch (Exception e) {
            // Paiement non confirmé, ou enregistrement impossible : la page le dit, et le panier reste en place.
            LOGGER.log(Level.WARNING, "La commande n'a pas pu être confirmée.", e);
            Map<String, Object> model = model(ctx, "Eosa — Commande non confirmée");
            model.put("isCompleted", false);
            // Recharger suffit souvent : la confirmation est idempotente.
            model.put("retryUrl", "/checkout/success?session_id=" + URLEncoder.encode(String.valueOf(stripeSessionId), StandardCharsets.UTF_8));
            ctx.render("checkout/success.mustache", model);
            return;
        }
        var session = confirmed.checkout();
        ctx.cookie("cart", "");

        boolean isCompleted = session.getStatus() == CheckoutStatus.COMPLETED;
        boolean hasItems = session.getItems() != null && !session.getItems().isEmpty();
        List<Map<String, Object>> items = hasItems ? session.getItems().stream().map(item -> {
            Map<String, Object> line = new HashMap<>();
            line.put("name", item.getName());
            line.put("quantity", item.getQuantity());
            line.put("lineTotal", PriceFormat.price(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()))));
            return line;
        }).toList() : List.of();

        Map<String, Object> model = model(ctx, "Eosa — Commande confirmée");
        model.put("orderNumber", confirmed.order().getNumber());
        model.put("isCompleted", isCompleted);
        model.put("hasItems", hasItems);
        model.put("items", items);
        ctx.render("checkout/success.mustache", model);
    }

    private Map<String, Object> model(Context ctx, String title) {
        Map<String, Object> model = new HashMap<>();
        model.put("title", title);
        model.put("description", "Confirmation de votre commande Eosa.");
        model.put("ogImageUrl", baseUrl + "/hero.webp");
        model.put("canonicalUrl", baseUrl + ctx.path());
        model.put("noindex", true);
        return model;
    }

}
