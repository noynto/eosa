package me.noynto.eosa.application;

import me.noynto.eosa.jewel.Jewel;
import me.noynto.eosa.jewel.JewelProvider;
import me.noynto.eosa.shared.JewelId;
import me.noynto.eosa.shared.VideoId;
import me.noynto.eosa.video.Video;
import me.noynto.eosa.video.VideoProvider;

/**
 * Envoie la vidéo d'un bijou. Elle remplace la précédente, qui n'est supprimée qu'une fois le bijou enregistré :
 * une erreur en cours de route ne laisse jamais le bijou sans vidéo.
 */
public record UploadVideoOfJewel(
        JewelProvider jewelProvider,
        VideoProvider videoProvider
) {

    public Result handle(Command command) {
        if (command.jewelId == null || command.jewelId.value() == null) {
            throw new InvalidCommand("L'identifiant du bijou est requis.");
        }
        if (command.video == null) {
            throw new InvalidCommand("Choisissez une vidéo à envoyer.");
        }
        command.video.refusal().ifPresent(message -> {
            throw new InvalidCommand(message);
        });
        Jewel jewel = jewelProvider.read(command.jewelId)
                .orElseThrow(() -> new InvalidCommand("Le bijou " + command.jewelId.value() + " n'existe pas."));

        VideoId previousVideoId = jewel.getVideoId();
        jewel.setVideoId(videoProvider.write(command.video).getId());
        Jewel saved = jewelProvider.write(jewel);
        if (previousVideoId != null) {
            videoProvider.delete(previousVideoId);
        }
        return new Result(saved);
    }

    public record Result(
            Jewel jewel
    ) {
    }

    public record Command(
            JewelId jewelId,
            Video video
    ) {
    }

    public static class InvalidCommand extends RuntimeException {
        public InvalidCommand(String message) {
            super(message);
        }
    }

}
