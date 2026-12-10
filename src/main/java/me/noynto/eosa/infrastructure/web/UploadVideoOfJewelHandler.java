package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.UploadedFile;
import me.noynto.eosa.application.UploadVideoOfJewel;
import me.noynto.eosa.shared.JewelId;
import me.noynto.eosa.video.Video;

import java.io.IOException;
import java.io.UncheckedIOException;

public record UploadVideoOfJewelHandler(UploadVideoOfJewel uploadVideoOfJewel) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            uploadVideoOfJewel.handle(new UploadVideoOfJewel.Command(
                    new JewelId(ctx.pathParam("id")),
                    toVideo(ctx.uploadedFile("video"))
            ));
            ctx.header("HX-Redirect", "/jewels/" + ctx.pathParam("id"));
            ctx.status(200);
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

    /** Un champ de fichier laissé vide arrive avec un nom vide : rien n'est envoyé. */
    private static Video toVideo(UploadedFile file) {
        if (file == null || file.filename().isBlank()) {
            return null;
        }
        Video video = new Video();
        video.setName(file.filename());
        video.setFormat(file.contentType());
        try {
            // Un octet de plus que la limite suffit pour la refuser, sans lire un fichier énorme en mémoire.
            video.setContent(file.content().readNBytes(Video.MAX_SIZE + 1));
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de lire la vidéo.", e);
        }
        return video;
    }

}
