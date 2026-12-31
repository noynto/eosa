package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.time.Clock;
import java.util.Map;
import me.noynto.eosa.application.ReadEvent;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.shared.EventId;

/** La page d'un seul réglage d'un évènement. Le formulaire renvoie tous les champs, les autres cachés. */
public record GetAdminEventEditHandler(ReadEvent readEvent, Clock clock) implements Handler {

    private static final Map<String, String> TITLES = Map.of(
            "collaborator", "Collaborateur", "date", "Date et horaire", "places", "Places et acompte",
            "activity", "Activité", "booking", "Réservations");

    @Override
    public void handle(Context ctx) {
        String section = ctx.pathParam("section");
        ReadEvent.Result result;
        try {
            result = readEvent.handle(new ReadEvent.Command(new EventId(ctx.pathParam("id"))));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        Event event = result.event();
        // Un évènement annulé ou commencé ne se modifie plus.
        if (!TITLES.containsKey(section) || event.getState() == EventState.CANCELLED || !event.getStartsAt().isAfter(clock.instant())) {
            ctx.status(404);
            return;
        }
        Map<String, Object> model = EventAdminModel.of(event, result.collaborator());
        model.put("title", TITLES.get(section) + " · " + model.get("day"));
        model.put("heading", TITLES.get(section));
        model.put("isCollaborator", section.equals("collaborator"));
        model.put("isDate", section.equals("date"));
        model.put("isPlaces", section.equals("places"));
        model.put("isActivity", section.equals("activity"));
        model.put("isBooking", section.equals("booking"));
        model.put("hasBookings", result.occupiedPlaces() > 0);
        ctx.render("admin/event-edit.mustache", model);
    }

}
