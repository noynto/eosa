package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadStripeAccountOfCollaborator;
import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.shared.CollaboratorId;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

/** Fragment : ce que Stripe dit du compte saisi pour un lieu. */
public record GetAdminStripeAccountOfCollaboratorHandler(
        ReadStripeAccountOfCollaborator readStripeAccountOfCollaborator,
        String publicBaseUrl,
        Clock clock
) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var result = readStripeAccountOfCollaborator.handle(
                    new ReadStripeAccountOfCollaborator.Command(new CollaboratorId(ctx.pathParam("id"))));
            var account = result.account();
            var collaborator = result.collaborator();
            boolean ready = account.map(a -> a.transfersActive() && a.payoutsEnabled()).orElse(false);
            String signupUrl = !collaborator.hasValidSignupLink(clock.instant()) ? ""
                    : publicBaseUrl + "/collaborators/signup/" + collaborator.getStripeSignupToken();
            Map<String, Object> model = new HashMap<>();
            model.put("collaboratorId", collaborator.getId().value());
            model.put("empty", !result.filled());
            model.put("unknown", result.filled() && account.isEmpty());
            model.put("ready", ready);
            model.put("noPayouts", account.map(a -> a.transfersActive() && !a.payoutsEnabled()).orElse(false));
            model.put("noTransfers", account.map(a -> !a.transfersActive()).orElse(false));
            model.put("invitable", !ready && signupUrl.isEmpty() && (!result.filled() || account.isPresent()));
            model.put("signupUrl", !ready ? signupUrl : "");
            model.put("signupExpiry", !ready && !signupUrl.isEmpty()
                    ? lowerFirst(EventFormat.date(collaborator.getStripeSignupExpiresAt())) : "");
            model.put("contactEmail", collaborator.getContactEmail() != null ? collaborator.getContactEmail() : "");
            model.put("mailto", collaborator.getContactEmail() == null ? "" : "mailto:" + collaborator.getContactEmail()
                    + "?subject=" + encode("Votre inscription pour recevoir votre part")
                    + "&body=" + encode("Bonjour,\n\nPour recevoir votre part des évènements collaboratifs EOSA, "
                    + "inscrivez-vous chez notre prestataire de paiement Stripe :\n" + signupUrl + "\n\nMerci !"));
            ctx.render("admin/collaborator-stripe-account.mustache", model);
        } catch (RuntimeException e) {
            InlineError.render(ctx, "Stripe ne répond pas : l'état du compte n'a pas pu être vérifié.");
        }
    }

    private static String lowerFirst(String value) {
        return Character.toLowerCase(value.charAt(0)) + value.substring(1);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

}
