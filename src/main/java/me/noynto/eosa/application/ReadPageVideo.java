package me.noynto.eosa.application;

import me.noynto.eosa.pagevideo.PageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.shared.VideoId;

import java.util.Optional;

public record ReadPageVideo(
        PageVideoProvider pageVideoProvider
) {

    public Result handle(Query query) {
        return new Result(pageVideoProvider.read(query.placement()).map(PageVideo::videoId));
    }

    public record Result(
            Optional<VideoId> videoId
    ) {
    }

    public record Query(
            PageVideoPlacement placement
    ) {
    }

}
