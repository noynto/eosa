package me.noynto.eosa.pagevideo;

/** Un emplacement de la boutique qui peut montrer une vidéo. */
public enum PageVideoPlacement {
    /** En tête de la page des ateliers. */
    WORKSHOPS(false),
    /** Section « Fabrication » de l'accueil : sans vidéo, il n'y a pas de section, donc pas de photo à reprendre. */
    HOME_MAKING(true),
    /** En tête de la page « Notre histoire ». */
    STORY(false);

    private final boolean ownPoster;

    PageVideoPlacement(boolean ownPoster) {
        this.ownPoster = ownPoster;
    }

    /** Vrai quand l'affiche s'envoie avec la vidéo ; sinon la photo de la page sert d'affiche. */
    public boolean hasOwnPoster() {
        return ownPoster;
    }
}
