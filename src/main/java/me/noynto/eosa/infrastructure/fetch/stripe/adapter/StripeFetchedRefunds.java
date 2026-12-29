package me.noynto.eosa.infrastructure.fetch.stripe.adapter;

import me.noynto.eosa.checkout.Refund;
import me.noynto.eosa.checkout.RefundProvider;
import me.noynto.eosa.infrastructure.fetch.stripe.config.StripeHttpClient;
import me.noynto.eosa.infrastructure.fetch.stripe.resource.StripeCheckoutSessionResource;

public record StripeFetchedRefunds(
        StripeCheckoutSessionResource checkoutSessionResource
) implements RefundProvider {

    @Override
    public Refund write(Refund refund) {
        try {
            var session = checkoutSessionResource.retrieveSession(refund.getCheckoutSessionId());
            if (session == null || session.paymentIntent() == null) {
                throw new IllegalStateException("La session " + refund.getCheckoutSessionId() + " n'a pas de paiement à rembourser.");
            }
            var response = checkoutSessionResource.refund(session.paymentIntent(),
                    StripeHttpClient.toStripeAmount(refund.getAmount()), refund.getIdempotencyKey());
            refund.setId(response.id());
            return refund;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Erreur lors du remboursement Stripe.", e);
        }
    }

}
