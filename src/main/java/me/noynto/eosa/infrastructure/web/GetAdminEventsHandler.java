package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadEvents;
import me.noynto.eosa.event.EventState;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Liste des sessions pour l'administration. Le formulaire de création, qui a besoin des lieux, se charge à la
 * demande (voir {@link GetAdminEventFormHandler}).
 */
public record GetAdminEventsHandler(
        ReadEvents readEvents,
        Clock clock
) implements Handler {

    @Override
    public void handle(Context ctx) {
        Instant now = clock.instant();
        var overviews = readEvents.handle().overviews();

        // À venir : par date croissante ; passées : la plus récente d'abord.
        List<Map<String, Object>> upcoming = overviews.stream()
                .filter(overview -> overview.event().getEndsAt().isAfter(now))
                .map(overview -> rowOf(overview, now))
                .toList();
        List<Map<String, Object>> past = overviews.reversed().stream()
                .filter(overview -> !overview.event().getEndsAt().isAfter(now))
                .map(overview -> rowOf(overview, now))
                .toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Eosa — Évènements collaboratifs");
        model.put("upcomingEvents", upcoming);
        model.put("hasUpcomingSessions", !upcoming.isEmpty());
        model.put("pastEvents", past);
        model.put("hasPastSessions", !past.isEmpty());
        ctx.render("admin/events.mustache", model);
    }

    private static Map<String, Object> rowOf(ReadEvents.Overview overview, Instant now) {
        var event = overview.event();
        Map<String, Object> row = new HashMap<>();
        row.put("id", event.getId().value());
        row.put("date", EventFormat.date(event.getStartsAt()));
        row.put("timeRange", EventFormat.timeRange(event));
        row.put("collaboratorName", overview.collaborator().getName());
        row.put("collaboratorCity", overview.collaborator().getCity());
        row.put("occupiedPlaces", overview.occupiedPlaces());
        row.put("capacity", event.getCapacity());
        row.put("hasWaitlist", overview.waitlistCount() > 0);
        row.put("waitlistCount", overview.waitlistCount());
        row.put("status", EventFormat.status(event, overview.occupiedPlaces(), now));
        row.put("cancelled", event.getState() == EventState.CANCELLED);
        return row;
    }

}
