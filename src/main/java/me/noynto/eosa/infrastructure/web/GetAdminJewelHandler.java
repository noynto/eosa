package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import me.noynto.eosa.application.ReadJewel;
import me.noynto.eosa.jewel.Jewel;
import me.noynto.eosa.jewel.JewelCategory;
import me.noynto.eosa.jewel.JewelState;
import me.noynto.eosa.service.BusinessTime;
import me.noynto.eosa.shared.JewelId;

/** La page d'un bijou : ce qu'il reste à faire, puis un récapitulatif dont chaque ligne ouvre la page d'un champ. */
public record GetAdminJewelHandler(ReadJewel readJewel) implements Handler {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRANCE);

    @Override
    public void handle(Context ctx) {
        Jewel jewel;
        try {
            jewel = readJewel.handle(new ReadJewel.Command(new JewelId(ctx.pathParam("id")))).jewel();
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        var missing = jewel.missingForPublication();
        boolean published = jewel.getState() == JewelState.PUBLISHED;
        boolean archived = jewel.getState() == JewelState.ARCHIVED;
        int photos = jewel.getImageIds().size();

        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("name", "Nom", jewel.getName(), missing.contains(Jewel.Requirement.NAME)));
        rows.add(row("category", "Catégorie", jewel.getCategory() == null ? null
                : jewel.getCategory() == JewelCategory.NECKLACE ? "Collier" : "Bracelet", missing.contains(Jewel.Requirement.CATEGORY)));
        rows.add(row("tagline", "Accroche", jewel.getTagline(), missing.contains(Jewel.Requirement.TAGLINE)));
        rows.add(row("price", "Prix", jewel.getPrice() == null ? null : PriceFormat.price(jewel.getPrice()) + " €",
                missing.contains(Jewel.Requirement.PRICE)));
        rows.add(row("photos", "Photos", photos == 0 ? null : photos + (photos > 1 ? " photos" : " photo"),
                missing.contains(Jewel.Requirement.IMAGE)));
        rows.add(row("video", "Vidéo", jewel.getVideoId() == null ? "Aucune (facultative)" : "En place", false));
        if (jewel.getPublishedAt() != null) {
            rows.add(row("published-at", "Date de publication", DAY.format(jewel.getPublishedAt().atZone(BusinessTime.ZONE)), false));
        }

        Map<String, Object> model = new HashMap<>();
        model.put("title", jewel.getName());
        model.put("name", jewel.getName());
        model.put("jewelId", jewel.getId().value());
        model.put("rows", rows);
        model.put("published", published);
        model.put("archived", archived);
        model.put("drafted", !published && !archived);
        model.put("back", published ? "/jewels" : archived ? "/jewels?state=archived" : "/jewels?state=drafts");
        model.put("ready", missing.isEmpty());
        if (!missing.isEmpty()) {
            model.put("missingCount", missing.size() == 1 ? "1 chose" : missing.size() + " choses");
            String field = switch (missing.getFirst()) {
                case NAME -> "name";
                case CATEGORY -> "category";
                case TAGLINE -> "tagline";
                case PRICE -> "price";
                case IMAGE -> "photos";
            };
            model.put("nextField", field);
            model.put("nextLabel", switch (missing.getFirst()) {
                case NAME -> "Renseigner le nom";
                case CATEGORY -> "Choisir la catégorie";
                case TAGLINE -> "Écrire l'accroche";
                case PRICE -> "Renseigner le prix";
                case IMAGE -> "Ajouter des photos";
            });
        }
        ctx.render("admin/jewel.mustache", model);
    }

    private static Map<String, Object> row(String field, String label, String value, boolean missing) {
        return Map.of("field", field, "label", label, "value", value == null || value.isBlank() ? "À renseigner" : value, "missing", missing);
    }

}
