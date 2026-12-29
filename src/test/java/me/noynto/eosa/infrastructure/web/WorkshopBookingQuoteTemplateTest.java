package me.noynto.eosa.infrastructure.web;

import com.github.mustachejava.DefaultMustacheFactory;
import me.noynto.eosa.application.QuoteWorkshopBooking;
import me.noynto.eosa.giftcard.GiftCard;
import me.noynto.eosa.giftcard.GiftCardMovement;
import me.noynto.eosa.giftcard.GiftCardMovementKind;
import me.noynto.eosa.giftcard.GiftCardState;
import me.noynto.eosa.service.WorkshopPricing;
import me.noynto.eosa.workshop.WorkshopSession;
import org.junit.jupiter.api.Test;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkshopBookingQuoteTemplateTest {

    private final Instant now = Instant.parse("2026-12-17T10:00:00Z");

    private String render(int activity, int unit, int seats, GiftCard card, boolean entered) {
        var session = new WorkshopSession();
        session.setId(new me.noynto.eosa.shared.WorkshopSessionId("s"));
        session.setBookingAmountCents(unit);
        if (activity > 0) {
            session.changeActivity("Yoga", null, activity);
        }
        var quote = WorkshopPricing.quote(unit, activity, seats, card, entered, now);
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
        String html = render(0, 1000, 3, null, false);

        assertTrue(html.contains("Maintenant, en ligne"));
        assertTrue(html.contains("Le jour même, par place"));
        assertTrue(html.contains("Acompte bijoux · 3 × 10 €"));
        assertTrue(html.contains("23 €"), "collier : 33 − 10");
        assertTrue(html.contains("13 €"), "bracelet : 23 − 10");
        assertTrue(html.contains("30 €"));
        assertFalse(html.contains("Carte cadeau</span>"));
        assertFalse(html.contains("Réservation Yoga"));
    }

    @Test
    void anActivityHasItsOwnLine() {
        String html = render(1500, 1000, 2, null, false);

        assertTrue(html.contains("Réservation Yoga · 2 × 15 €"));
        assertTrue(html.contains("50 €"));
    }

    @Test
    void aCardThatCoversEverythingSaysThereIsNothingToPay() {
        String html = render(0, 1000, 3, card("33"), true);

        assertTrue(html.contains("Réserver avec ma carte cadeau") || html.contains("aucun paiement par carte bancaire"));
        assertTrue(html.contains("Il vous restera 3 € sur la carte."));
        assertTrue(html.contains("− 30 €"));
    }

    @Test
    void aRefusedCodeShowsItsReason() {
        String html = render(0, 1000, 1, null, true);

        assertTrue(html.contains("Ce code n&#39;est pas valable.") || html.contains("Ce code n'est pas valable.")
                || html.contains("Ce code n&apos;est pas valable."));
    }

}
