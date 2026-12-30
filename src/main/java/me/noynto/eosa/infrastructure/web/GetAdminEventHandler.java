package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import me.noynto.eosa.application.ReadEvent;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.event.EventState;
import me.noynto.eosa.shared.EventId;

/** La page d'un évènement : ce qui compte selon le moment, puis ses réglages, chacun sur sa page. */
public record GetAdminEventHandler(
        ReadEvent readEvent,
        Clock clock
) implements Handler {

    @Override
    public void handle(Context ctx) {
        ReadEvent.Result result;
        try {
            result = readEvent.handle(new ReadEvent.Command(new EventId(ctx.pathParam("id"))));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        Instant now = clock.instant();
        Event event = result.event();
        var collaborator = result.collaborator();
        boolean cancelled = event.getState() == EventState.CANCELLED;
        boolean upcoming = !cancelled && event.getStartsAt().isAfter(now);
        boolean ended = !event.getEndsAt().isAfter(now);
        int occupied = result.occupiedPlaces();

        Map<String, Object> model = EventAdminModel.of(event, collaborator);
        model.put("title", "Évènement du " + model.get("day"));
        model.put("cancelled", cancelled);
        model.put("upcoming", upcoming);
        model.put("started", !cancelled && !upcoming);
        model.put("back", ended ? "/events?when=past" : "/events");
        model.put("full", upcoming && occupied >= event.getCapacity());
        model.put("occupied", occupied);
        model.put("fill", event.getCapacity() == 0 ? 0 : Math.min(100, occupied * 100 / event.getCapacity()));
        model.put("placesTitle", occupied + (occupied > 1 ? " places sur " : " place sur ") + event.getCapacity()
                + (occupied > 1 ? " réservées" : " réservée"));
        model.put("bookedLabel", occupied + (occupied > 1 ? " places" : " place"));
        model.put("waiting", result.waitlistCount() > 0
                ? result.waitlistCount() + (result.waitlistCount() > 1 ? " personnes" : " personne") : null);
        model.put("hasActivity", !cancelled && event.hasActivity());
        model.put("toPay", result.dueCents() > 0);
        model.put("due", EventJewelPrices.euros(result.dueCents()));
        model.put("payoutLabel", event.isPaidOut() ? EventJewelPrices.euros(event.getPayoutCents()) + " versés"
                : !ended ? "Après l'évènement" : result.dueCents() > 0 ? "À verser" : "Rien à verser");
        model.put("placesValue", event.getCapacity() + " places · " + (event.getBookingAmountCents() == null
                ? "sans acompte" : EventJewelPrices.euros(event.getBookingAmountCents()) + " par place"));
        model.put("activityValue", !event.hasActivity() ? "Aucune" : event.getActivityName()
                + (event.getActivityAmountCents() != null ? " · " + EventJewelPrices.euros(event.getActivityAmountCents()) + " par place" : ""));
        String booking = event.isBookedElsewhere() ? "Sur le site du collaborateur"
                : (now.isBefore(event.getBookingOpensAt())
                        ? "Ouverture le " + EventFormat.date(event.getBookingOpensAt()).toLowerCase(Locale.FRENCH)
                        : "Ouvertes sur le site") + " · remboursées jusqu'à " + event.getCancellationHours() + " h avant";
        model.put("bookingValue", booking);
        ctx.render("admin/event.mustache", model);
    }

}
