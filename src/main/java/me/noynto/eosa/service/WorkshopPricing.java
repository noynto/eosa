package me.noynto.eosa.service;

import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
import me.noynto.eosa.workshop.WorkshopJewelPrices;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Les montants d'une réservation d'atelier, en centimes entiers : montant en ligne, part payée par une carte
 * cadeau, reste à payer chez Stripe, et ce qui se règle sur place selon le bijou. La règle croise la session
 * (son montant) et la carte cadeau : c'est un service statique, sans provider ; le cas d'usage lui donne ce
 * qu'il a lu.
 */
public final class WorkshopPricing {

    /** Stripe refuse un total entre 0 et 0,50 € (il accepte 0 €) : la carte déduit moins pour laisser ce minimum. */
    public static final int MINIMUM_PAYABLE_CENTS = 50;

    private WorkshopPricing() {
    }

    /**
     * @param kind          nature du montant de réservation de la session
     * @param unitCents     montant par place
     * @param seats         nombre de places demandées
     * @param giftCard      la carte saisie, null si le code n'existe pas
     * @param giftCardEntered vrai si un code a été saisi (même inconnu), pour refuser un code invalide
     */
    public static Quote quote(WorkshopBookingAmountKind kind, int unitCents, int seats, GiftCard giftCard,
                              boolean giftCardEntered, Instant now) {
        int total = seats * unitCents;
        int giftCardCents = 0;
        Integer balanceLeft = null;
        String refusal = null;
        if (giftCardEntered) {
            // Inconnue, annulée, expirée ou soldée : le même message, sans révéler laquelle.
            if (giftCard == null || !giftCard.isUsable(now)) {
                refusal = "Ce code n'est pas valable.";
            } else {
                int balance = giftCard.balance().movePointRight(2).setScale(0, RoundingMode.DOWN).intValueExact();
                int deduction = Math.min(balance, total);
                int remaining = total - deduction;
                if (remaining > 0 && remaining < MINIMUM_PAYABLE_CENTS) {
                    deduction = total - MINIMUM_PAYABLE_CENTS;
                }
                if (deduction <= 0) {
                    refusal = "Cette carte ne peut pas s'appliquer à cette réservation.";
                } else {
                    giftCardCents = deduction;
                    balanceLeft = balance - deduction;
                }
            }
        }
        return new Quote(kind, unitCents, seats, total, giftCardCents, total - giftCardCents, balanceLeft, refusal,
                onSite(kind, WorkshopJewelPrices.NECKLACE_CENTS, unitCents),
                onSite(kind, WorkshopJewelPrices.BRACELET_CENTS, unitCents));
    }

    /**
     * Ce qui se règle sur place pour une place : le prix du bijou moins l'acompte, ou le prix entier avec un supplément.
     */
    public static int onSite(WorkshopBookingAmountKind kind, int jewelCents, int unitCents) {
        return kind == WorkshopBookingAmountKind.DEPOSIT ? Math.max(0, jewelCents - unitCents) : jewelCents;
    }

    /**
     * @param totalCents       montant en ligne : places × montant par place
     * @param giftCardCents    part payée par la carte, zéro sans carte ou carte refusée
     * @param payNowCents      reste à payer chez Stripe : zéro, ou au moins 50 centimes
     * @param giftCardBalanceLeftCents solde restant de la carte après la réservation ; null sans carte appliquée
     * @param giftCardRefusal  raison du refus d'un code saisi ; null sinon
     * @param necklaceOnSiteCents prix à régler sur place, par place, pour un collier
     * @param braceletOnSiteCents prix à régler sur place, par place, pour un bracelet
     */
    public record Quote(
            WorkshopBookingAmountKind kind,
            int unitCents,
            int seats,
            int totalCents,
            int giftCardCents,
            int payNowCents,
            Integer giftCardBalanceLeftCents,
            String giftCardRefusal,
            int necklaceOnSiteCents,
            int braceletOnSiteCents
    ) {

        public boolean hasGiftCard() {
            return giftCardCents > 0;
        }

        /** La carte couvre toute la réservation : aucun paiement chez Stripe. */
        public boolean coveredByGiftCard() {
            return payNowCents == 0;
        }
    }

}
