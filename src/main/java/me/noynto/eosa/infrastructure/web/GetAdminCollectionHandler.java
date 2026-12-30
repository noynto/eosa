package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import me.noynto.eosa.application.ReadCollection;
import me.noynto.eosa.collection.Collection;
import me.noynto.eosa.collection.CollectionState;
import me.noynto.eosa.shared.CollectionId;

/** La page d'une collection, ou celle d'une de ses parties ({@code section} : info, media ou jewels). */
public record GetAdminCollectionHandler(ReadCollection readCollection) implements Handler {

    @Override
    public void handle(Context ctx) {
        String section = ctx.pathParamMap().get("section");
        if (section != null && !Set.of("info", "media", "jewels").contains(section)) {
            ctx.status(404);
            return;
        }
        try {
            var collection = readCollection.handle(new ReadCollection.Command(new CollectionId(ctx.pathParam("id")))).collection();
            boolean hasVideo = collection.getVideoId() != null;
            boolean hasPoster = collection.getPosterImageId() != null;
            boolean published = collection.getState() == CollectionState.PUBLISHED;
            int jewels = collection.getJewelIds().size();
            int missing = (hasVideo ? 0 : 1) + (hasPoster ? 0 : 1);
            Map<String, Object> model = new HashMap<>();
            model.put("title", collection.getName());
            model.put("collectionId", collection.getId().value());
            model.put("name", collection.getName());
            model.put("year", collection.getYear());
            model.put("headline", collection.getHeadline() != null ? collection.getHeadline() : "");
            model.put("blurb", collection.getBlurb() != null ? collection.getBlurb() : "");
            model.put("maxHeadlineLength", Collection.MAX_HEADLINE_LENGTH);
            model.put("maxBlurbLength", Collection.MAX_BLURB_LENGTH);
            model.put("seasons", CollectionLabels.seasonOptions(collection.getSeason()));
            model.put("seasonLabel", CollectionLabels.season(collection.getSeason()) + " " + collection.getYear());
            model.put("stateLabel", CollectionLabels.state(collection.getState()));
            model.put("published", published);
            model.put("archived", collection.getState() == CollectionState.ARCHIVED);
            model.put("drafted", collection.getState() == CollectionState.DRAFTED);
            model.put("hasVideo", hasVideo);
            model.put("videoId", hasVideo ? collection.getVideoId().value() : "");
            model.put("hasPoster", hasPoster);
            model.put("posterImageId", hasPoster ? collection.getPosterImageId().value() : "");
            model.put("ready", missing == 0);
            model.put("missingCount", missing == 1 ? "1 chose" : missing + " choses");
            model.put("nextLabel", !hasVideo ? "Ajouter la vidéo" : "Ajouter l'affiche");
            model.put("mediaLabel", missing == 0 ? "En place" : missing == 2 ? "Il manque la vidéo et l'affiche"
                    : !hasVideo ? "Il manque la vidéo" : "Il manque l'affiche");
            model.put("jewelsLabel", jewels + (jewels > 1 ? " bijoux" : " bijou"));
            ctx.render(section == null ? "admin/collection.mustache" : "admin/collection-" + section + ".mustache", model);
        } catch (RuntimeException e) {
            ctx.status(404);
        }
    }

}
