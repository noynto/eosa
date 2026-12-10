package me.noynto.eosa.infrastructure.web;

import io.javalin.http.UploadedFile;
import me.noynto.eosa.video.Video;

import java.io.IOException;
import java.io.UncheckedIOException;

/** La vidéo d'un champ de fichier envoyé par l'administration. */
final class VideoUpload {

    private VideoUpload() {
    }

    /** Un champ de fichier laissé vide arrive avec un nom vide : rien n'est envoyé (null). */
    static Video from(UploadedFile file) {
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
