package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadCollaborator;
import me.noynto.eosa.shared.CollaboratorId;

import java.util.HashMap;
import java.util.Map;

public record GetAdminCollaboratorHandler(ReadCollaborator readCollaborator) implements Handler {

    @Override
    public void handle(Context ctx) {
        try {
            var collaborator = readCollaborator.handle(new ReadCollaborator.Command(new CollaboratorId(ctx.pathParam("id")))).collaborator();
            boolean hasImage = collaborator.getImageId() != null;
            Map<String, Object> model = new HashMap<>();
            model.put("title", collaborator.getName());
            model.put("collaboratorId", collaborator.getId().value());
            model.put("name", collaborator.getName());
            model.put("description", collaborator.getDescription() != null ? collaborator.getDescription() : "");
            model.put("address", collaborator.getAddress());
            model.put("postalCode", collaborator.getPostalCode());
            model.put("city", collaborator.getCity());
            model.put("linkUrl", collaborator.getLinkUrl() != null ? collaborator.getLinkUrl() : "");
            model.put("defaultCapacity", collaborator.getDefaultCapacity());
            model.put("defaultDurationMinutes", collaborator.getDefaultDurationMinutes());
            model.put("defaultBookingAmount", EventFormat.centsInput(collaborator.getDefaultBookingAmountCents()));
            model.put("stripeAccountId", collaborator.getStripeAccountId() != null ? collaborator.getStripeAccountId() : "");
            model.put("contactName", collaborator.getContactName() != null ? collaborator.getContactName() : "");
            model.put("contactEmail", collaborator.getContactEmail() != null ? collaborator.getContactEmail() : "");
            model.put("contactPhone", collaborator.getContactPhone() != null ? collaborator.getContactPhone() : "");
            model.put("archived", collaborator.isArchived());
            model.put("hasImage", hasImage);
            model.put("imageId", hasImage ? collaborator.getImageId().value() : "");
            ctx.render("admin/collaborator.mustache", model);
        } catch (RuntimeException e) {
            ctx.status(404);
        }
    }

}
