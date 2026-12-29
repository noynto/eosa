package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadWorkshopPayout;
import me.noynto.eosa.shared.WorkshopSessionId;
import me.noynto.eosa.workshop.WorkshopJewelPrices;
import me.noynto.eosa.workshop.WorkshopSessionState;

import java.util.HashMap;
import java.util.Map;

/** Fragment : la section « Part du collaborateur » de la page d'un évènement ; vide s'il n'y a pas lieu. */
public record GetAdminWorkshopPayoutHandler(ReadWorkshopPayout readWorkshopPayout) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadWorkshopPayout.Result result;
        try {
            result = readWorkshopPayout.handle(new ReadWorkshopPayout.Command(new WorkshopSessionId(ctx.pathParam("id"))));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        var session = result.session();
        if (!session.hasActivity() || session.getState() == WorkshopSessionState.CANCELLED) {
            ctx.html("");
            return;
        }
        boolean paidOut = session.isPaidOut();
        boolean due = !paidOut && result.amountCents() > 0;
        boolean hasAccount = result.venue().getStripeAccountId() != null;
        Map<String, Object> model = new HashMap<>();
        model.put("workshopSessionId", session.getId().value());
        model.put("venueId", result.venue().getId().value());
        model.put("venueName", result.venue().getName());
        model.put("activityName", session.getActivityName());
        model.put("amount", WorkshopJewelPrices.euros(paidOut ? session.getPayoutCents() : result.amountCents()));
        model.put("paidOut", paidOut);
        if (paidOut) {
            String date = WorkshopSessionFormat.date(session.getPaidOutAt());
                model.put("paidOutDate", Character.toLowerCase(date.charAt(0)) + date.substring(1));
            model.put("transferId", session.getPayoutTransferId());
        }
        model.put("nothing", !paidOut && result.amountCents() <= 0);
        model.put("tooEarly", due && !result.ended());
        model.put("missingAccount", due && !hasAccount);
        model.put("stripeUnavailable", due && result.stripeUnavailable());
        model.put("accountNotReady",
                due && result.ended() && hasAccount && !result.stripeUnavailable() && !result.accountReady());
        model.put("payable", due && result.ended() && result.accountReady());
        ctx.render("admin/workshop-payout.mustache", model);
    }

}
