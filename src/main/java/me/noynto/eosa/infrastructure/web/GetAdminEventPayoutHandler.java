package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadEventPayout;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.event.EventState;

import java.util.HashMap;
import java.util.Map;

/** La page « Part du collaborateur » d'un évènement avec activité. */
public record GetAdminEventPayoutHandler(ReadEventPayout readEventPayout) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadEventPayout.Result result;
        try {
            result = readEventPayout.handle(new ReadEventPayout.Command(new EventId(ctx.pathParam("id"))));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        var event = result.event();
        if (!event.hasActivity() || event.getState() == EventState.CANCELLED) {
            ctx.status(404);
            return;
        }
        boolean paidOut = event.isPaidOut();
        boolean due = !paidOut && result.amountCents() > 0;
        boolean hasAccount = result.collaborator().getStripeAccountId() != null;
        Map<String, Object> model = new HashMap<>();
        model.put("eventId", event.getId().value());
        model.put("title", "Part du collaborateur");
        model.put("collaboratorId", result.collaborator().getId().value());
        model.put("collaboratorName", result.collaborator().getName());
        model.put("activityName", event.getActivityName());
        model.put("amount", EventJewelPrices.euros(paidOut ? event.getPayoutCents() : result.amountCents()));
        model.put("paidOut", paidOut);
        if (paidOut) {
            String date = EventFormat.date(event.getPaidOutAt());
                model.put("paidOutDate", Character.toLowerCase(date.charAt(0)) + date.substring(1));
            model.put("transferId", event.getPayoutTransferId());
        }
        model.put("nothing", !paidOut && result.amountCents() <= 0);
        model.put("tooEarly", due && !result.ended());
        model.put("missingAccount", due && !hasAccount);
        model.put("stripeUnavailable", due && result.stripeUnavailable());
        model.put("accountNotReady",
                due && result.ended() && hasAccount && !result.stripeUnavailable() && !result.accountReady());
        model.put("payable", due && result.ended() && result.accountReady());
        ctx.render("admin/event-payout.mustache", model);
    }

}
