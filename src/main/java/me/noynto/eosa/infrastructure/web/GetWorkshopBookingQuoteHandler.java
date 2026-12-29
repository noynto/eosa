package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.QuoteWorkshopBooking;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopJewelPrices;

import java.util.HashMap;
import java.util.Map;

/**
 * Récapitulatif d'une réservation, rechargé par htmx quand la personne change le nombre de places ou saisit une
 * carte cadeau. Les essais de code sont limités par adresse IP ; un devis sans code n'est pas limité.
 */
public record GetWorkshopBookingQuoteHandler(
        QuoteWorkshopBooking quoteWorkshopBooking,
        RequestRateLimiter giftCardRateLimiter
) implements Handler {

    @Override
    public void handle(Context ctx) {
        String code = ctx.queryParam("giftCard");
        boolean codeEntered = code != null && !code.isBlank();
        if (codeEntered && !giftCardRateLimiter.tryAcquire(RequestRateLimiter.clientOf(ctx))) {
            error(ctx, "Trop d'essais depuis votre connexion. Réessayez dans une heure.");
            return;
        }
        QuoteWorkshopBooking.Result result;
        try {
            result = quoteWorkshopBooking.handle(new QuoteWorkshopBooking.Command(
                    new WorkshopSessionId(ctx.pathParam("id")),
                    WorkshopSessionFormat.parseInteger(ctx.queryParam("seats")),
                    code
            ));
        } catch (RuntimeException e) {
            error(ctx, e.getMessage());
            return;
        }
        ctx.render("partials/workshop-booking-quote.mustache", model(result));
    }

    private static void error(Context ctx, String message) {
        ctx.render("partials/workshop-quote-error.mustache", Map.of("message", message));
    }

    /** Le modèle du récapitulatif : tous les textes sont prêts, le gabarit n'a aucune logique. */
    static Map<String, Object> model(QuoteWorkshopBooking.Result result) {
        var quote = result.quote();
        var session = result.session();
        Map<String, Object> model = new HashMap<>();
        model.put("sessionId", session.getId().value());
        model.put("seats", quote.seats());
        model.put("seatsLabel", quote.seats() + (quote.seats() > 1 ? " places" : " place"));
        model.put("unit", WorkshopJewelPrices.euros(quote.depositCents()));
        model.put("depositTotal", WorkshopJewelPrices.euros(quote.seats() * quote.depositCents()));
        model.put("hasActivity", quote.activityCents() > 0);
        model.put("activityName", session.hasActivity() ? session.getActivityName() : "");
        model.put("activityUnit", WorkshopJewelPrices.euros(quote.activityCents()));
        model.put("activityTotal", WorkshopJewelPrices.euros(quote.seats() * quote.activityCents()));
        model.put("total", WorkshopJewelPrices.euros(quote.totalCents()));
        // Le bouton et la phrase sous le formulaire suivent le montant : payer chez Stripe, ou confirmer sans paiement.
        model.put("submitLabel", quote.coveredByGiftCard() ? "Confirmer ma réservation"
                : "Payer " + WorkshopJewelPrices.euros(quote.payNowCents()));
        model.put("coveredByGiftCard", quote.coveredByGiftCard());
        model.put("hasGiftCard", quote.hasGiftCard());
        model.put("giftCardAmount", WorkshopJewelPrices.euros(quote.giftCardCents()));
        model.put("giftCardLeft", quote.giftCardBalanceLeftCents() == null ? ""
                : WorkshopJewelPrices.euros(quote.giftCardBalanceLeftCents()));
        model.put("hasGiftCardLeft", quote.giftCardBalanceLeftCents() != null && quote.giftCardBalanceLeftCents() > 0);
        model.put("hasRefusal", quote.giftCardRefusal() != null);
        model.put("giftCardRefusal", quote.giftCardRefusal() == null ? "" : quote.giftCardRefusal());
        model.put("payNow", WorkshopJewelPrices.euros(quote.payNowCents()));
        model.put("nothingToPay", quote.coveredByGiftCard());
        model.put("necklacePrice", WorkshopJewelPrices.euros(WorkshopJewelPrices.NECKLACE_CENTS));
        model.put("braceletPrice", WorkshopJewelPrices.euros(WorkshopJewelPrices.BRACELET_CENTS));
        model.put("necklaceOnSite", WorkshopJewelPrices.euros(quote.necklaceOnSiteCents()));
        model.put("braceletOnSite", WorkshopJewelPrices.euros(quote.braceletOnSiteCents()));
        model.put("maxSeats", result.maxSeats());
        return model;
    }

}
