package me.noynto.eosa.application;

import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.checkout.ConnectedAccountProvider;
import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import java.util.Optional;

public record ReadStripeAccountOfCollaborator(
        CollaboratorProvider collaboratorProvider,
        ConnectedAccountProvider connectedAccountProvider
) {

    public Result handle(Command command) {
        Collaborator collaborator = collaboratorProvider.read(command.collaboratorId())
                .orElseThrow(() -> new RuntimeException("Ce collaborateur n'existe pas."));
        if (collaborator.getStripeAccountId() == null) {
            return new Result(collaborator, false, Optional.empty());
        }
        return new Result(collaborator, true, connectedAccountProvider.read(collaborator.getStripeAccountId()));
    }

    public record Command(
            CollaboratorId collaboratorId
    ) {
    }

    /** @param account vide si aucun compte n'est saisi, ou si Stripe ne le reconnaît pas */
    public record Result(
            Collaborator collaborator,
            boolean filled,
            Optional<ConnectedAccount> account
    ) {
    }

}
