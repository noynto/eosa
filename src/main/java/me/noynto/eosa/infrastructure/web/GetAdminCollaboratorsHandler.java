package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadCollaborators;

import java.util.HashMap;
import java.util.Map;

public record GetAdminCollaboratorsHandler(ReadCollaborators readCollaborators) implements Handler {

    @Override
    public void handle(Context ctx) {
        var collaborators = readCollaborators.handle().collaborators();

        var rows = collaborators.stream().map(collaborator -> {
            boolean hasImage = collaborator.getImageId() != null;
            Map<String, Object> row = new HashMap<>();
            row.put("id", collaborator.getId().value());
            row.put("name", collaborator.getName());
            row.put("city", collaborator.getCity());
            row.put("defaultCapacity", collaborator.getDefaultCapacity());
            row.put("bookingAmountSummary", EventFormat.bookingAmountSummary(collaborator.getDefaultBookingAmountCents()));
            row.put("archived", collaborator.isArchived());
            row.put("hasImage", hasImage);
            row.put("imageId", hasImage ? collaborator.getImageId().value() : "");
            return row;
        }).toList();

        Map<String, Object> model = new HashMap<>();
        model.put("title", "Eosa — Lieux d'évènement");
        model.put("collaborators", rows);
        model.put("hasCollaborators", !rows.isEmpty());
        ctx.render("admin/collaborators.mustache", model);
    }

}
