package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import me.noynto.eosa.application.ReadEvents;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.event.EventState;

/** Liste des évènements : à venir par défaut, ou passés ({@code when=past}), le plus récent d'abord. */
public record GetAdminEventsHandler(
        ReadEvents readEvents,
        Clock clock
) implements Handler {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM", Locale.FRENCH);
    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.FRENCH);
    private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH);

    @Override
    public void handle(Context ctx) {
        Instant now = clock.instant();
        boolean past = "past".equals(ctx.queryParam("when"));
        var overviews = readEvents.handle().overviews();
        var rows = (past ? overviews.reversed() : overviews).stream()
                .filter(overview -> overview.event().getEndsAt().isAfter(now) != past)
                .map(overview -> row(overview, past, now))
                .toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Évènements collaboratifs");
        model.put("events", rows);
        model.put("hasEvents", !rows.isEmpty());
        model.put("past", past);
        ctx.render("admin/events.mustache", model);
    }

    private static Map<String, Object> row(ReadEvents.Overview overview, boolean past, Instant now) {
        Event event = overview.event();
        var start = event.getStartsAt().atZone(Event.ZONE);
        boolean cancelled = event.getState() == EventState.CANCELLED;
        String weekday = WEEKDAY.format(start);
        int occupied = overview.occupiedPlaces();

        String places;
        if (past) {
            places = occupied + (occupied > 1 ? " personnes" : " personne");
        } else if (event.isBookedElsewhere()) {
            places = "Inscriptions sur le site du collaborateur";
        } else if (!cancelled && now.isBefore(event.getBookingOpensAt())) {
            places = "Réservations dès le " + SHORT_DAY.format(event.getBookingOpensAt().atZone(Event.ZONE));
        } else {
            places = occupied + (occupied > 1 ? " places sur " : " place sur ") + event.getCapacity()
                    + (overview.waitlistCount() > 0 ? " · " + overview.waitlistCount() + " en attente" : "");
        }

        Map<String, Object> row = new HashMap<>();
        row.put("id", event.getId().value());
        row.put("day", start.getDayOfMonth());
        row.put("month", MONTH.format(start));
        row.put("collaboratorName", overview.collaborator().getName());
        row.put("time", Character.toUpperCase(weekday.charAt(0)) + weekday.substring(1) + " · " + EventFormat.timeRange(event));
        row.put("places", places);
        row.put("due", overview.dueCents() > 0 ? "Part à verser : " + EventJewelPrices.euros(overview.dueCents()) : null);
        row.put("cancelled", cancelled);
        row.put("full", !past && !cancelled && !event.isBookedElsewhere() && occupied >= event.getCapacity());
        return row;
    }

}
