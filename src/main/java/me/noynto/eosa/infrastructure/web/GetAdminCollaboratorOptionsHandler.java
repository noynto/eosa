package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadCollaborators;

import java.util.HashMap;
import java.util.Map;

/**
 * Fragment de la page d'une session pour l'administration : les lieux proposés par la liste de choix du lieu,
 * c'est-à-dire les lieux actifs, plus le lieu actuel de la session même s'il a été archivé depuis
 * (paramètre {@code selected}).
 */
public record GetAdminCollaboratorOptionsHandler(ReadCollaborators readCollaborators) implements Handler {

    @Override
    public void handle(Context ctx) {
        String selected = ctx.queryParam("selected");
        var options = readCollaborators.handle().collaborators().stream()
                .filter(collaborator -> !collaborator.isArchived() || collaborator.getId().value().equals(selected))
                .map(collaborator -> {
                    Map<String, Object> option = new HashMap<>();
                    option.put("id", collaborator.getId().value());
                    option.put("name", collaborator.getName());
                    option.put("city", collaborator.getCity());
                    option.put("selected", collaborator.getId().value().equals(selected));
                    return option;
                })
                .toList();
        ctx.render("admin/partials/collaborator-options.mustache", Map.of("collaborators", options));
    }

}
