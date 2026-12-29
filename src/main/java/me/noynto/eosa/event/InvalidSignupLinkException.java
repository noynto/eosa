package me.noynto.eosa.event;

/** Le lien d'inscription est inconnu, expiré ou remplacé ; à distinguer d'une panne passagère. */
public class InvalidSignupLinkException extends RuntimeException {

    public InvalidSignupLinkException() {
        super("Ce lien n'est plus valable.");
    }

}
