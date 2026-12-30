package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.HashMap;
import java.util.Map;
import me.noynto.eosa.application.ReadMetalColor;
import me.noynto.eosa.shared.MetalColorId;

public record GetAdminMetalColorHandler(ReadMetalColor readMetalColor) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var metalColor = readMetalColor.handle(new ReadMetalColor.Command(new MetalColorId(ctx.pathParam("id")))).metalColor();
            Map<String, Object> model = new HashMap<>();
            model.put("title", metalColor.getName());
            model.put("id", metalColor.getId().value());
            model.put("name", metalColor.getName());
            model.put("imageId", metalColor.getImageId() == null ? null : metalColor.getImageId().value());
            ctx.render("admin/metal-color.mustache", model);
        } catch (RuntimeException e) {
            ctx.status(404);
        }
    }

}
