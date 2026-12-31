package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.HashMap;
import java.util.Map;
import me.noynto.eosa.application.ReadJewel;
import me.noynto.eosa.jewel.Jewel;
import me.noynto.eosa.jewel.JewelCategory;
import me.noynto.eosa.service.BusinessTime;
import me.noynto.eosa.shared.JewelId;

/** La page d'un seul champ d'un bijou. */
public record GetAdminJewelFieldHandler(ReadJewel readJewel) implements Handler {

    private static final Map<String, String> TITLES = Map.of(
            "name", "Nom", "category", "Catégorie", "tagline", "Accroche", "price", "Prix",
            "photos", "Photos", "video", "Vidéo", "published-at", "Date de publication");

    @Override
    public void handle(Context ctx) {
        String field = ctx.pathParam("field");
        Jewel jewel;
        try {
            jewel = readJewel.handle(new ReadJewel.Command(new JewelId(ctx.pathParam("id")))).jewel();
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        if (!TITLES.containsKey(field)) {
            ctx.status(404);
            return;
        }
        Map<String, Object> model = new HashMap<>();
        model.put("title", TITLES.get(field) + " · " + jewel.getName());
        model.put("heading", TITLES.get(field));
        model.put("jewelId", jewel.getId().value());
        model.put("isName", field.equals("name"));
        model.put("isCategory", field.equals("category"));
        model.put("isTagline", field.equals("tagline"));
        model.put("isPrice", field.equals("price"));
        model.put("isPhotos", field.equals("photos"));
        model.put("isVideo", field.equals("video"));
        model.put("isPublishedAt", field.equals("published-at"));
        model.put("name", jewel.getName());
        model.put("tagline", jewel.getTagline() != null ? jewel.getTagline() : "");
        model.put("price", jewel.getPrice() != null ? PriceFormat.price(jewel.getPrice()) : "");
        model.put("necklace", jewel.getCategory() == JewelCategory.NECKLACE);
        model.put("bracelet", jewel.getCategory() == JewelCategory.BRACELET);
        model.put("publishedOn", jewel.getPublishedAt() != null
                ? jewel.getPublishedAt().atZone(BusinessTime.ZONE).toLocalDate().toString() : "");
        model.put("hasImages", !jewel.getImageIds().isEmpty());
        model.put("images", jewel.getImageIds().stream().map(id -> Map.of("id", id.value())).toList());
        model.put("hasVideo", jewel.getVideoId() != null);
        model.put("videoId", jewel.getVideoId() != null ? jewel.getVideoId().value() : "");
        ctx.render("admin/jewel-field.mustache", model);
    }

}
