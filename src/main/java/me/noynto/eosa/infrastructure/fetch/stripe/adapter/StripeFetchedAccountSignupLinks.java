package me.noynto.eosa.infrastructure.fetch.stripe.adapter;

import me.noynto.eosa.checkout.AccountSignupLink;
import me.noynto.eosa.checkout.AccountSignupLinkProvider;
import me.noynto.eosa.infrastructure.fetch.stripe.resource.StripeConnectResource;

public record StripeFetchedAccountSignupLinks(
        StripeConnectResource connectResource
) implements AccountSignupLinkProvider {

    @Override
    public AccountSignupLink write(AccountSignupLink link) {
        try {
            return new AccountSignupLink(link.accountId(), link.returnUrl(),
                    connectResource.createAccountLink(link.accountId(), link.returnUrl()).url());
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Impossible d'ouvrir l'inscription chez Stripe.", e);
        }
    }

}
