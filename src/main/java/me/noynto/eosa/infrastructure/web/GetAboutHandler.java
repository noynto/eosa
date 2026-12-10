package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadPageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;

import java.util.HashMap;
import java.util.Map;

/** La page « Notre histoire » : son texte est dans le template, sa vidéo vient de l'administration. */
public record GetAboutHandler(ReadPageVideo readPageVideo, String baseUrl) implements Handler {

    @Override
    public void handle(Context ctx) {
        var video = readPageVideo.handle(new ReadPageVideo.Query(PageVideoPlacement.STORY)).pageVideo();
        Map<String, Object> model = new HashMap<>();
        model.put("title", "Eosa — Notre histoire");
        model.put("description", "EOSA, ce sont des bijoux en pierres naturelles faits main à Nancy par Chloé, un par un.");
        model.put("ogImageUrl", baseUrl + "/story.webp");
        model.put("canonicalUrl", baseUrl + ctx.path());
        model.put("hasVideo", video.isPresent());
        model.put("videoId", video.map(pageVideo -> pageVideo.videoId().value()).orElse(""));
        ctx.render("about.mustache", model);
    }

}
