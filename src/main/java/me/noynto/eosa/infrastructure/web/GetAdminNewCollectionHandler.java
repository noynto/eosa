package me.noynto.eosa.infrastructure.web;

import java.time.Clock;
import java.time.LocalDate;
import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.Map;
import me.noynto.eosa.service.BusinessTime;

public record GetAdminNewCollectionHandler(Clock clock) implements Handler {

    @Override
    public void handle(Context ctx) {
        ctx.render("admin/collection-new.mustache", Map.of(
                "title", "Nouvelle collection",
                "seasons", CollectionLabels.seasonOptions(null),
                "year", LocalDate.now(clock.withZone(BusinessTime.ZONE)).getYear()));
    }

}
