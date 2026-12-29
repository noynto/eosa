package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadCollaborators;
import me.noynto.eosa.event.Event;

import java.util.HashMap;
import java.util.Map;

/**
 * Fragment de l'administration : le contenu de la fenêtre « Nouvel évènement », chargé à son ouverture avec les
 * lieux actifs et leurs valeurs par défaut.
 */
public record GetAdminEventFormHandler(ReadCollaborators readCollaborators) implements Handler {

    @Override
    public void handle(Context ctx) {
        var collaborators = readCollaborators.handle().collaborators().stream()
                .filter(collaborator -> !collaborator.isArchived())
                .map(collaborator -> {
                    Map<String, Object> option = new HashMap<>();
                    option.put("id", collaborator.getId().value());
                    option.put("name", collaborator.getName());
                    option.put("city", collaborator.getCity());
                    option.put("defaultCapacity", collaborator.getDefaultCapacity());
                    option.put("defaultDurationMinutes", collaborator.getDefaultDurationMinutes());
                    option.put("defaultBookingAmount", EventFormat.centsInput(collaborator.getDefaultBookingAmountCents()));
                    return option;
                })
                .toList();

        Map<String, Object> model = new HashMap<>();
        model.put("collaborators", collaborators);
        model.put("hasCollaborators", !collaborators.isEmpty());
        model.put("bookingOpeningDays", Event.BOOKING_OPENING_DAYS);
        model.put("firstCollaboratorCapacity", collaborators.isEmpty() ? "" : collaborators.getFirst().get("defaultCapacity"));
        model.put("firstCollaboratorDuration", collaborators.isEmpty() ? "" : collaborators.getFirst().get("defaultDurationMinutes"));
        model.put("firstCollaboratorBookingAmount", collaborators.isEmpty() ? "" : collaborators.getFirst().get("defaultBookingAmount"));
        ctx.render("admin/partials/event-create-form.mustache", model);
    }

}
