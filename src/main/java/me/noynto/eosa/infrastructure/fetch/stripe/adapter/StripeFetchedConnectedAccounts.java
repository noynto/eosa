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
    public ConnectedAccount write(ConnectedAccount account) {
        try {
            var created = connectResource.createAccount(account.name(), account.email(), account.idempotencyKey());
            // La réponse de la v2 n'a pas la forme lue ensuite : seul l'identifiant est repris.
            return new ConnectedAccount(created.id(), account.name(), account.email(), false, false, true, null);
        } catch (StripeRefusedException e) {
            throw new RuntimeException("Stripe a refusé de créer le compte : " + e.stripeMessage(), e);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Stripe ne répond pas.", e);
        }
    }

    private static ConnectedAccount toConnectedAccount(StripeConnectResource.AccountResponse account) {
        return new ConnectedAccount(account.id(), null, account.email(),
                account.capabilities() != null && "active".equals(account.capabilities().transfers()),
                account.payoutsEnabled(),
                account.requirements() != null && account.requirements().currentlyDue() != null
                        && !account.requirements().currentlyDue().isEmpty(),
                null);
    }

    @Override
    public Optional<ConnectedAccount> read(String accountId) {
        try {
            var account = connectResource.retrieveAccount(accountId);
            return Optional.of(toConnectedAccount(account));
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
