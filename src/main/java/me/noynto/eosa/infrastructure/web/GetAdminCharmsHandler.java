package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.HashMap;
import java.util.Map;
import me.noynto.eosa.application.ReadCharms;

public record GetAdminCharmsHandler(ReadCharms readCharms) implements Handler {

    @Override
    public void handle(Context ctx) {
        var rows = readCharms.handle().charms().stream().map(charm -> {
            Map<String, Object> row = new HashMap<>();
            row.put("id", charm.getId().value());
            row.put("name", charm.getName());
            row.put("price", PriceFormat.price(charm.getPrice()));
            row.put("imageId", charm.getImageId() == null ? null : charm.getImageId().value());
            return row;
        }).toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Breloques");
        model.put("charms", rows);
        model.put("hasItems", !rows.isEmpty());
        ctx.render("admin/charms.mustache", model);
    }

}
