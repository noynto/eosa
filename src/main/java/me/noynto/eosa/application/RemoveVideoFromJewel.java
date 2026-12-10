package me.noynto.eosa.application;

import me.noynto.eosa.jewel.Jewel;
import me.noynto.eosa.jewel.JewelProvider;
import me.noynto.eosa.shared.JewelId;
import me.noynto.eosa.shared.VideoId;
import me.noynto.eosa.video.VideoProvider;

/** Retire la vidéo d'un bijou et la supprime. */
public record RemoveVideoFromJewel(
        JewelProvider jewelProvider,
        VideoProvider videoProvider
) {

    public Result handle(Command command) {
        if (command.jewelId == null || command.jewelId.value() == null) {
            throw new InvalidCommand("L'identifiant du bijou est requis.");
        }
        Jewel jewel = jewelProvider.read(command.jewelId)
                .orElseThrow(() -> new InvalidCommand("Le bijou " + command.jewelId.value() + " n'existe pas."));
        VideoId videoId = jewel.getVideoId();
        if (videoId == null) {
            return new Result(jewel);
        }
        jewel.setVideoId(null);
        // Le bijou d'abord : la vidéo ne doit plus y être rattachée quand elle disparaît.
        Jewel saved = jewelProvider.write(jewel);
        videoProvider.delete(videoId);
        return new Result(saved);
    }

    public record Result(
            Jewel jewel
    ) {
    }

    public record Command(
            JewelId jewelId
    ) {
    }

    public static class InvalidCommand extends RuntimeException {
        public InvalidCommand(String message) {
            super(message);
        }
    }

}
