package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadEvent;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventState;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Page d'une session pour l'administration : résumé, modification et annulation. Les réservations, la liste
 * d'attente et les lieux proposés se chargent à part (voir {@link GetAdminEventBookingsHandler},
 * {@link GetAdminEventWaitlistHandler} et {@link GetAdminCollaboratorOptionsHandler}).
 */
public record GetAdminEventHandler(
        ReadEvent readEvent,
        Clock clock
) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadEvent.Result eventResult;
        try {
            eventResult = readEvent.handle(new ReadEvent.Command(new EventId(ctx.pathParam("id"))));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        Instant now = clock.instant();
        var event = eventResult.event();
        var collaborator = eventResult.collaborator();
        boolean cancelled = event.getState() == EventState.CANCELLED;
        boolean editable = !cancelled && event.getStartsAt().isAfter(now);

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Évènement du " + EventFormat.date(event.getStartsAt()));
        model.put("eventId", event.getId().value());
        model.put("date", EventFormat.date(event.getStartsAt()));
        model.put("timeRange", EventFormat.timeRange(event));
        model.put("collaboratorId", collaborator.getId().value());
        model.put("collaboratorName", collaborator.getName());
        model.put("collaboratorAddress", collaborator.getAddress() + ", " + collaborator.getPostalCode() + " " + collaborator.getCity());
        model.put("dateInput", EventFormat.dateInput(event.getStartsAt()));
        model.put("timeInput", EventFormat.timeInput(event.getStartsAt()));
        model.put("durationMinutes", event.getDurationMinutes());
        model.put("capacity", event.getCapacity());
        model.put("bookingAmount", EventFormat.centsInput(event.getBookingAmountCents()));
        model.put("activityName", event.hasActivity() ? event.getActivityName() : "");
        model.put("activityDescription", event.getActivityDescription() != null ? event.getActivityDescription() : "");
        model.put("activityAmount", EventFormat.centsInput(event.getActivityAmountCents()));
        model.put("cancellationHours", event.getCancellationHours());
        model.put("occupiedPlaces", eventResult.occupiedPlaces());
        model.put("hasBookings", eventResult.occupiedPlaces() > 0);
        model.put("bookingOpensAt", EventFormat.date(event.getBookingOpensAt())
                + " à " + EventFormat.time(event.getBookingOpensAt()));
        model.put("status", EventFormat.status(event, eventResult.occupiedPlaces(), now));
        model.put("externalBookingUrl", event.getExternalBookingUrl() != null ? event.getExternalBookingUrl() : "");
        model.put("cancelled", cancelled);
        model.put("editable", editable);
        ctx.render("admin/event.mustache", model);
    }

}
