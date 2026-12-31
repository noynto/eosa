package me.noynto.eosa.infrastructure.web;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.Event;

/** Ce que les pages d'un évènement ont en commun : son jour, son horaire et les valeurs de ses champs. */
final class EventAdminModel {

    private static final DateTimeFormatter TITLE = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH);

    private EventAdminModel() {
    }

    static Map<String, Object> of(Event event, Collaborator collaborator) {
        Map<String, Object> model = new HashMap<>();
        model.put("eventId", event.getId().value());
        model.put("day", TITLE.format(event.getStartsAt().atZone(Event.ZONE)));
        model.put("date", EventFormat.date(event.getStartsAt()));
        model.put("timeRange", EventFormat.timeRange(event));
        model.put("collaboratorId", collaborator.getId().value());
        model.put("collaboratorName", collaborator.getName());
        model.put("collaboratorCity", collaborator.getCity());
        model.put("dateInput", EventFormat.dateInput(event.getStartsAt()));
        model.put("timeInput", EventFormat.timeInput(event.getStartsAt()));
        model.put("durationMinutes", event.getDurationMinutes());
        model.put("capacity", event.getCapacity());
        model.put("bookingAmount", EventFormat.centsInput(event.getBookingAmountCents()));
        model.put("activityName", event.hasActivity() ? event.getActivityName() : "");
        model.put("activityDescription", event.getActivityDescription() != null ? event.getActivityDescription() : "");
        model.put("activityAmount", EventFormat.centsInput(event.getActivityAmountCents()));
        model.put("cancellationHours", event.getCancellationHours());
        model.put("externalBookingUrl", event.getExternalBookingUrl() != null ? event.getExternalBookingUrl() : "");
        return model;
    }

}
