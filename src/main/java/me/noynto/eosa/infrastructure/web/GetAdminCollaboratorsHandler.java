package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.util.HashMap;
import java.util.Map;
import me.noynto.eosa.application.ReadCollaborators;

public record GetAdminCollaboratorsHandler(ReadCollaborators readCollaborators) implements Handler {

    @Override
    public void handle(Context ctx) {
        var rows = readCollaborators.handle().collaborators().stream().map(collaborator -> {
            Map<String, Object> row = new HashMap<>();
            row.put("id", collaborator.getId().value());
            row.put("name", collaborator.getName());
            row.put("city", collaborator.getCity());
            row.put("archived", collaborator.isArchived());
            row.put("unpaid", !collaborator.isArchived() && collaborator.getStripeAccountId() == null);
            row.put("imageId", collaborator.getImageId() == null ? null : collaborator.getImageId().value());
            return row;
        }).toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Collaborateurs");
        model.put("collaborators", rows);
        model.put("hasCollaborators", !rows.isEmpty());
        ctx.render("admin/collaborators.mustache", model);
    }

}
