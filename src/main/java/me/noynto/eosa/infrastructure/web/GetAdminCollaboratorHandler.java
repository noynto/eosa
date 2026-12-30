package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadCollaborator;
import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.shared.CollaboratorId;

import java.util.HashMap;
import java.util.Map;

public record GetAdminCollaboratorHandler(ReadCollaborator readCollaborator) implements Handler {

    private static final Map<String, String> TITLES = Map.of(
            "info", "Présentation", "address", "Adresse", "contact", "Contact", "defaults", "Habitudes",
            "photo", "Photo", "account", "Compte de paiement");

    @Override
    public void handle(Context ctx) {
        String section = ctx.pathParamMap().get("section");
        if (section != null && !TITLES.containsKey(section)) {
            ctx.status(404);
            return;
        }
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
            model.put("unpaid", collaborator.getStripeAccountId() == null);
            model.put("contactSummary", collaborator.getContactName() != null ? collaborator.getContactName()
                    : collaborator.getContactEmail());
            int minutes = collaborator.getDefaultDurationMinutes();
            model.put("defaultsSummary", collaborator.getDefaultCapacity() + " places · "
                    + (minutes / 60) + " h" + (minutes % 60 == 0 ? "" : " " + minutes % 60) + " · "
                    + (collaborator.getDefaultBookingAmountCents() == null ? "sans acompte"
                    : "acompte " + EventJewelPrices.euros(collaborator.getDefaultBookingAmountCents())));
            if (section != null) {
                model.put("title", TITLES.get(section) + " · " + collaborator.getName());
                model.put("heading", TITLES.get(section));
                for (String key : TITLES.keySet()) {
                    model.put("is" + Character.toUpperCase(key.charAt(0)) + key.substring(1), key.equals(section));
                }
            }
            ctx.render(section == null ? "admin/collaborator.mustache" : "admin/collaborator-edit.mustache", model);
        } catch (RuntimeException e) {
            ctx.status(404);
        }
    }

}
