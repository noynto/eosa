package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadGiftCard;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardState;
import me.noynto.eosa.shared.GiftCardId;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** La page d'une carte ou l'une de ses sous-pages, selon {@code template}. */
public record GetAdminGiftCardHandler(ReadGiftCard readGiftCard, Clock clock, String template) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var result = readGiftCard.handle(new ReadGiftCard.Command(new GiftCardId(ctx.pathParam("id"))));
            var giftCard = result.giftCard();
            var now = clock.instant();
            var orders = result.orders().stream().map(order -> {
                Map<String, Object> row = new HashMap<>();
                row.put("id", order.getId().value());
                row.put("number", order.getNumber());
                row.put("paidAt", OrderFormat.dateTime(order.getPaidAt()));
                row.put("amount", OrderFormat.amount(order.getGiftCardAmount()));
                row.put("state", OrderFormat.state(order.getState()));
                row.put("stateStyle", order.getState().name());
                return row;
            }).toList();
            var movements = giftCard.getMovements().stream().map(movement -> {
                Map<String, Object> row = new HashMap<>();
                row.put("kind", GiftCardFormat.movementKind(movement.getKind()));
                row.put("sign", GiftCardFormat.movementSign(movement.getKind()));
                row.put("amount", OrderFormat.amount(movement.getAmount()));
                row.put("noEffect", movement.getKind() == GiftCardMovementKind.USED);
                row.put("date", OrderFormat.dateTime(movement.getCreatedAt()));
                row.put("hasReason", movement.getReason() != null);
                row.put("reason", movement.getReason());
                return row;
            }).toList();

            var status = GiftCardFormat.status(giftCard, now);
            boolean usable = giftCard.getState() == GiftCardState.ACTIVE && !giftCard.isExpired(now);
            boolean spendable = usable && giftCard.balance().signum() > 0;
            // Les pages d'action n'ont pas de sens quand l'action est refusée : retour à la carte.
            if ((template.endsWith("-use.mustache") && !spendable) || (template.endsWith("-restore.mustache") && !usable)) {
                ctx.redirect("/gift-cards/" + giftCard.getId().value());
                return;
            }
            var initial = OrderFormat.amount(giftCard.getInitialAmount());
            var balance = OrderFormat.amount(giftCard.balance());
            var validUntil = GiftCardFormat.validUntil(giftCard);
            var since = balance.equals(initial) ? "" : "sur " + initial + " · ";
            var summary = switch (status) {
                case "Active" -> since + "valable jusqu'au " + validUntil;
                case "Soldée" -> "sur " + initial + " · plus rien à dépenser";
                case "Expirée" -> since + "expirée depuis le " + validUntil;
                case "Annulée" -> "sur " + initial + " · carte annulée";
                default -> "Le paiement n'est pas encore confirmé.";
            };
            var who = Stream.of(giftCard.getBuyerFirstName(), giftCard.getBuyerEmail())
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(" · "));

            Map<String, Object> model = new HashMap<>();
            model.put("title", "Carte " + GiftCardFormat.maskedCode(giftCard));
            model.put("giftCardId", giftCard.getId().value());
            model.put("shortName", "Carte ••••" + GiftCardFormat.lastCharacters(giftCard));
            model.put("code", giftCard.getCode());
            model.put("back", "Active".equals(status) ? "/gift-cards" : "/gift-cards?when=past");
            if (!"Active".equals(status)) {
                model.put("chip", Map.of("label", status, "style", "Annulée".equals(status) ? "CANCELLED" : ""));
            }
            model.put("balance", balance);
            model.put("summary", summary);
            model.put("createdAt", OrderFormat.dateTime(giftCard.getCreatedAt()));
            model.put("buyerEmail", giftCard.getBuyerEmail());
            model.put("buyerFirstName", giftCard.getBuyerFirstName());
            model.put("who", who.isEmpty() ? "Non renseigné" : who);
            model.put("movements", movements);
            model.put("movementsLabel", movements.size() + (movements.size() > 1 ? " mouvements" : " mouvement"));
            model.put("orders", orders);
            model.put("hasOrders", !orders.isEmpty());
            model.put("ordersLabel", orders.isEmpty() ? "Aucune" : orders.size() + (orders.size() > 1 ? " commandes" : " commande"));
            model.put("usable", usable);
            model.put("spendable", spendable);
            ctx.render(template, model);
        } catch (RuntimeException e) {
            ctx.status(404);
        }
    }

}
