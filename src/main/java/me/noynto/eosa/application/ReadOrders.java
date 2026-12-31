package me.noynto.eosa.application;

import me.noynto.eosa.order.Order;
import me.noynto.eosa.order.OrderProvider;
import me.noynto.eosa.order.OrderState;
import me.noynto.eosa.service.BusinessTime;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Commandes pour l'administration, les plus récentes d'abord, filtrées par état et par une recherche sur le numéro,
 * le nom ou l'e-mail, chacune avec son éventuel retard.
 */
public record ReadOrders(
        OrderProvider orderProvider,
        Clock clock
) {

    public Result handle(Command command) {
        Instant now = clock.instant();
        String search = command.search == null ? "" : command.search.strip().toLowerCase(Locale.ROOT);
        List<Entry> entries = orderProvider.readIds(null, command.states, null, null)
                .map(id -> orderProvider.read(id).orElseThrow())
                .filter(order -> matches(order, search))
                .map(order -> new Entry(order, isOverdue(order, now), deadline(order)))
                .toList();
        return new Result(entries);
    }

    private static boolean matches(Order order, String search) {
        if (search.isEmpty()) {
            return true;
        }
        return contains(order.getNumber(), search)
                || contains(order.getCustomerName(), search)
                || contains(order.getCustomerEmail(), search);
    }

    private static boolean contains(String value, String search) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(search);
    }

    private static boolean isOverdue(Order order, Instant now) {
        return order.getState() == OrderState.PAID
                && BusinessTime.isOverdue(order.getPaidAt(), Order.CRAFTING_HOURS, now)
                // Une remise en main propre se convient avec la cliente : pas d'échéance d'expédition.
                || order.getState() == OrderState.CRAFTED && !order.isHandDelivery() && order.getCraftedAt() != null
                && BusinessTime.isOverdue(order.getCraftedAt(), Order.SHIPPING_HOURS, now);
    }

    /** Échéance de la prochaine action : fabriquer, ou expédier ; null s'il n'y en a pas. */
    private static Instant deadline(Order order) {
        if (order.getState() == OrderState.PAID) {
            return BusinessTime.deadline(order.getPaidAt(), Order.CRAFTING_HOURS);
        }
        if (order.getState() == OrderState.CRAFTED && !order.isHandDelivery() && order.getCraftedAt() != null) {
            return BusinessTime.deadline(order.getCraftedAt(), Order.SHIPPING_HOURS);
        }
        return null;
    }

    /**
     * @param states états recherchés, tous si null
     * @param search morceau du numéro, du nom ou de l'e-mail, ignoré s'il est vide ou null
     */
    public record Command(
            Set<OrderState> states,
            String search
    ) {
    }

    public record Result(
            List<Entry> orders
    ) {
    }

    public record Entry(
            Order order,
            boolean overdue,
            Instant deadline
    ) {
    }

}
