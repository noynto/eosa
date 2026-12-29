package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadStripeAccountOfCollaborator;
import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.shared.CollaboratorId;

import java.util.Map;

/** Fragment : ce que Stripe dit du compte saisi pour un lieu. */
public record GetAdminStripeAccountOfCollaboratorHandler(
        ReadStripeAccountOfCollaborator readStripeAccountOfCollaborator
) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var result = readStripeAccountOfCollaborator.handle(
                    new ReadStripeAccountOfCollaborator.Command(new CollaboratorId(ctx.pathParam("id"))));
            var account = result.account();
            ctx.render("admin/collaborator-stripe-account.mustache", Map.of(
                    "empty", !result.filled(),
                    "unknown", result.filled() && account.isEmpty(),
                    "ready", account.map(a -> a.transfersActive() && a.payoutsEnabled()).orElse(false),
                    "noPayouts", account.map(a -> a.transfersActive() && !a.payoutsEnabled()).orElse(false),
                    "noTransfers", account.map(a -> !a.transfersActive()).orElse(false)
            ));
        } catch (RuntimeException e) {
            InlineError.render(ctx, "Stripe ne répond pas : l'état du compte n'a pas pu être vérifié.");
        }
    }

}
