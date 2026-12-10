package me.noynto.eosa.pagevideo;

import me.noynto.eosa.shared.VideoId;

/** La vidéo d'un emplacement. */
public record PageVideo(
        PageVideoPlacement placement,
        VideoId videoId
) {
}
