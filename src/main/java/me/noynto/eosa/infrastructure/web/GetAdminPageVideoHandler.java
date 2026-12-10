package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadPageVideo;
import me.noynto.eosa.pagevideo.PageVideo;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public record GetAdminPageVideoHandler(ReadPageVideo readPageVideo) implements Handler {

    @Override
    public void handle(Context ctx) {
        AdminPageVideo page;
        try {
            page = AdminPageVideo.of(ctx);
        } catch (IllegalArgumentException e) {
            ctx.status(404);
            return;
        }
        Optional<PageVideo> pageVideo = readPageVideo.handle(new ReadPageVideo.Query(page.placement)).pageVideo();
        Map<String, Object> model = new HashMap<>();
        model.put("title", page.title);
        model.put("help", page.help);
        model.put("path", page.path());
        model.put("hasOwnPoster", page.placement.hasOwnPoster());
        model.put("hasVideo", pageVideo.isPresent());
        model.put("videoId", pageVideo.map(video -> video.videoId().value()).orElse(""));
        String posterId = pageVideo.map(PageVideo::posterImageId).map(id -> id.value()).orElse(null);
        model.put("hasPoster", posterId != null);
        model.put("posterId", posterId);
        ctx.render("admin/page-video.mustache", model);
    }

}
