package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadUpcomingEventIds;

import java.util.Map;

/**
 * Fragment de la page d'accueil : la section des prochains ateliers, dont chaque carte se charge ensuite d'elle-même.
 * Sans session à venir, le fragment est vide et la section n'apparaît pas.
 */
public record GetUpcomingEventsHandler(ReadUpcomingEventIds readUpcomingEventIds) implements Handler {

    private static final int COUNT = 3;

    @Override
    public void handle(Context ctx) {
        var ids = readUpcomingEventIds.handle(new ReadUpcomingEventIds.Query(COUNT)).eventIds();
        ctx.render("partials/upcoming-events.mustache", Map.of(
                "hasUpcomingSessions", !ids.isEmpty(),
                "upcomingEvents", ids.stream().map(id -> Map.of("id", id.value())).toList()
        ));
    }

}
