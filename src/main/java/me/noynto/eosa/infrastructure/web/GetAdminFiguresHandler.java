package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;

import java.util.Map;

/** Page « Chiffres » : le mois, les offres et le catalogue se chargent par htmx. */
public record GetAdminFiguresHandler() implements Handler {

    @Override
    public void handle(Context ctx) {
        ctx.render("admin/figures.mustache", Map.of("title", "Eosa — Chiffres"));
    }

}
