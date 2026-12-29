package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadDashboardEvents;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Bloc « Prochains ateliers » du tableau de bord. */
public record GetAdminDashboardEventsHandler(
        ReadDashboardEvents readDashboardEvents,
        Clock clock
) implements Handler {

    @Override
    public void handle(Context ctx) {
        Instant now = clock.instant();
        List<Map<String, Object>> rows = readDashboardEvents.handle().overviews().stream().map(overview -> {
            var event = overview.event();
            int capacity = event.getCapacity();
            boolean notOpenYet = now.isBefore(event.getBookingOpensAt());
            boolean full = !notOpenYet && overview.occupiedPlaces() >= capacity;
            Map<String, Object> row = new HashMap<>();
            row.put("id", event.getId().value());
            row.put("date", DashboardFormat.capitalizedDay(event.getStartsAt()));
            row.put("timeRange", EventFormat.timeRange(event));
            row.put("collaborator", overview.collaborator().getName() + ", " + overview.collaborator().getCity());
            row.put("percent", capacity == 0 ? 0 : Math.min(100, overview.occupiedPlaces() * 100 / capacity));
            row.put("ariaLabel", overview.occupiedPlaces() + " places sur " + capacity + " réservées");
            row.put("status", event.isBookedElsewhere() ? "Inscriptions sur le site du lieu"
                    : notOpenYet
                    ? "Ouvre le " + DashboardFormat.shortDay(event.getBookingOpensAt())
                    : full ? "Complet" + (overview.waitlistCount() > 0 ? " · " + overview.waitlistCount() + " en attente" : "")
                    : overview.occupiedPlaces() + " / " + capacity + " places");
            return row;
        }).toList();

        Map<String, Object> model = new HashMap<>();
        model.put("events", rows);
        model.put("hasEvents", !rows.isEmpty());
        ctx.render("admin/dashboard/events.mustache", model);
    }

}
