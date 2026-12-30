package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadOrders;
import me.noynto.eosa.order.OrderState;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

/**
 * Pastille du menu : le nombre de commandes à traiter (à fabriquer ou à expédier), chargée par htmx à chaque page. Rien à afficher (204)
 * quand il n'y en a aucune.
 */
public record GetAdminOrdersBadgeHandler(
        ReadOrders readOrders
) implements Handler {

    @Override
    public void handle(Context ctx) {
        int toHandle = readOrders.handle(new ReadOrders.Command(EnumSet.of(OrderState.PAID, OrderState.CRAFTED), null)).orders().size();
        if (toHandle == 0) {
            ctx.status(204);
            return;
        }
        Map<String, Object> model = new HashMap<>();
        model.put("count", toHandle);
        ctx.render("admin/partials/orders-badge.mustache", model);
    }

}
