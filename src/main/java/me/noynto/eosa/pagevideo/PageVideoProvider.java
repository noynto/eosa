package me.noynto.eosa.pagevideo;

import java.util.Optional;

public interface PageVideoProvider {

    Optional<PageVideo> read(PageVideoPlacement placement);

    /** Écrit la vidéo de l'emplacement, à la place de celle qu'il avait. */
    PageVideo write(PageVideo pageVideo);

    void delete(PageVideoPlacement placement);

}
