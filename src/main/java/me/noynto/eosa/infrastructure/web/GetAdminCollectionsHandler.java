package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import me.noynto.eosa.application.ReadCollections;
import me.noynto.eosa.collection.Collection;
import me.noynto.eosa.collection.CollectionState;

public record GetAdminCollectionsHandler(ReadCollections readCollections) implements Handler {

    @Override
    public void handle(Context ctx) {
        var collections = readCollections.handle(new ReadCollections.Command(null)).collections();
        // La plus récemment publiée est celle que montre l'accueil.
        var onHome = collections.stream()
                .filter(collection -> collection.getState() == CollectionState.PUBLISHED && collection.getPublishedAt() != null)
                .max(Comparator.comparing(Collection::getPublishedAt))
                .map(Collection::getId)
                .orElse(null);

        var rows = collections.stream().map(collection -> {
            int jewels = collection.getJewelIds().size();
            boolean published = collection.getState() == CollectionState.PUBLISHED;
            boolean home = collection.getId().equals(onHome);
            String missing = collection.getVideoId() == null ? "Il manque la vidéo"
                    : collection.getPosterImageId() == null ? "Il manque l'affiche" : null;
            Map<String, Object> row = new HashMap<>();
            row.put("id", collection.getId().value());
            row.put("name", collection.getName());
            row.put("details", CollectionLabels.season(collection.getSeason()) + " " + collection.getYear()
                    + " · " + jewels + (jewels > 1 ? " bijoux" : " bijou"));
            row.put("imageId", collection.getPosterImageId() == null ? null : collection.getPosterImageId().value());
            row.put("missing", published ? null : missing);
            row.put("good", published);
            row.put("state", home ? "Sur l'accueil" : CollectionLabels.state(collection.getState()));
            return row;
        }).toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Collections");
        model.put("collections", rows);
        model.put("hasCollections", !rows.isEmpty());
        ctx.render("admin/collections.mustache", model);
    }

}
