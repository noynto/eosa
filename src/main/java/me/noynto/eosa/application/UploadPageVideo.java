package me.noynto.eosa.application;

import me.noynto.eosa.image.Image;
import me.noynto.eosa.image.ImageProvider;
import me.noynto.eosa.pagevideo.PageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.shared.ImageId;
import me.noynto.eosa.shared.VideoId;
import me.noynto.eosa.video.VideoProvider;
import me.noynto.eosa.video.Video;

import java.util.Optional;

/**
 * Envoie la vidéo d'un emplacement et, pour ceux qui en ont une, son affiche. Chacune remplace la précédente, qui
 * n'est supprimée qu'une fois la nouvelle enregistrée : une erreur en cours de route ne laisse jamais la page sans
 * média.
 */
public record UploadPageVideo(
        PageVideoProvider pageVideoProvider,
        VideoProvider videoProvider,
        ImageProvider imageProvider
) {

    public Result handle(Command command) {
        if (command.video == null && command.poster == null) {
            throw new InvalidCommand("Choisissez un fichier à envoyer.");
        }
        if (command.video != null) {
            command.video.refusal().ifPresent(message -> {
                throw new InvalidCommand(message);
            });
        }
        if (command.poster != null) {
            if (!command.placement.hasOwnPoster()) {
                throw new InvalidCommand("La photo de la page sert d'affiche à cet emplacement.");
            }
            if (!Image.ACCEPTED_FORMATS.contains(command.poster.getFormat())) {
                throw new InvalidCommand("Le format de l'affiche n'est pas accepté : JPEG, PNG, WebP ou AVIF.");
            }
        }
        Optional<PageVideo> previous = pageVideoProvider.read(command.placement);
        if (previous.isEmpty()) {
            if (command.video == null) {
                throw new InvalidCommand("Choisissez une vidéo à envoyer.");
            }
            if (command.placement.hasOwnPoster() && command.poster == null) {
                throw new InvalidCommand("Choisissez aussi l'affiche, montrée avant la lecture.");
            }
        }

        VideoId videoId = command.video != null
                ? videoProvider.write(command.video).getId()
                : previous.orElseThrow().videoId();
        ImageId posterImageId = command.poster != null
                ? imageProvider.upload(command.poster).getId()
                : previous.map(PageVideo::posterImageId).orElse(null);
        PageVideo saved = pageVideoProvider.write(new PageVideo(command.placement, videoId, posterImageId));

        previous.ifPresent(pageVideo -> {
            if (command.video != null) {
                videoProvider.delete(pageVideo.videoId());
            }
            if (command.poster != null && pageVideo.posterImageId() != null) {
                imageProvider.delete(pageVideo.posterImageId());
            }
        });
        return new Result(saved);
    }

    public record Result(
            PageVideo pageVideo
    ) {
    }

    /** {@code video} et {@code poster} sont nuls quand on n'en envoie pas. */
    public record Command(
            PageVideoPlacement placement,
            Video video,
            Image poster
    ) {
    }

    public static class InvalidCommand extends RuntimeException {
        public InvalidCommand(String message) {
            super(message);
        }
    }

}
