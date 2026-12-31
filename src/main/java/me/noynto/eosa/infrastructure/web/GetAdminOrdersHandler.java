package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadOrders;
import me.noynto.eosa.order.Order;
import me.noynto.eosa.order.OrderState;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Liste des commandes pour l'administration. Filtre {@code state} : « active » (par défaut : à fabriquer puis à
 * expédier, les plus anciennes d'abord), « all » ou un état ; la recherche {@code q} sur le numéro, le nom ou
 * l'e-mail porte sur toutes les commandes.
 */
public record GetAdminOrdersHandler(
        ReadOrders readOrders
) implements Handler {

    private static final String ACTIVE = "active";
    private static final String ALL = "all";

    @Override
    public void handle(Context ctx) {
        String search = ctx.queryParam("q") == null ? "" : ctx.queryParam("q").strip();
        String filter = search.isEmpty() ? filterOf(ctx.queryParam("state")) : ALL;
        var entries = readOrders.handle(new ReadOrders.Command(statesOf(filter), search)).orders();

        boolean toHandle = ACTIVE.equals(filter)
                || OrderState.PAID.name().equals(filter) || OrderState.CRAFTED.name().equals(filter);
        boolean shipped = OrderState.SHIPPED.name().equals(filter);
        List<Map<String, Object>> groups = new ArrayList<>();
        if (toHandle) {
            addGroup(groups, "À fabriquer", ofState(entries, OrderState.PAID));
            var crafted = ofState(entries, OrderState.CRAFTED);
            boolean handDelivery = crafted.stream().anyMatch(entry -> entry.order().isHandDelivery());
            addGroup(groups, handDelivery ? "À expédier ou remettre" : "À expédier", crafted);
        } else if (!entries.isEmpty()) {
            // Sans regroupement : en route n'a qu'un état, et la liste complète porte une pastille par ligne.
            groups.add(Map.of("orders", entries.stream().map(entry -> row(entry, !shipped, !search.isEmpty())).toList()));
        }

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Eosa — Commandes");
        model.put("groups", groups);
        model.put("hasOrders", !entries.isEmpty());
        model.put("emptyMessage", !search.isEmpty() ? "Aucune commande ne correspond."
                : toHandle ? "Tout est fait : aucune commande à traiter."
                : shipped ? "Aucun colis en route." : "Aucune commande.");
        model.put("tabActive", toHandle);
        model.put("tabShipped", shipped);
        model.put("tabAll", !toHandle && !shipped);
        model.put("search", search);
        model.put("hasSearch", !search.isEmpty());
        ctx.render("admin/orders.mustache", model);
    }

    private static List<ReadOrders.Entry> ofState(List<ReadOrders.Entry> entries, OrderState state) {
        return entries.stream()
                .filter(entry -> entry.order().getState() == state)
                .sorted(Comparator.comparing((ReadOrders.Entry entry) -> entry.order().getPaidAt()))
                .toList();
    }

    private static void addGroup(List<Map<String, Object>> groups, String title, List<ReadOrders.Entry> entries) {
        if (entries.isEmpty()) {
            return;
        }
        groups.add(Map.of(
                "heading", title,
                "count", entries.size(),
                "orders", entries.stream().map(entry -> row(entry, false, false)).toList()
        ));
    }

    /** Une ligne : le bijou, la cliente et l'échéance ; l'état et le numéro seulement quand la liste les mêle. */
    private static Map<String, Object> row(ReadOrders.Entry entry, boolean chip, boolean showNumber) {
        Order order = entry.order();
        Map<String, Object> row = new HashMap<>();
        row.put("id", order.getId().value());
        row.put("number", order.getNumber());
        row.put("showNumber", showNumber);
        row.put("jewel", jewel(order));
        row.put("imageId", order.getItems().isEmpty() || order.getItems().getFirst().getImageId() == null
                ? null : order.getItems().getFirst().getImageId().value());
        row.put("customer", order.getCustomerName() != null ? order.getCustomerName() : order.getCustomerEmail());
        row.put("due", due(entry));
        row.put("overdue", entry.overdue());
        row.put("chip", chip);
        row.put("state", OrderFormat.state(order.getState()));
        row.put("stateCode", order.getState().name());
        return row;
    }

    private static String jewel(Order order) {
        if (order.getItems().isEmpty()) {
            return order.getNumber();
        }
        // La ligne copiée au paiement porte les options après un tiret : la liste ne garde que le bijou.
        String first = order.getItems().getFirst().getName().split(" — ")[0];
        int others = order.getItems().stream().mapToInt(item -> item.getQuantity()).sum() - 1;
        return others == 0 ? first : first + " et " + others + (others == 1 ? " autre" : " autres");
    }

    private static String due(ReadOrders.Entry entry) {
        Order order = entry.order();
        return switch (order.getState()) {
            case PAID -> entry.overdue()
                    ? "En retard · attendue le " + day(entry.deadline())
                    : "Avant le " + day(entry.deadline());
            case CRAFTED -> order.isHandDelivery() || entry.deadline() == null
                    ? "À remettre en main propre"
                    : (entry.overdue() ? "En retard · attendue le " : "Avant le ") + day(entry.deadline());
            case SHIPPED -> "Expédiée le " + day(order.getShippedAt());
            case DELIVERED -> "Livrée le " + day(order.getDeliveredAt());
            case CANCELLED -> "Annulée le " + day(order.getCancelledAt());
        };
    }

    private static String day(Instant instant) {
        return instant == null ? "" : DashboardFormat.shortDay(instant);
    }

    private static String filterOf(String value) {
        if (value == null || value.isBlank() || ACTIVE.equals(value)) {
            return ACTIVE;
        }
        if (ALL.equals(value)) {
            return ALL;
        }
        try {
            return OrderState.valueOf(value).name();
        } catch (IllegalArgumentException e) {
            return ACTIVE;
        }
    }

    private static Set<OrderState> statesOf(String filter) {
        return switch (filter) {
            case ACTIVE -> EnumSet.of(OrderState.PAID, OrderState.CRAFTED);
            case ALL -> null;
            default -> EnumSet.of(OrderState.valueOf(filter));
        };
    }

}
