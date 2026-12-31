package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.noynto.eosa.application.ReadJewels;
import me.noynto.eosa.jewel.Jewel;
import me.noynto.eosa.jewel.JewelCategory;
import me.noynto.eosa.jewel.JewelState;

/** Liste des bijoux d'un état : « en vente » (par défaut), brouillons ou archivés. */
public record GetAdminJewelsHandler(ReadJewels readJewels) implements Handler {

    @Override
    public void handle(Context ctx) {
        String value = ctx.queryParam("state");
        JewelState state = "drafts".equals(value) ? JewelState.DRAFTED
                : "archived".equals(value) ? JewelState.ARCHIVED : JewelState.PUBLISHED;
        var jewels = readJewels.handle(new ReadJewels.Command(state)).jewels();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Bijoux");
        model.put("jewels", jewels.stream().map(jewel -> row(jewel, state)).toList());
        model.put("hasJewels", !jewels.isEmpty());
        model.put("published", state == JewelState.PUBLISHED);
        model.put("drafted", state == JewelState.DRAFTED);
        model.put("archived", state == JewelState.ARCHIVED);
        model.put("emptyMessage", switch (state) {
            case PUBLISHED -> "Aucun bijou en vente.";
            case DRAFTED -> "Aucun brouillon.";
            case ARCHIVED -> "Aucun bijou archivé.";
        });
        ctx.render("admin/jewels.mustache", model);
    }

    private static Map<String, Object> row(Jewel jewel, JewelState state) {
        List<String> details = new ArrayList<>();
        if (jewel.getCategory() != null) {
            details.add(jewel.getCategory() == JewelCategory.NECKLACE ? "Collier" : "Bracelet");
        }
        if (jewel.getPrice() != null) {
            details.add(PriceFormat.price(jewel.getPrice()) + " €");
        }
        var missing = jewel.missingForPublication();

        Map<String, Object> row = new HashMap<>();
        row.put("id", jewel.getId().value());
        row.put("name", jewel.getName() == null || jewel.getName().isBlank() ? "Sans nom" : jewel.getName());
        row.put("details", String.join(" · ", details));
        row.put("imageId", jewel.getImageIds().isEmpty() ? null : jewel.getImageIds().getFirst().value());
        row.put("hasStatus", state == JewelState.DRAFTED);
        row.put("incomplete", !missing.isEmpty());
        row.put("status", missing.isEmpty() ? "Prêt à publier"
                : "Il manque " + String.join(", ", missing.stream().map(GetAdminJewelsHandler::missingLabel).toList()));
        return row;
    }

    private static String missingLabel(Jewel.Requirement requirement) {
        return switch (requirement) {
            case NAME -> "le nom";
            case CATEGORY -> "la catégorie";
            case TAGLINE -> "l'accroche";
            case PRICE -> "le prix";
            case IMAGE -> "une photo";
        };
    }

}
