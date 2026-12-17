package me.noynto.eosa.infrastructure.web;

import com.github.mustachejava.DefaultMustacheFactory;
import me.noynto.eosa.application.QuoteWorkshopBooking;
import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardState;
import me.noynto.eosa.service.WorkshopPricing;
import me.noynto.eosa.workshop.WorkshopBookingAmountKind;
import me.noynto.eosa.workshop.WorkshopSession;
import org.junit.jupiter.api.Test;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkshopBookingQuoteTemplateTest {

    private final Instant now = Instant.parse("2026-12-17T10:00:00Z");

    private String render(WorkshopBookingAmountKind kind, int unit, int seats, GiftCard card, boolean entered) {
        var session = new WorkshopSession();
        session.setId(new me.noynto.eosa.shared.WorkshopSessionId("s"));
        var quote = WorkshopPricing.quote(kind, unit, seats, card, entered, now);
        var model = GetWorkshopBookingQuoteHandler.model(new QuoteWorkshopBooking.Result(session, quote, 8, 4));
        var out = new StringWriter();
        new DefaultMustacheFactory("templates").compile("partials/workshop-booking-quote.mustache").execute(out, model);
        return out.toString();
    }

    private GiftCard card(String balance) {
        var giftCard = new GiftCard();
        giftCard.setState(GiftCardState.ACTIVE);
        giftCard.setExpiresAt(now.plusSeconds(3600));
        giftCard.getMovements().add(new GiftCardMovement(GiftCardMovementKind.ISSUED, new BigDecimal(balance), null, now));
        return giftCard;
    }

    @Test
    void aDepositShowsWhatIsPaidNowAndWhatIsLeftOnSite() {
        String html = render(WorkshopBookingAmountKind.DEPOSIT, 1000, 3, null, false);

        assertTrue(html.contains("Maintenant, en ligne"));
        assertTrue(html.contains("Le jour de l'atelier, à la fin"));
        assertTrue(html.contains("déduit du prix de votre bijou"));
        assertTrue(html.contains("3 places × Acompte 10 €"));
        assertTrue(html.contains("23 €"), "collier : 33 − 10");
        assertTrue(html.contains("13 €"), "bracelet : 23 − 10");
        assertTrue(html.contains("30 €"));
        assertFalse(html.contains("Carte cadeau</dt>"));
    }

    @Test
    void aSupplementIsNotDeducted() {
        String html = render(WorkshopBookingAmountKind.SUPPLEMENT, 500, 1, null, false);

        assertTrue(html.contains("1 place × Supplément 5 €"));
        assertTrue(html.contains("il n'est pas déduit"));
    }

    @Test
    void aCardThatCoversEverythingSaysThereIsNothingToPay() {
        String html = render(WorkshopBookingAmountKind.DEPOSIT, 1000, 3, card("33"), true);

        assertTrue(html.contains("Rien à payer maintenant"));
        assertTrue(html.contains("Il vous restera 3 € sur la carte."));
        assertTrue(html.contains("− 30 €"));
    }

    @Test
    void aRefusedCodeShowsItsReason() {
        String html = render(WorkshopBookingAmountKind.DEPOSIT, 1000, 1, null, true);

        assertTrue(html.contains("Ce code n&#39;est pas valable.") || html.contains("Ce code n'est pas valable.")
                || html.contains("Ce code n&apos;est pas valable."));
    }

}
