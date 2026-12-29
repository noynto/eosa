package me.noynto.eosa.checkout;

/**
 * Transfert du solde Stripe d'EOSA vers un compte connecté.
 *
 * @param id             identifiant chez Stripe, null tant que le transfert n'est pas écrit
 * @param group          ce que le transfert règle : sert à le retrouver
 * @param idempotencyKey rejouer l'écriture avec la même clé ne verse jamais deux fois ; null à la lecture
 */
public record Transfer(
        String id,
        String accountId,
        int amountCents,
        String group,
        String idempotencyKey
) {
}
