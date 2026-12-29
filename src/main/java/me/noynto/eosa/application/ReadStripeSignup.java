package me.noynto.eosa.application;

import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.checkout.ConnectedAccountProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

/** Ce que voit le collaborateur qui ouvre son lien d'inscription. */
public record ReadStripeSignup(
        CollaboratorProvider collaboratorProvider,
        ConnectedAccountProvider connectedAccountProvider
) {

    public Result handle(Command command) {
        Collaborator collaborator = collaboratorProvider.readIds(command.token()).findFirst()
                .flatMap(collaboratorProvider::read)
                .filter(found -> found.getStripeAccountId() != null)
                .orElseThrow(() -> new RuntimeException("Ce lien n'est plus valable."));
        ConnectedAccount account = connectedAccountProvider.read(collaborator.getStripeAccountId())
                .orElseThrow(() -> new RuntimeException("Ce lien n'est plus valable."));
        return new Result(collaborator, account);
    }

    public record Command(
            String token
    ) {
    }

    public record Result(
            Collaborator collaborator,
            ConnectedAccount account
    ) {
    }

}
