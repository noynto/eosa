package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.UpdateStripeAccountOfWorkshopVenue;
import me.noynto.eosa.shared.WorkshopVenueId;

public record UpdateStripeAccountOfWorkshopVenueHandler(
        UpdateStripeAccountOfWorkshopVenue updateStripeAccountOfWorkshopVenue
) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            updateStripeAccountOfWorkshopVenue.handle(new UpdateStripeAccountOfWorkshopVenue.Command(
                    new WorkshopVenueId(ctx.pathParam("id")), ctx.formParam("stripeAccountId")));
            // L'état du compte, sous le formulaire, se relit.
            ctx.header("HX-Trigger", "stripe-account-changed");
            ctx.html("<span class=\"text-success text-xs\">Sauvegardé</span>");
        } catch (RuntimeException e) {
            InlineError.render(ctx, e);
        }
    }

}
