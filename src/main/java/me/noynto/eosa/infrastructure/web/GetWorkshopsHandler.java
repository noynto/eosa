package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadWorkshopsPage;
import me.noynto.eosa.shared.VideoId;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Page des ateliers : présentation, prochaines sessions (chaque carte se charge puis se rafraîchit
 * d'elle-même), déroulé et tarifs.
 */
public record GetWorkshopsHandler(
        ReadWorkshopsPage readWorkshopsPage,
        String baseUrl
) implements Handler {

    @Override
    public void handle(Context ctx) {
        var page = readWorkshopsPage.handle();
        List<Map<String, Object>> upcomingSessions = page.upcomingSessionIds().stream()
                .map(id -> Map.<String, Object>of("id", id.value()))
                .toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Eosa — Évènements collaboratifs");
        model.put("description", "Créez votre propre collier ou bracelet en pierres naturelles lors d'un évènement collaboratif EOSA à Nancy, en petit groupe.");
        model.put("ogImageUrl", baseUrl + "/workshops.webp");
        model.put("canonicalUrl", baseUrl + ctx.path());
        model.put("upcomingSessions", upcomingSessions);
        model.put("hasUpcomingSessions", !upcomingSessions.isEmpty());
        model.put("hasVideo", page.videoId().isPresent());
        model.put("videoId", page.videoId().map(VideoId::value).orElse(""));
        ctx.render("workshops.mustache", model);
    }

}
