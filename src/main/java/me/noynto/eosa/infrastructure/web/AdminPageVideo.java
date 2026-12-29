package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import me.noynto.eosa.pagevideo.PageVideoPlacement;

/** Les emplacements de vidéo dans l'administration : leur adresse et leurs textes. */
enum AdminPageVideo {
    WORKSHOPS("workshops", PageVideoPlacement.WORKSHOPS, "Vidéo de la page Évènements",
            "Montrée en plein écran en tête de la page Évènements, à la place de la photo, qui sert d'affiche. Filmez à l'horizontale, sujet au centre."),
    HOME("home", PageVideoPlacement.HOME_MAKING, "Vidéo de fabrication de l'accueil",
            "Montrée dans la section « Fabrication » de l'accueil, qui n'apparaît qu'avec une vidéo. Envoyez-la avec son affiche, l'image montrée avant la lecture. Sujet au centre : l'image est recadrée."),
    STORY("story", PageVideoPlacement.STORY, "Vidéo de la page Notre histoire",
            "Montrée en plein écran en tête de la page Notre histoire, à la place de la photo, qui sert d'affiche. Filmez à l'horizontale, sujet au centre.");

    final String slug;
    final PageVideoPlacement placement;
    final String title;
    final String help;

    AdminPageVideo(String slug, PageVideoPlacement placement, String title, String help) {
        this.slug = slug;
        this.placement = placement;
        this.title = title;
        this.help = help;
    }

    /** L'emplacement de l'adresse ({@code {page}}) ; refuse un nom inconnu. */
    static AdminPageVideo of(Context ctx) {
        String slug = ctx.pathParam("page");
        for (AdminPageVideo page : values()) {
            if (page.slug.equals(slug)) {
                return page;
            }
        }
        throw new IllegalArgumentException("Cette page n'a pas de vidéo.");
    }

    String path() {
        return "/page-videos/" + slug;
    }

}
