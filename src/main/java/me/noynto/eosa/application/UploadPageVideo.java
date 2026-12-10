package me.noynto.eosa.application;

import me.noynto.eosa.pagevideo.PageVideo;
import me.noynto.eosa.pagevideo.PageVideoPlacement;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.video.Video;
import me.noynto.eosa.video.VideoProvider;

import java.util.Optional;

/**
 * Envoie la vidéo d'un emplacement. Elle remplace la précédente, qui n'est supprimée qu'une fois la nouvelle
 * enregistrée : une erreur en cours de route ne laisse jamais la page sans vidéo.
 */
public record UploadPageVideo(
        PageVideoProvider pageVideoProvider,
        VideoProvider videoProvider
) {

    public Result handle(Command command) {
        if (command.video == null) {
            throw new InvalidCommand("Choisissez une vidéo à envoyer.");
        }
        command.video.refusal().ifPresent(message -> {
            throw new InvalidCommand(message);
        });
        Optional<PageVideo> previous = pageVideoProvider.read(command.placement);
        PageVideo saved = pageVideoProvider.write(
                new PageVideo(command.placement, videoProvider.write(command.video).getId()));
        previous.ifPresent(pageVideo -> videoProvider.delete(pageVideo.videoId()));
        return new Result(saved);
    }

    public record Result(
            PageVideo pageVideo
    ) {
    }

    public record Command(
            PageVideoPlacement placement,
            Video video
    ) {
    }

    public static class InvalidCommand extends RuntimeException {
        public InvalidCommand(String message) {
            super(message);
        }
    }

}
