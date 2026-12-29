package me.noynto.eosa.checkout;

/**
 * Compte Stripe Connect d'un tiers à qui EOSA verse de l'argent.
 *
 * @param transfersActive Stripe accepte les transferts vers ce compte
 * @param payoutsEnabled  Stripe peut virer le solde de ce compte sur sa banque
 */
public record ConnectedAccount(
        String id,
        boolean transfersActive,
        boolean payoutsEnabled
) {
}
