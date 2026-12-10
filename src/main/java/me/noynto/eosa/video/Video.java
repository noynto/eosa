package me.noynto.eosa.video;

import me.noynto.eosa.shared.VideoId;

import java.util.Optional;
import java.util.Set;

/** Les métadonnées d'une vidéo ; le contenu ne se lit que par plages (voir {@link VideoProvider#readRange}). */
public class Video {

    // Seul format accepté : lu partout (Safari et iOS compris), sans piste audio dans la boutique.
    public static final Set<String> ACCEPTED_FORMATS = Set.of("video/mp4");

    public static final int MAX_SIZE = 8 * 1024 * 1024;

    private VideoId id;
    private String name;
    private String format;
    private int size;
    private byte[] content;

    public Video() {
    }

    /** Pourquoi cette vidéo envoyée est refusée, en une phrase pour l'administration ; vide si elle est acceptée. */
    public Optional<String> refusal() {
        if (!ACCEPTED_FORMATS.contains(format)) {
            return Optional.of("Le format de la vidéo n'est pas accepté : MP4.");
        }
        if (content == null || content.length == 0) {
            return Optional.of("La vidéo est vide.");
        }
        if (content.length > MAX_SIZE) {
            return Optional.of("La vidéo dépasse " + MAX_SIZE / (1024 * 1024) + " Mo.");
        }
        // Un MP4 peut contenir du H.265, que Firefox ne lit pas : seul le H.264 est lu partout.
        Optional<String> codec = Mp4Codec.videoCodec(content);
        if (codec.isEmpty()) {
            return Optional.of("Le codec de la vidéo n'a pas pu être lu : envoyez un MP4 en H.264.");
        }
        return codec.filter(name -> !Mp4Codec.isH264(name))
                .map(name -> "La vidéo est encodée en " + Mp4Codec.label(name) + ", que tous les navigateurs ne savent pas lire. "
                        + "Exportez-la en H.264, par exemple : ffmpeg -i entree.mp4 -an -c:v libx264 -pix_fmt yuv420p -movflags +faststart sortie.mp4");
    }

    public VideoId getId() {
        return id;
    }

    public void setId(VideoId id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }

    /** Renseigné seulement pour l'écriture ; la lecture ne le remplit jamais. */
    public byte[] getContent() {
        return content;
    }

    public void setContent(byte[] content) {
        this.content = content;
    }
}
