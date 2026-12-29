package me.noynto.eosa.checkout;

/**
 * Lien vers l'inscription d'un compte connecté chez Stripe. Il ne sert qu'une fois et expire en quelques minutes.
 *
 * @param returnUrl où Stripe ramène la personne, à la fin ou si le lien a expiré
 * @param url       adresse chez Stripe, null tant que le lien n'est pas créé
 */
public record AccountSignupLink(
        String accountId,
        String returnUrl,
        String url
) {
}
