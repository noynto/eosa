package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadPageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.shared.VideoId;

import java.util.HashMap;
import java.util.Map;

public record GetAdminWorkshopPageVideoHandler(ReadPageVideo readPageVideo) implements Handler {

    @Override
    public void handle(Context ctx) {
        var videoId = readPageVideo.handle(new ReadPageVideo.Query(PageVideoPlacement.WORKSHOPS)).videoId();
        Map<String, Object> model = new HashMap<>();
        model.put("title", "Vidéo de la page Ateliers");
        model.put("hasVideo", videoId.isPresent());
        model.put("videoId", videoId.map(VideoId::value).orElse(""));
        ctx.render("admin/workshop-page-video.mustache", model);
    }

}
