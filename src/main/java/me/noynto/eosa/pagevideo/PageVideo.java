package me.noynto.eosa.pagevideo;

import me.noynto.eosa.shared.ImageId;
import me.noynto.eosa.shared.VideoId;

/** La vidéo d'un emplacement ; {@code posterImageId} est null quand la photo de la page sert d'affiche. */
public record PageVideo(
        PageVideoPlacement placement,
        VideoId videoId,
        ImageId posterImageId
) {
}
