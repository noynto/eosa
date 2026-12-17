package me.noynto.eosa.service;

import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardState;
import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkshopPricingTest {

    private final Instant now = Instant.parse("2026-12-17T10:00:00Z");

    private GiftCard card(String balance) {
        var giftCard = new GiftCard();
        giftCard.setState(GiftCardState.ACTIVE);
        giftCard.setExpiresAt(now.plusSeconds(3600));
        giftCard.getMovements().add(new GiftCardMovement(GiftCardMovementKind.ISSUED, new BigDecimal(balance), null, now));
        return giftCard;
    }

    @Test
    void withoutACard_theWholeAmountIsPaidNow() {
        var quote = WorkshopPricing.quote(WorkshopBookingAmountKind.DEPOSIT, 1000, 3, null, false, now);

        assertEquals(3000, quote.totalCents());
        assertEquals(0, quote.giftCardCents());
        assertEquals(3000, quote.payNowCents());
        assertFalse(quote.hasGiftCard());
        assertNull(quote.giftCardRefusal());
        assertNull(quote.giftCardBalanceLeftCents());
    }

    @Test
    void aDeposit_isDeductedFromTheJewelOnSite() {
        var quote = WorkshopPricing.quote(WorkshopBookingAmountKind.DEPOSIT, 1000, 1, null, false, now);

        assertEquals(2300, quote.necklaceOnSiteCents());
        assertEquals(1300, quote.braceletOnSiteCents());
    }

    @Test
    void aSupplement_isNotDeductedFromTheJewel() {
        var quote = WorkshopPricing.quote(WorkshopBookingAmountKind.SUPPLEMENT, 500, 2, null, false, now);

        assertEquals(1000, quote.totalCents());
        assertEquals(3300, quote.necklaceOnSiteCents());
        assertEquals(2300, quote.braceletOnSiteCents());
    }

    @Test
    void aPartialCard_paysItsBalanceAndLeavesTheRestToStripe() {
        var quote = WorkshopPricing.quote(WorkshopBookingAmountKind.DEPOSIT, 1000, 3, card("20"), true, now);

        assertEquals(2000, quote.giftCardCents());
        assertEquals(1000, quote.payNowCents());
        assertEquals(0, quote.giftCardBalanceLeftCents());
        assertFalse(quote.coveredByGiftCard());
    }

    @Test
    void aCardThatCoversEverything_leavesNothingToPayAndKeepsItsRemainder() {
        var quote = WorkshopPricing.quote(WorkshopBookingAmountKind.DEPOSIT, 1000, 3, card("33"), true, now);

        assertEquals(3000, quote.giftCardCents());
        assertEquals(0, quote.payNowCents());
        assertEquals(300, quote.giftCardBalanceLeftCents());
        assertTrue(quote.coveredByGiftCard());
    }

    @Test
    void stripeRefusesLessThanFiftyCents_soTheCardDeductsLess() {
        // 30 € à payer, carte de 29,80 € : il resterait 0,20 €, la carte ne déduit que 29,50 €.
        var quote = WorkshopPricing.quote(WorkshopBookingAmountKind.DEPOSIT, 1000, 3, card("29.80"), true, now);

        assertEquals(2950, quote.giftCardCents());
        assertEquals(50, quote.payNowCents());
        assertEquals(30, quote.giftCardBalanceLeftCents());
    }

    @Test
    void aCardThatWouldLeaveNothingUseful_isRefused() {
        // Une place à 0,40 €, carte de 0,10 € : la carte laisserait 0,30 € (moins de 0,50 €) et ne peut pas déduire moins que rien.
        var quote = WorkshopPricing.quote(WorkshopBookingAmountKind.SUPPLEMENT, 40, 1, card("0.10"), true, now);

        assertEquals(0, quote.giftCardCents());
        assertEquals("Cette carte ne peut pas s'appliquer à cette réservation.", quote.giftCardRefusal());
        assertEquals(40, quote.payNowCents());
    }

    @Test
    void aTotalOfFiftyCentsIsFullyCoveredByAnyCardThatHasIt() {
        var quote = WorkshopPricing.quote(WorkshopBookingAmountKind.SUPPLEMENT, 50, 1, card("10"), true, now);

        assertEquals(50, quote.giftCardCents());
        assertEquals(0, quote.payNowCents());
    }

    @Test
    void anUnknownOrExpiredCode_getsTheSameMessage() {
        var expired = card("50");
        expired.setExpiresAt(now.minusSeconds(1));

        assertEquals("Ce code n'est pas valable.",
                WorkshopPricing.quote(WorkshopBookingAmountKind.DEPOSIT, 1000, 1, null, true, now).giftCardRefusal());
        assertEquals("Ce code n'est pas valable.",
                WorkshopPricing.quote(WorkshopBookingAmountKind.DEPOSIT, 1000, 1, expired, true, now).giftCardRefusal());
        assertEquals(1000, WorkshopPricing.quote(WorkshopBookingAmountKind.DEPOSIT, 1000, 1, null, true, now).payNowCents());
    }

}
