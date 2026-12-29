package me.noynto.eosa.application;

import me.noynto.eosa.checkout.AccountSignupLink;
import me.noynto.eosa.checkout.AccountSignupLinkProvider;
import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.checkout.ConnectedAccountProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.InvalidSignupLinkException;

import java.time.Clock;

/**
 * Ouvre l'inscription chez Stripe depuis le lien du collaborateur. Refusé quand le compte n'a plus rien à fournir :
 * le lien EOSA ne permet pas de revenir modifier un compte complet.
 */
public record StartStripeSignup(
        CollaboratorProvider collaboratorProvider,
        ConnectedAccountProvider connectedAccountProvider,
        AccountSignupLinkProvider accountSignupLinkProvider,
        Clock clock
) {

    public Result handle(Command command) {
        Collaborator collaborator = collaboratorProvider.readIds(command.token()).findFirst()
                .flatMap(collaboratorProvider::read)
                .filter(found -> found.getStripeAccountId() != null && found.hasValidSignupLink(clock.instant()))
                .orElseThrow(InvalidSignupLinkException::new);
        ConnectedAccount account = connectedAccountProvider.read(collaborator.getStripeAccountId())
                .orElseThrow(InvalidSignupLinkException::new);
        if (!account.informationDue() && account.transfersActive()) {
            throw new RuntimeException("Votre inscription est déjà terminée.");
        }
        return new Result(accountSignupLinkProvider.write(
                new AccountSignupLink(account.id(), command.returnUrl(), null)).url());
    }

    public record Command(
            String token,
            String returnUrl
    ) {
    }

    public record Result(
            String url
    ) {
    }

}
