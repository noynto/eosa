package me.noynto.eosa.application;

import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.video.VideoProvider;

/** Retire la vidéo d'un emplacement et la supprime ; sans effet s'il n'en a pas. */
public record RemovePageVideo(
        PageVideoProvider pageVideoProvider,
        VideoProvider videoProvider
) {

    public void handle(Command command) {
        pageVideoProvider.read(command.placement()).ifPresent(pageVideo -> {
            // L'emplacement d'abord : la vidéo ne doit plus y être rattachée quand elle disparaît.
            pageVideoProvider.delete(command.placement());
            videoProvider.delete(pageVideo.videoId());
        });
    }

    public record Command(
            PageVideoPlacement placement
    ) {
    }

}
