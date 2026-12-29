package me.noynto.eosa.application;

import me.noynto.eosa.shared.CollaboratorId;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;

import java.util.regex.Pattern;

public record UpdateStripeAccountOfCollaborator(
        CollaboratorProvider collaboratorProvider
) {

    private static final Pattern ACCOUNT_ID = Pattern.compile("acct_[A-Za-z0-9]+");

    public Result handle(Command command) {
        String accountId = command.stripeAccountId() == null || command.stripeAccountId().isBlank()
                ? null : command.stripeAccountId().strip();
        if (accountId != null && !ACCOUNT_ID.matcher(accountId).matches()) {
            throw new RuntimeException("L'identifiant d'un compte Stripe commence par « acct_ ».");
        }
        Collaborator collaborator = collaboratorProvider.read(command.collaboratorId())
                .orElseThrow(() -> new RuntimeException("Ce collaborateur n'existe pas."));
        if (!java.util.Objects.equals(accountId, collaborator.getStripeAccountId())) {
            // Le lien donné pour l'ancien compte ne doit pas ouvrir le nouveau.
            collaborator.setStripeSignupToken(null);
            collaborator.setStripeSignupExpiresAt(null);
        }
        collaborator.setStripeAccountId(accountId);
        return new Result(collaboratorProvider.write(collaborator));
    }

    public record Command(
            CollaboratorId collaboratorId,
            String stripeAccountId
    ) {
    }

    public record Result(
            Collaborator collaborator
    ) {
    }

}
