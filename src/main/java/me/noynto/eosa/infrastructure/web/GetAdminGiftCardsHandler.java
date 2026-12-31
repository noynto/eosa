package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadGiftCards;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** La liste des cartes : celles qui servent encore, ou (avec {@code ?when=past}) soldées, expirées et annulées. */
public record GetAdminGiftCardsHandler(ReadGiftCards readGiftCards, Clock clock) implements Handler {

    @Override
    public void handle(Context ctx) {
        var now = clock.instant();
        boolean past = "past".equals(ctx.queryParam("when"));
        var rows = readGiftCards.handle().giftCards().stream().map(giftCard -> {
            var status = GiftCardFormat.status(giftCard, now);
            boolean pending = "En attente du paiement".equals(status);
            boolean active = "Active".equals(status);
            if (past == (active || pending)) {
                return null;
            }
            var code = GiftCardFormat.lastCharacters(giftCard);
            var initial = OrderFormat.amount(giftCard.getInitialAmount());
            var balance = OrderFormat.amount(giftCard.balance());
            Map<String, Object> row = new HashMap<>();
            row.put("id", giftCard.getId().value());
            row.put("codeEnd", code);
            // Avant le paiement, le journal est vide : seul le montant demandé a un sens.
            var amount = pending ? initial : balance.equals(initial) ? balance : balance + " sur " + initial;
            row.put("heading", amount + " · ••••" + code);
            row.put("buyerEmail", giftCard.getBuyerEmail());
            if (active) {
                row.put("validUntil", GiftCardFormat.validUntil(giftCard));
            }
            if (pending) {
                row.put("chip", Map.of("label", "En attente", "style", ""));
            } else if (!active) {
                row.put("chip", Map.of("label", status, "style", "Annulée".equals(status) ? "CANCELLED" : ""));
            }
            return row;
        }).filter(Objects::nonNull).toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Cartes cadeau");
        model.put("past", past);
        model.put("giftCards", rows);
        model.put("hasGiftCards", !rows.isEmpty());
        ctx.render("admin/gift-cards.mustache", model);
    }

}
