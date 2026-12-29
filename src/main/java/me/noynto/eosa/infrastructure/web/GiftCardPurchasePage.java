package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * La page d'achat d'une carte cadeau, rendue par la page elle-même ({@link GetGiftCardPurchaseHandler}) et par
 * le formulaire qui la refuse ({@link PostGiftCardHandler}) : ce qui a été saisi reste dans les champs.
 */
public record GiftCardPurchasePage(
        String baseUrl,
        GiftCardOffer offer
) {

    void render(Context ctx, String error, String preset, String amount, String firstName, String email) {
        var workshopAmounts = offer.workshopAmounts();
        List<Map<String, Object>> workshopPresets = workshopAmounts.stream().map(amountOfWorkshop -> {
            Map<String, Object> row = new HashMap<>();
            row.put("label", amountOfWorkshop.label());
            row.put("value", amountOfWorkshop.value());
            row.put("checked", String.valueOf(amountOfWorkshop.value()).equals(preset));
            return row;
        }).toList();
        // Un montant déjà proposé pour un atelier n'est pas répété.
        List<Map<String, Object>> presets = offer.presetAmounts().stream()
                .filter(value -> workshopAmounts.stream().noneMatch(workshop -> workshop.value() == value))
                .map(value -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("value", value);
                    row.put("checked", String.valueOf(value).equals(preset));
                    return row;
                }).toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Eosa — Carte cadeau");
        model.put("description", "Offrez une carte cadeau EOSA : un montant à dépenser dans la boutique ou aux évènements, reçu par e-mail.");
        model.put("ogImageUrl", baseUrl + "/hero.webp");
        model.put("canonicalUrl", baseUrl + "/gift-cards");
        model.put("presets", presets);
        model.put("hasWorkshopPresets", !workshopPresets.isEmpty());
        model.put("workshopPresets", workshopPresets);
        model.put("minimum", offer.minimumAmount().intValue());
        model.put("maximum", offer.maximumAmount().intValue());
        model.put("validityLabel", offer.validityLabel());
        model.put("hasError", error != null);
        model.put("error", error);
        model.put("amount", amount == null ? "" : amount);
        model.put("firstName", firstName == null ? "" : firstName);
        model.put("email", email == null ? "" : email);
        if (error != null) {
            ctx.status(422);
        }
        ctx.render("gift-card-purchase.mustache", model);
    }

}
