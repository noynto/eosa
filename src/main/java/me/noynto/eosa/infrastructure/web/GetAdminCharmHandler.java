package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.HashMap;
import java.util.Map;
import me.noynto.eosa.application.ReadCharm;
import me.noynto.eosa.shared.CharmId;

public record GetAdminCharmHandler(ReadCharm readCharm) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var charm = readCharm.handle(new ReadCharm.Command(new CharmId(ctx.pathParam("id")))).charm();
            Map<String, Object> model = new HashMap<>();
            model.put("title", charm.getName());
            model.put("id", charm.getId().value());
            model.put("name", charm.getName());
            model.put("price", PriceFormat.price(charm.getPrice()));
            model.put("imageId", charm.getImageId() == null ? null : charm.getImageId().value());
            ctx.render("admin/charm.mustache", model);
        } catch (RuntimeException e) {
            ctx.status(404);
        }
    }

}
