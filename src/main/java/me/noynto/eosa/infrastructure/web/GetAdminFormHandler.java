package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.Map;

/** Une page de l'administration sans donnée à lire : les formulaires de création. */
public record GetAdminFormHandler(String template, String title) implements Handler {

    @Override
    public void handle(Context ctx) {
        ctx.render(template, Map.of("title", title));
    }

}
