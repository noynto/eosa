package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.QuoteEventBooking;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventJewelPrices;

import java.util.HashMap;
import java.util.Map;

/**
 * Récapitulatif d'une réservation, rechargé par htmx quand la personne change le nombre de places ou saisit une
 * carte cadeau. Les essais de code sont limités par adresse IP ; un devis sans code n'est pas limité.
 */
public record GetEventBookingQuoteHandler(
        QuoteEventBooking quoteEventBooking,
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
        QuoteEventBooking.Result result;
        try {
            result = quoteEventBooking.handle(new QuoteEventBooking.Command(
                    new EventId(ctx.pathParam("id")),
                    EventFormat.parseInteger(ctx.queryParam("seats")),
                    code
            ));
        } catch (RuntimeException e) {
            error(ctx, e.getMessage());
            return;
        }
        ctx.render("partials/event-booking-quote.mustache", model(result));
    }

    private static void error(Context ctx, String message) {
        ctx.render("partials/event-quote-error.mustache", Map.of("message", message));
    }

    /** Le modèle du récapitulatif : tous les textes sont prêts, le gabarit n'a aucune logique. */
    static Map<String, Object> model(QuoteEventBooking.Result result) {
        var quote = result.quote();
        var event = result.event();
        Map<String, Object> model = new HashMap<>();
        model.put("eventId", event.getId().value());
        model.put("seats", quote.seats());
        model.put("seatsLabel", quote.seats() + (quote.seats() > 1 ? " places" : " place"));
        model.put("unit", EventJewelPrices.euros(quote.depositCents()));
        model.put("depositTotal", EventJewelPrices.euros(quote.seats() * quote.depositCents()));
        model.put("hasActivity", quote.activityCents() > 0);
        model.put("activityName", event.hasActivity() ? event.getActivityName() : "");
        model.put("activityUnit", EventJewelPrices.euros(quote.activityCents()));
        model.put("activityTotal", EventJewelPrices.euros(quote.seats() * quote.activityCents()));
        model.put("total", EventJewelPrices.euros(quote.totalCents()));
        // Le bouton et la phrase sous le formulaire suivent le montant : payer chez Stripe, ou confirmer sans paiement.
        model.put("submitLabel", quote.coveredByGiftCard() ? "Confirmer ma réservation"
                : "Payer " + EventJewelPrices.euros(quote.payNowCents()));
        model.put("coveredByGiftCard", quote.coveredByGiftCard());
        model.put("hasGiftCard", quote.hasGiftCard());
        model.put("giftCardAmount", EventJewelPrices.euros(quote.giftCardCents()));
        model.put("giftCardLeft", quote.giftCardBalanceLeftCents() == null ? ""
                : EventJewelPrices.euros(quote.giftCardBalanceLeftCents()));
        model.put("hasGiftCardLeft", quote.giftCardBalanceLeftCents() != null && quote.giftCardBalanceLeftCents() > 0);
        model.put("hasRefusal", quote.giftCardRefusal() != null);
        model.put("giftCardRefusal", quote.giftCardRefusal() == null ? "" : quote.giftCardRefusal());
        model.put("payNow", EventJewelPrices.euros(quote.payNowCents()));
        model.put("nothingToPay", quote.coveredByGiftCard());
        model.put("necklacePrice", EventJewelPrices.euros(EventJewelPrices.NECKLACE_CENTS));
        model.put("braceletPrice", EventJewelPrices.euros(EventJewelPrices.BRACELET_CENTS));
        model.put("necklaceOnSite", EventJewelPrices.euros(quote.necklaceOnSiteCents()));
        model.put("braceletOnSite", EventJewelPrices.euros(quote.braceletOnSiteCents()));
        model.put("maxSeats", result.maxSeats());
        return model;
    }

}
