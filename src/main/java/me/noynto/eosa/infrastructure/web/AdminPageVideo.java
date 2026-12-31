package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import me.noynto.eosa.pagevideo.PageVideoPlacement;

/** Les emplacements de vidéo dans l'administration : leur adresse et leurs textes. */
enum AdminPageVideo {
    EVENTS("events", PageVideoPlacement.EVENTS, "Vidéo des évènements", "la page « Évènements »", "/events", "/workshops.webp"),
    HOME("home", PageVideoPlacement.HOME_MAKING, "Vidéo de l'accueil", "la section « Fabrication » de l'accueil", "/", null),
    STORY("story", PageVideoPlacement.STORY, "Vidéo de l'histoire", "la page « Notre histoire »", "/about", "/story.webp");

    final String slug;
    final PageVideoPlacement placement;
    final String title;
    /** L'endroit de la boutique qui montre la vidéo, au milieu d'une phrase. */
    final String target;
    /** La page de la boutique qui la montre. */
    final String shopPath;
    /** La photo que la page montre sans vidéo, ou null quand il n'y en a pas. */
    final String photo;

    AdminPageVideo(String slug, PageVideoPlacement placement, String title, String target, String shopPath, String photo) {
        this.slug = slug;
        this.placement = placement;
        this.title = title;
        this.target = target;
        this.shopPath = shopPath;
        this.photo = photo;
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
