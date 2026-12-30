package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadEventWaitlist;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.Event;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** La page « Liste d'attente » d'un évènement. */
public record GetAdminEventWaitlistHandler(ReadEventWaitlist readEventWaitlist) implements Handler {

    private static final DateTimeFormatter JOINED_AT = DateTimeFormatter.ofPattern("d MMM à H 'h' mm", Locale.FRENCH);

    @Override
    public void handle(Context ctx) {
        List<Map<String, Object>> waitlist;
        try {
            waitlist = readEventWaitlist.handle(new ReadEventWaitlist.Command(new EventId(ctx.pathParam("id")))).entries().stream()
                    .map(entry -> {
                        Map<String, Object> row = new HashMap<>();
                        row.put("firstName", entry.getFirstName());
                        row.put("email", entry.getEmail());
                        row.put("joinedAt", JOINED_AT.format(entry.getCreatedAt().atZone(Event.ZONE)));
                        row.put("notified", entry.getLastNotifiedAt() != null);
                        row.put("notifiedAt", entry.getLastNotifiedAt() != null
                                ? JOINED_AT.format(entry.getLastNotifiedAt().atZone(Event.ZONE)) : "");
                        return row;
                    })
                    .toList();
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        Map<String, Object> model = new HashMap<>();
        model.put("eventId", ctx.pathParam("id"));
        model.put("waitlistCount", waitlist.size());
        model.put("waitlist", waitlist);
        model.put("hasWaitlist", !waitlist.isEmpty());
        model.put("title", "Liste d'attente");
        ctx.render("admin/event-waitlist.mustache", model);
    }

}
