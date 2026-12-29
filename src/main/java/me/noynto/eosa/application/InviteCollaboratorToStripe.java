package me.noynto.eosa.application;

import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.checkout.ConnectedAccountProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.shared.CollaboratorId;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;

/**
 * Prépare l'inscription d'un collaborateur chez Stripe : crée son compte connecté s'il n'en a pas, et le jeton du
 * lien qu'on lui transmet.
 */
public record InviteCollaboratorToStripe(
        CollaboratorProvider collaboratorProvider,
        ConnectedAccountProvider connectedAccountProvider,
        Clock clock
) {

    private static final SecureRandom RANDOM = new SecureRandom();

    public Result handle(Command command) {
        Collaborator collaborator = collaboratorProvider.read(command.collaboratorId())
                .orElseThrow(() -> new RuntimeException("Ce collaborateur n'existe pas."));
        if (collaborator.getStripeAccountId() == null) {
            if (collaborator.getContactEmail() == null) {
                throw new RuntimeException("Renseignez d'abord l'e-mail du contact : Stripe le demande.");
            }
            // Deux demandes dans la même minute (double clic) ne créent qu'un compte.
            String key = "collaborator-account-" + collaborator.getId().value() + "-" + clock.instant().getEpochSecond() / 60;
            ConnectedAccount account = connectedAccountProvider.write(
                    new ConnectedAccount(null, collaborator.getName(), collaborator.getContactEmail(), false, false, true, key));
            collaborator.setStripeAccountId(account.id());
        }
        if (collaborator.getStripeSignupToken() == null) {
            byte[] token = new byte[32];
            RANDOM.nextBytes(token);
            collaborator.setStripeSignupToken(Base64.getUrlEncoder().withoutPadding().encodeToString(token));
        }
        return new Result(collaboratorProvider.write(collaborator));
    }

    public record Command(
            CollaboratorId collaboratorId
    ) {
    }

    public record Result(
            Collaborator collaborator
    ) {
    }

}
