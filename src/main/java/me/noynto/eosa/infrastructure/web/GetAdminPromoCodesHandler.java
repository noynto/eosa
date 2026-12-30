package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadPromoCodes;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** La liste des codes : ceux en cours, ou (avec {@code ?when=past}) ceux qui sont expirés ou désactivés. */
public record GetAdminPromoCodesHandler(ReadPromoCodes readPromoCodes, Clock clock) implements Handler {

    @Override
    public void handle(Context ctx) {
        var now = clock.instant();
        boolean past = "past".equals(ctx.queryParam("when"));
        var rows = readPromoCodes.handle().entries().stream().map(entry -> {
            var promoCode = entry.promoCode();
            var status = PromoCodeFormat.status(promoCode, now);
            if (past != ("Expiré".equals(status) || "Désactivé".equals(status))) {
                return null;
            }
            Map<String, Object> row = new HashMap<>();
            row.put("id", promoCode.getId().value());
            row.put("code", promoCode.getCode());
            row.put("discount", "−" + PromoCodeFormat.discount(promoCode)
                    + " · " + PromoCodeFormat.lowerFirst(PromoCodeFormat.validity(promoCode)));
            row.put("uses", usesLabel(entry.uses(), promoCode.getMaxUses()));
            if ("Expiré".equals(status)) {
                row.put("chip", Map.of("label", status, "style", ""));
            } else if ("Désactivé".equals(status)) {
                row.put("chip", Map.of("label", status, "style", "CANCELLED"));
            } else if ("Pas encore valide".equals(status)) {
                row.put("chip", Map.of("label", "Bientôt", "style", "CRAFTED"));
            }
            return row;
        }).filter(Objects::nonNull).toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Codes de promotion");
        model.put("past", past);
        model.put("promoCodes", rows);
        model.put("hasPromoCodes", !rows.isEmpty());
        ctx.render("admin/promo-codes.mustache", model);
    }

    private static String usesLabel(int uses, Integer maxUses) {
        if (uses == 0) {
            return "Jamais utilisé";
        }
        return uses + (uses > 1 ? " usages" : " usage") + (maxUses != null ? " sur " + maxUses : "");
    }

}
