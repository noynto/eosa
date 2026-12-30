package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadCollaboratorEvents;
import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.shared.CollaboratorId;

import java.time.Clock;
import java.util.Map;

/** La page « Ses évènements » d'un collaborateur. */
public record GetAdminCollaboratorEventsHandler(ReadCollaboratorEvents readCollaboratorEvents, Clock clock) implements Handler {

    @Override
    public void handle(Context ctx) {
        var rows = readCollaboratorEvents.handle(
                new ReadCollaboratorEvents.Command(new CollaboratorId(ctx.pathParam("id")))).rows();
        var views = rows.stream().map(row -> {
            var event = row.event();
            String share = "";
            if (event.isPaidOut()) {
                share = EventJewelPrices.euros(event.getPayoutCents()) + " versés";
            } else if (event.getState() == EventState.CANCELLED) {
                share = "Annulé";
            } else if (event.hasActivity() && row.shareCents() > 0) {
                share = EventJewelPrices.euros(row.shareCents())
                        + (event.getEndsAt().isAfter(clock.instant()) ? " encaissés" : " à verser");
            }
            return Map.of(
                    "id", event.getId().value(),
                    "date", EventFormat.date(event.getStartsAt()),
                    "name", event.getEventName(),
                    "share", share,
                    "due", share.endsWith("à verser"));
        }).toList();
        ctx.render("admin/collaborator-events.mustache", Map.of("title", "Ses évènements", "collaboratorId", ctx.pathParam("id"), "events", views, "hasEvents", !views.isEmpty()));
    }

}
