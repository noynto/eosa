package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadEvent;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventDates;
import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.event.EventState;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Carte d'une session sur la page des ateliers, le lieu en premier. Elle se recharge toutes les 30 s :
 * le compte à rebours avance, la carte s'ouvre à l'heure d'ouverture et le compteur de places suit
 * les réservations.
 */
public record GetEventCardHandler(
        ReadEvent readEvent,
        Clock clock
) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadEvent.Result overview;
        try {
            overview = readEvent.handle(new ReadEvent.Command(new EventId(ctx.pathParam("id"))));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        var event = overview.event();
        var collaborator = overview.collaborator();
        Instant now = clock.instant();
        // Une session annulée ou commencée depuis l'affichage de la page disparaît de la liste.
        if (event.getState() != EventState.SCHEDULED || !now.isBefore(event.getStartsAt())) {
            ctx.html("");
            return;
        }
        boolean bookedElsewhere = event.isBookedElsewhere();
        boolean notOpenYet = !bookedElsewhere && now.isBefore(event.getBookingOpensAt());
        int remainingPlaces = Math.max(0, event.getCapacity() - overview.occupiedPlaces());
        boolean full = !bookedElsewhere && !notOpenYet && remainingPlaces == 0;
        boolean open = !bookedElsewhere && !notOpenYet && remainingPlaces > 0;
        boolean hasCollaboratorImage = collaborator.getImageId() != null;

        Map<String, Object> model = new HashMap<>();
        model.put("eventId", event.getId().value());
        model.put("label", event.hasActivity() ? event.getEventName() + " chez" : "En collaboration avec");
        model.put("collaboratorName", collaborator.getName());
        model.put("collaboratorCity", collaborator.getCity());
        model.put("hasCollaboratorImage", hasCollaboratorImage);
        model.put("collaboratorImageId", hasCollaboratorImage ? collaborator.getImageId().value() : "");
        var start = event.getStartsAt().atZone(Event.ZONE);
        model.put("day", start.getDayOfMonth());
        model.put("month", start.getMonth().getDisplayName(TextStyle.SHORT, Locale.FRENCH));
        model.put("date", EventDates.date(event.getStartsAt()));
        model.put("timeRange", EventDates.timeRange(event));
        model.put("bookedElsewhere", bookedElsewhere);
        model.put("externalBookingUrl", bookedElsewhere ? event.getExternalBookingUrl() : "");
        model.put("notOpenYet", notOpenYet);
        model.put("countdown", countdown(Duration.between(now, event.getBookingOpensAt())));
        model.put("bookingOpensAt", EventDates.dateInSentence(event.getBookingOpensAt()) + " à " + EventDates.time(event.getBookingOpensAt()));
        model.put("open", open);
        model.put("full", full);
        // Le montant versé en ligne : une carte qui l'annonce évite la surprise à la page suivante.
        boolean hasAmount = !bookedElsewhere && event.getBookingAmountCents() != null;
        model.put("hasAmount", hasAmount);
        model.put("amountLine", hasAmount
                ? EventJewelPrices.euros(event.onlinePerPlaceCents()) + " en ligne par place, le reste le jour de l'évènement"
                : "");
        model.put("placesLabel", remainingPlaces == 1 ? "Dernière place" : remainingPlaces + " places libres");
        model.put("capacity", event.getCapacity());
        model.put("gauge", open ? String.format(Locale.ROOT, "%.2f", 1 - (double) remainingPlaces / event.getCapacity()) : "0");
        ctx.render("partials/event-card.mustache", model);
    }

    /** « dans 3 j 4 h », « dans 5 h 20 min », « dans 12 min », « dans moins d'une minute » */
    private static String countdown(Duration remaining) {
        long minutes = (long) Math.ceil(remaining.toSeconds() / 60.0);
        long days = minutes / (24 * 60);
        long hours = (minutes % (24 * 60)) / 60;
        long rest = minutes % 60;
        if (days > 0) {
            return "dans " + days + " j " + hours + " h";
        }
        if (hours > 0) {
            return "dans " + hours + " h " + rest + " min";
        }
        return minutes > 0 ? "dans " + minutes + " min" : "dans moins d'une minute";
    }

}
