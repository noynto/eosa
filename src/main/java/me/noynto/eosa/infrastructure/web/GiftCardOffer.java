package me.noynto.eosa.infrastructure.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * L'offre publique de cartes cadeau : ses montants proposés, ses bornes et sa validité, lus dans la configuration.
 */
public record GiftCardOffer(
        List<Integer> presetAmounts,
        BigDecimal minimumAmount,
        BigDecimal maximumAmount,
        int validityDays
) {

    /** Un montant proposé qui correspond au tarif d'un atelier. */
    public record WorkshopAmount(String label, int value) {
    }

    /** Les tarifs des ateliers, ceux de la page « Ateliers » : à changer avec elle. */
    private static final List<WorkshopAmount> WORKSHOP_AMOUNTS = List.of(
            new WorkshopAmount("Bracelet créé en évènement", 23),
            new WorkshopAmount("Collier créé en évènement", 33)
    );

    /** Les montants d'atelier que les bornes d'achat acceptent. */
    public List<WorkshopAmount> workshopAmounts() {
        return WORKSHOP_AMOUNTS.stream()
                .filter(amount -> BigDecimal.valueOf(amount.value()).compareTo(minimumAmount) >= 0
                        && BigDecimal.valueOf(amount.value()).compareTo(maximumAmount) <= 0)
                .toList();
    }

    /** « un an », « 2 ans » ou « 90 jours ». */
    public String validityLabel() {
        return validityDays % 365 == 0
                ? (validityDays / 365 == 1 ? "un an" : (validityDays / 365) + " ans")
                : validityDays + " jours";
    }

    /** Ce que les pages de texte (CGV, FAQ) lisent de l'offre. */
    public Map<String, Object> textModel() {
        return Map.of(
                "giftCardMinimum", minimumAmount.intValue(),
                "giftCardMaximum", maximumAmount.intValue(),
                "giftCardValidity", validityLabel()
        );
    }

}
