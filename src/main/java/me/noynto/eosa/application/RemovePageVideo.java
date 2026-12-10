package me.noynto.eosa.application;

import me.noynto.eosa.image.ImageProvider;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.video.VideoProvider;

/** Retire la vidéo d'un emplacement et la supprime avec son affiche ; sans effet s'il n'en a pas. */
public record RemovePageVideo(
        PageVideoProvider pageVideoProvider,
        VideoProvider videoProvider,
        ImageProvider imageProvider
) {

    public void handle(Command command) {
        pageVideoProvider.read(command.placement()).ifPresent(pageVideo -> {
            // L'emplacement d'abord : les médias ne doivent plus y être rattachés quand ils disparaissent.
            pageVideoProvider.delete(command.placement());
            videoProvider.delete(pageVideo.videoId());
            if (pageVideo.posterImageId() != null) {
                imageProvider.delete(pageVideo.posterImageId());
            }
        });
    }

    public record Command(
            PageVideoPlacement placement
    ) {
    }

}
