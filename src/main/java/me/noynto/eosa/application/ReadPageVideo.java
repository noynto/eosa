package me.noynto.eosa.application;

import me.noynto.eosa.pagevideo.PageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;

import java.util.Optional;

public record ReadPageVideo(
        PageVideoProvider pageVideoProvider
) {

    public Result handle(Query query) {
        return new Result(pageVideoProvider.read(query.placement()));
    }

    public record Result(
            Optional<PageVideo> pageVideo
    ) {
    }

    public record Query(
            PageVideoPlacement placement
    ) {
    }

}
