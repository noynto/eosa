package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.HashMap;
import java.util.Map;
import me.noynto.eosa.application.ReadMetalColors;

public record GetAdminMetalColorsHandler(ReadMetalColors readMetalColors) implements Handler {

    @Override
    public void handle(Context ctx) {
        var rows = readMetalColors.handle().metalColors().stream().map(metalColor -> {
            Map<String, Object> row = new HashMap<>();
            row.put("id", metalColor.getId().value());
            row.put("name", metalColor.getName());
            row.put("imageId", metalColor.getImageId() == null ? null : metalColor.getImageId().value());
            return row;
        }).toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Couleurs de métal");
        model.put("metalColors", rows);
        model.put("hasItems", !rows.isEmpty());
        ctx.render("admin/metal-colors.mustache", model);
    }

}
