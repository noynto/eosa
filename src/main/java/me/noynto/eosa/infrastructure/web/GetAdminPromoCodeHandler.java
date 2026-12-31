package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadPromoCode;
import me.noynto.eosa.promo.PromoCode;
import me.noynto.eosa.promo.PromoCodeType;
import me.noynto.eosa.shared.PromoCodeId;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** La page d'un code, ses usages ou la modification d'une partie de ses règles, selon {@code template}. */
public record GetAdminPromoCodeHandler(ReadPromoCode readPromoCode, Clock clock, String template) implements Handler {

    private static final Map<String, String> SECTIONS = Map.of(
            "discount", "Remise", "validity", "Validité", "limits", "Limites");

    @Override
    public void handle(Context ctx) {
        try {
            var result = readPromoCode.handle(new ReadPromoCode.Command(new PromoCodeId(ctx.pathParam("id"))));
            var promoCode = result.promoCode();
            Map<String, Object> model = new HashMap<>();
            var section = ctx.pathParamMap().get("section");
            if (section != null) {
                if (!SECTIONS.containsKey(section)) {
                    ctx.status(404);
                    return;
                }
                model.put("sectionTitle", SECTIONS.get(section));
                model.put("isDiscount", "discount".equals(section));
                model.put("isValidity", "validity".equals(section));
                model.put("isLimits", "limits".equals(section));
            }
            var orders = result.orders().stream().map(order -> {
                Map<String, Object> row = new HashMap<>();
                row.put("id", order.getId().value());
                row.put("number", order.getNumber());
                row.put("paidAt", OrderFormat.dateTime(order.getPaidAt()));
                row.put("discount", OrderFormat.amount(order.getDiscountAmount()));
                row.put("total", OrderFormat.amount(order.getTotalAmount()));
                row.put("state", OrderFormat.state(order.getState()));
                row.put("stateStyle", order.getState().name());
                return row;
            }).toList();
            var status = PromoCodeFormat.status(promoCode, clock.instant());
            var validity = PromoCodeFormat.validity(promoCode);
            var discount = PromoCodeFormat.discount(promoCode);
            var active = promoCode.isActive();
            var expired = "Expiré".equals(status);

            model.put("title", promoCode.getCode());
            model.put("promoCodeId", promoCode.getId().value());
            model.put("code", promoCode.getCode());
            model.put("back", expired || !active ? "/promo-codes?when=past" : "/promo-codes");
            if (!"Actif".equals(status)) {
                model.put("chip", Map.of("label", status, "style", active ? "" : "CANCELLED"));
            }
            model.put("active", active);
            model.put("discount", discount);
            model.put("validity", validity);
            model.put("summary", expired
                    ? "Ce code est terminé. Changez sa validité pour le rouvrir."
                    : "sur les bijoux, " + PromoCodeFormat.lowerFirst(validity));
            model.put("limits", limits(promoCode));
            model.put("orders", orders);
            model.put("hasOrders", !orders.isEmpty());
            model.put("canDelete", orders.isEmpty());
            model.put("canChange", active || orders.isEmpty());
            model.put("usesLabel", orders.size()
                    + (promoCode.getMaxUses() != null ? " sur " + promoCode.getMaxUses() : "")
                    + " · " + OrderFormat.amount(result.totalDiscount()) + " de remise");
            model.put("totalDiscount", OrderFormat.amount(result.totalDiscount()));

            model.put("type", promoCode.getType().name());
            model.put("isPercent", promoCode.getType() == PromoCodeType.PERCENT);
            model.put("isAmount", promoCode.getType() == PromoCodeType.AMOUNT);
            model.put("value", PromoCodeFormat.inputValue(promoCode));
            model.put("startsOn", PromoCodeFormat.startsOn(promoCode));
            model.put("endsOn", PromoCodeFormat.endsOn(promoCode));
            model.put("maxUses", promoCode.getMaxUses() == null ? "" : String.valueOf(promoCode.getMaxUses()));
            model.put("minimumAmount", promoCode.getMinimumAmount() == null ? "" : promoCode.getMinimumAmount().toPlainString());
            ctx.render(template, model);
        } catch (RuntimeException e) {
            ctx.status(404);
        }
    }

    private static String limits(PromoCode promoCode) {
        var parts = new ArrayList<String>();
        if (promoCode.getMinimumAmount() != null) {
            parts.add("Dès " + OrderFormat.amount(promoCode.getMinimumAmount()));
        }
        if (promoCode.getMaxUses() != null) {
            parts.add(promoCode.getMaxUses() + (promoCode.getMaxUses() > 1 ? " usages au plus" : " usage au plus"));
        }
        return parts.isEmpty() ? "Aucune" : String.join(" · ", parts);
    }

}
