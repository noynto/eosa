package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadEventBookings;
import me.noynto.eosa.shared.EventId;
import me.noynto.eosa.event.EventBooking;
import me.noynto.eosa.event.EventBookingState;
import me.noynto.eosa.event.EventRefundState;
import me.noynto.eosa.event.EventJewelPrices;
import me.noynto.eosa.event.EventDates;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventState;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Les inscrites d'un évènement : la liste, la page d'une personne (paramètre {@code bookingId}) ou le pointage
 * ({@code template}).
 */
public record GetAdminEventBookingsHandler(
        ReadEventBookings readEventBookings,
        Clock clock,
        String template
) implements Handler {

    private static final DateTimeFormatter BOOKED_AT = DateTimeFormatter.ofPattern("d MMM à H 'h' mm", Locale.FRENCH);

    @Override
    public void handle(Context ctx) {
        ReadEventBookings.Result result;
        try {
            result = readEventBookings.handle(new ReadEventBookings.Command(new EventId(ctx.pathParam("id"))));
        } catch (RuntimeException e) {
            ctx.status(404);
            return;
        }
        Instant now = clock.instant();
        var event = result.event();
        boolean cancelled = event.getState() == EventState.CANCELLED;

        // Après le début : pointage présente / absente (absente seulement après la tolérance de retard).
        boolean started = !cancelled && !now.isBefore(event.getStartsAt());
        Instant noShowFrom = event.getStartsAt().plus(EventBooking.NO_SHOW_GRACE_PERIOD);
        boolean noShowAvailable = !now.isBefore(noShowFrom);

        Map<String, Object> model = new HashMap<>();
        model.put("eventId", event.getId().value());
        model.put("started", started);
        model.put("noShowFrom", EventDates.time(noShowFrom));
        model.put("hasBookingsToMark", started && result.bookings().stream()
                .anyMatch(booking -> booking.getState() == EventBookingState.CONFIRMED));
        var rows = result.bookings().stream()
                .map(booking -> rowOf(booking, event, cancelled, started, noShowAvailable, now))
                .toList();
        String bookingId = ctx.pathParamMap().get("bookingId");
        if (bookingId != null) {
            var booking = rows.stream().filter(row -> row.get("id").equals(bookingId)).findFirst();
            if (booking.isEmpty()) {
                ctx.status(404);
                return;
            }
            model.putAll(booking.get());
            model.put("title", booking.get().get("name"));
        } else {
            model.put("title", template.equals("event-attendance") ? "Pointage" : "Inscrites");
            // Le pointage ne concerne que les réservations payées ou confirmées.
            model.put("bookings", template.equals("event-attendance")
                    ? rows.stream().filter(row -> (boolean) row.get("markable")).toList() : rows);
            model.put("hasBookingRows", !rows.isEmpty());
        }
        ctx.render("admin/" + template + ".mustache", model);
    }

    private static Map<String, Object> rowOf(EventBooking booking, Event event, boolean cancelled,
                                             boolean started, boolean noShowAvailable, Instant now) {
        boolean markable = started && (booking.getState() == EventBookingState.CONFIRMED
                || booking.getState() == EventBookingState.ATTENDED
                || booking.getState() == EventBookingState.NO_SHOW);
        Map<String, Object> row = new HashMap<>();
        row.put("id", booking.getId().value());
        row.put("canCancel", !cancelled && booking.isActive(now) && now.isBefore(event.getStartsAt()));
        row.put("canMarkAttended", markable && booking.getState() != EventBookingState.ATTENDED);
        row.put("canMarkNoShow", markable && booking.getState() != EventBookingState.NO_SHOW);
        row.put("markable", markable);
        row.put("attended", booking.getState() == EventBookingState.ATTENDED);
        row.put("absent", booking.getState() == EventBookingState.NO_SHOW);
        row.put("quiet", booking.getState() == EventBookingState.CONFIRMED);
        row.put("good", booking.getState() == EventBookingState.ATTENDED || booking.getState() == EventBookingState.CONFIRMED);
        row.put("noShowAvailable", noShowAvailable);
        row.put("name", booking.getFirstName() + " " + booking.getLastName());
        row.put("email", booking.getEmail());
        row.put("seatsLabel", booking.getSeats() + (booking.getSeats() > 1 ? " places" : " place"));
        // Ce qui a été réglé en ligne ; le complément se règle sur place, la carte cadeau se débite alors depuis sa fiche.
        boolean hasPayment = booking.getUnitBookingAmountCents() > 0;
        row.put("hasPayment", hasPayment);
        row.put("paymentLabel", hasPayment
                ? (booking.getUnitActivityAmountCents() > 0 ? "Acompte et activité " : "Acompte ")
                        + EventJewelPrices.euros(booking.totalCents())
                        + (booking.getGiftCardCents() > 0 ? " dont " + EventJewelPrices.euros(booking.getGiftCardCents()) + " en carte cadeau" : "")
                : "");
        // Remboursement : à faire (la tâche le fait sous 5 minutes), fait, ou en échec (à relancer).
        var refundState = booking.getRefundState();
        row.put("refundLabel", switch (refundState) {
            case NONE -> "";
            case DUE -> "Remboursement en cours";
            case DONE -> "Remboursée";
            case FAILED -> "Remboursement en échec : Stripe l'a refusé";
        });
        row.put("hasRefundLabel", refundState != EventRefundState.NONE);
        row.put("refundFailed", refundState == EventRefundState.FAILED);
        row.put("canRefund", hasPayment && booking.getConfirmedAt() != null
                && (refundState == EventRefundState.NONE || refundState == EventRefundState.FAILED)
                && booking.getState() != EventBookingState.PENDING_PAYMENT
                && booking.getState() != EventBookingState.EXPIRED);
        row.put("refundButton", refundState == EventRefundState.FAILED ? "Réessayer le remboursement" : "Rembourser");
        row.put("hasGiftCard", booking.getGiftCardId() != null);
        row.put("giftCardId", booking.getGiftCardId() != null ? booking.getGiftCardId().value() : "");
        row.put("canSpendGiftCard", booking.getState() == EventBookingState.CONFIRMED || booking.getState() == EventBookingState.ATTENDED);
        row.put("hasPhone", booking.getPhone() != null);
        row.put("phone", booking.getPhone() != null ? booking.getPhone() : "");
        row.put("bookedAt", BOOKED_AT.format(booking.getCreatedAt().atZone(Event.ZONE)));
        row.put("state", switch (booking.getState()) {
            case PENDING_PAYMENT -> booking.isAwaitingPayment(now) ? "En attente de paiement" : "Non payée";
            case CONFIRMED -> "Confirmée";
            case CANCELLED -> "Annulée";
            case EXPIRED -> "Non payée";
            case ATTENDED -> "Présente";
            case NO_SHOW -> "Absente";
        });
        return row;
    }

}
