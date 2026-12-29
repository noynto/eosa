package me.noynto.eosa.infrastructure.fetch.stripe.adapter;

import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.checkout.ConnectedAccountProvider;
import me.noynto.eosa.infrastructure.fetch.stripe.config.StripeRefusedException;
import me.noynto.eosa.infrastructure.fetch.stripe.resource.StripeConnectResource;

import java.util.Optional;

public record StripeFetchedConnectedAccounts(
        StripeConnectResource connectResource
) implements ConnectedAccountProvider {

    @Override
    public Optional<ConnectedAccount> read(String accountId) {
        try {
            var account = connectResource.retrieveAccount(accountId);
            return Optional.of(new ConnectedAccount(account.id(),
                    account.capabilities() != null && "active".equals(account.capabilities().transfers()),
                    account.payoutsEnabled()));
        } catch (StripeRefusedException e) {
            // Compte inconnu, ou qui n'est pas relié à EOSA.
            if (e.statusCode() == 403 || e.statusCode() == 404) {
                return Optional.empty();
            }
            throw new RuntimeException("Stripe n'a pas pu lire le compte.", e);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Stripe ne répond pas.", e);
        }
    }

}
