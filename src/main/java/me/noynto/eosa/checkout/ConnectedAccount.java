package me.noynto.eosa.checkout;

/**
 * Compte Stripe Connect d'un tiers à qui EOSA verse de l'argent.
 *
 * @param id              identifiant chez Stripe, null tant que le compte n'est pas créé
 * @param name            nom donné au compte à sa création ; null à la lecture
 * @param email           adresse du titulaire, demandée par Stripe à la création
 * @param transfersActive Stripe accepte les transferts vers ce compte
 * @param payoutsEnabled  Stripe peut virer le solde de ce compte sur sa banque
 * @param informationDue  Stripe attend des informations du titulaire
 * @param idempotencyKey  rejouer la création avec la même clé ne crée pas un second compte ; null à la lecture
 */
public record ConnectedAccount(
        String id,
        String name,
        String email,
        boolean transfersActive,
        boolean payoutsEnabled,
        boolean informationDue,
        String idempotencyKey
) {
}
